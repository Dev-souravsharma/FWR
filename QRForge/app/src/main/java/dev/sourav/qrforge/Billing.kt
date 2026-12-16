package dev.sourav.qrforge

import android.app.Activity
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.*
import com.android.billingclient.api.*
import kotlinx.coroutines.*
import org.json.JSONObject
import java.net.URL
import javax.net.ssl.HttpsURLConnection

// Keep empty until the verifier and Play test products are configured.
private const val VERIFIER = ""
private val plans=listOf("pro_monthly","pro_yearly","pro_lifetime")
val LocalStore=staticCompositionLocalOf<Store>{error("Missing billing lifecycle")}

private fun verifyPurchase(product:String,token:String):Boolean{
    val connection=URL(VERIFIER).openConnection() as HttpsURLConnection
    return try{
        connection.connectTimeout=10000
        connection.readTimeout=20000
        connection.instanceFollowRedirects=false
        connection.doOutput=true
        connection.setRequestProperty("Content-Type","application/json")
        connection.outputStream.use{it.write(JSONObject().put("product",product).put("token",token).toString().toByteArray())}
        connection.responseCode==200 && JSONObject(connection.inputStream.bufferedReader().use{it.readText()}).getBoolean("active")
    }finally{connection.disconnect()}
}

class Store(private val activity:Activity,private val scope:CoroutineScope):BillingClientStateListener {
    val preview=VERIFIER.isBlank()
    private val owned=mutableStateMapOf<String,Boolean>()
    val pro get()=preview||owned.values.any{it}
    var status by mutableStateOf(if(preview)"Preview · all local tools unlocked. Purchases disabled." else "Connecting to Play…")
    var products by mutableStateOf(listOf<ProductDetails>())
    private var revision=0
    private var connecting=false
    private val client=BillingClient.newBuilder(activity)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .setListener{result,_ ->
            if(result.responseCode==BillingClient.BillingResponseCode.OK) refresh()
            else status="Purchase not completed."
        }.build()
    fun start(){
        if(preview||connecting)return
        if(client.isReady)refresh() else {connecting=true;client.startConnection(this)}
    }
    fun close(){client.endConnection()}
    override fun onBillingServiceDisconnected(){connecting=false;status="Play disconnected. Tap Restore to retry."}
    override fun onBillingSetupFinished(result:BillingResult){
        connecting=false
        if(result.responseCode!=0){status="Play unavailable";return}
        products=emptyList()
        for(type in listOf("subs","inapp")){
            val query=QueryProductDetailsParams.newBuilder().setProductList(plans.filter{(it=="pro_lifetime")==(type=="inapp")}.map{
                QueryProductDetailsParams.Product.newBuilder().setProductId(it).setProductType(type).build()
            }).build()
            client.queryProductDetailsAsync(query){_,response ->
                products=(products+response.productDetailsList).distinctBy{it.productId}
            }
        }
        refresh()
    }
    private fun refresh(){
        val current=++revision
        status="Checking purchases"
        for(type in listOf("subs","inapp")){
            val args=QueryPurchasesParams.newBuilder().setProductType(type).build()
            client.queryPurchasesAsync(args){result,list ->
                scope.launch {
                    if(current!=revision)return@launch
                    if(result.responseCode!=0){status="Restore failed. Try again.";return@launch}
                    var valid=false
                    var pending=false
                    for(purchase in list){
                        val product=purchase.products.firstOrNull{it in plans}?:continue
                        if(purchase.purchaseState!=Purchase.PurchaseState.PURCHASED){pending=true;continue}
                        val verified=runCatching{withContext(Dispatchers.IO){verifyPurchase(product,purchase.purchaseToken)}}.getOrDefault(false)
                        if(current!=revision)return@launch
                        if(!verified){pending=true;continue}
                        valid=true
                        if(!purchase.isAcknowledged)client.acknowledgePurchase(
                            AcknowledgePurchaseParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build()
                        ){if(it.responseCode!=0)status="Acknowledgement pending. Restore to retry."}
                    }
                    owned[type]=valid
                    status=when{pro->"Pro active";pending->"Pending verification. Restore later.";else->"Free plan"}
                }
            }
        }
    }
    fun buy(p:ProductDetails){
        if(preview||pro||!client.isReady)return
        val item=BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(p)
        if(p.productType=="subs")item.setOfferToken(p.subscriptionOfferDetails?.firstOrNull{it.offerId==null}?.offerToken?:return)
        val params=BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(item.build())).build()
        if(client.launchBillingFlow(activity,params).responseCode!=0)status="Play could not open checkout."
    }
}

@Composable fun StoreProvider(content:@Composable ()->Unit){
    val activity=LocalContext.current as MainActivity
    val scope=rememberCoroutineScope()
    val store=remember(activity){Store(activity,scope)}
    DisposableEffect(activity){
        val observer=LifecycleEventObserver{_,event->if(event==Lifecycle.Event.ON_RESUME)store.start()}
        activity.lifecycle.addObserver(observer)
        onDispose{activity.lifecycle.removeObserver(observer);store.close()}
    }
    CompositionLocalProvider(LocalStore provides store,content=content)
}
@Composable fun Plans(){
    val store=LocalStore.current
    Text(store.status)
    if(store.preview)return
    Text("Pro includes the vault, bulk sheets, business posters, widgets, file transfer and design exports. Subscriptions renew until canceled through Google Play. Lifetime is a single payment.")
    OutlinedButton({store.start()}){Text("Restore purchases")}
    if(!store.pro)store.products.forEach { p ->
        val price=p.oneTimePurchaseOfferDetails?.formattedPrice ?: p.subscriptionOfferDetails?.firstOrNull{it.offerId==null}?.pricingPhases?.pricingPhaseList?.lastOrNull()?.formattedPrice
        if(price!=null)Button({store.buy(p)}){Text("${p.name} · $price")}
    }
}
