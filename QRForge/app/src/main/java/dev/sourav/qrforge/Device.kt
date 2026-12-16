package dev.sourav.qrforge

import android.content.*
import android.graphics.*
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import kotlinx.coroutines.tasks.await
import java.io.*

import android.appwidget.*
import android.widget.RemoteViews
import android.security.keystore.*
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.security.KeyStore
import java.util.Base64
import javax.crypto.*
import javax.crypto.spec.GCMParameterSpec

class ForgeWidget:AppWidgetProvider(){
    override fun onUpdate(context:Context,manager:AppWidgetManager,ids:IntArray){
        val prefs=context.getSharedPreferences("widget",0)
        val day=java.time.LocalTime.now().hour in 6..17
        val code=prefs.getString(if(day)"day" else "night",null) ?: prefs.getString("day",null)
        val views=RemoteViews(context.packageName,R.layout.widget)
        val pic=code?.let{runCatching{render(it,Color.BLACK,false,pixels=420)}.getOrNull()}
        if(pic!=null) views.setImageViewBitmap(R.id.qrImage,pic)
        else views.setImageViewResource(R.id.qrImage,R.drawable.mark)
        ids.forEach{manager.updateAppWidget(it,views)}
    }
}
@Composable fun WidgetSetup(saved:List<String>){
    val ctx=LocalContext.current
    val manager=AppWidgetManager.getInstance(ctx)
    val component=ComponentName(ctx,ForgeWidget::class.java)
    fun set(key:String,code:String?){
        ctx.getSharedPreferences("widget",0).edit().putString(key,code).apply()
        ForgeWidget().onUpdate(ctx,manager,manager.getAppWidgetIds(component))
        Toast.makeText(ctx,"Widget updated",Toast.LENGTH_SHORT).show()
    }
    Text("All QRForge widgets share these public copies. Day starts at 6 am, night at 6 pm. Android may delay changes. Clear copies separately when deleting saved codes.")
    saved.forEach{code ->
        Text(code.take(52))
        Strip {
            Button({set("day",code)}){Text("Day / default")}
            Button({set("night",code)}){Text("Night")}
        }
    }
    if(manager.isRequestPinAppWidgetSupported) Button({manager.requestPinAppWidget(component,null,null)}){Text("Pin widget")}
    TextButton({set("night",null);set("day",null)}){Text("Clear both copies")}
}

private fun vaultCipher(data:ByteArray?):Cipher{
    val alias="forge-vault-v1"
    val store=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
    val key=store.getKey(alias,null) ?: KeyGenerator.getInstance("AES","AndroidKeyStore").run {
        init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setUserAuthenticationRequired(true).build())
        generateKey()
    }
    return Cipher.getInstance("AES/GCM/NoPadding").apply{
        if(data==null)init(Cipher.ENCRYPT_MODE,key)
        else init(Cipher.DECRYPT_MODE,key,GCMParameterSpec(128,data.copyOfRange(0,12)))
    }
}
@Composable fun Vault(){
    val activity=LocalContext.current as FragmentActivity
    val prefs=activity.getSharedPreferences("vault",0)
    var items by remember{mutableStateOf(prefs.all.keys.toList())}
    var input by remember{mutableStateOf("")}
    var revealed by remember{mutableStateOf("")}
    var status by remember{mutableStateOf("")}
    DisposableEffect(activity){
        val observer=androidx.lifecycle.LifecycleEventObserver{_,event ->
            if(event==androidx.lifecycle.Lifecycle.Event.ON_STOP){revealed="";input=""}
        }
        activity.lifecycle.addObserver(observer)
        activity.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        onDispose{
            activity.lifecycle.removeObserver(observer)
            activity.window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
    fun auth(id:String?){
        val original=input
        revealed=""
        runCatching{
            val bytes=id?.let{ Base64.getDecoder().decode(prefs.getString(it,"")) }
            val cipher=vaultCipher(bytes)
            val prompt=BiometricPrompt(activity,ContextCompat.getMainExecutor(activity),object:BiometricPrompt.AuthenticationCallback(){
                override fun onAuthenticationSucceeded(result:BiometricPrompt.AuthenticationResult){
                    runCatching {
                        val c=result.cryptoObject!!.cipher!!
                        if(bytes==null){
                            val encrypted=Base64.getEncoder().encodeToString(c.iv+c.doFinal(original.toByteArray()))
                            prefs.edit().putString(System.currentTimeMillis().toString(),encrypted).apply()
                            items=prefs.all.keys.toList()
                            input=""
                        } else revealed=String(c.doFinal(bytes,12,bytes.size-12),Charsets.UTF_8)
                        status=""
                    }.onFailure{status="Key unavailable or content changed."}
                }
                override fun onAuthenticationError(errorCode:Int,errString:CharSequence){status=errString.toString()}
            })
            prompt.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle("QRForge Vault").setNegativeButtonText("Cancel").build(),BiometricPrompt.CryptoObject(cipher))
        }.onFailure{status="A supported enrolled biometric is required. Changes to enrollment may invalidate keys."}
    }
    Text("Separate encrypted storage. Saved codes stay outside. Removing the app or changing biometric enrollment may permanently lose access.")
    OutlinedTextField(input,{if(it.length<=1200) input=it},label={Text("Private content")},visualTransformation=androidx.compose.ui.text.input.PasswordVisualTransformation())
    Button({auth(null)},enabled=input.isNotBlank()){Text("Protect with biometrics")}
    Text(status)
    if(revealed.isNotEmpty()){
        Text(revealed)
        remember(revealed){runCatching{render(revealed,Color.BLACK,false,pixels=720)}.getOrNull()}?.let{Image(it.asImageBitmap(),"Private code",Modifier.size(260.dp))}
        TextButton({revealed=""}){Text("Lock")}
    }
    var remove by remember{mutableStateOf<String?>(null)}
    items.sortedDescending().forEach{id ->
        Strip {
            OutlinedButton({auth(id)}){Text(java.util.Date(id.toLong()).toString())}
            TextButton({remove=id}){Text("Delete")}
        }
    }
    remove?.let{ id -> AlertDialog(onDismissRequest={remove=null},title={Text("Permanently delete this entry?")},
        confirmButton={TextButton({prefs.edit().remove(id).apply(); items=items-id;revealed="";remove=null}){Text("Delete")}},
        dismissButton={TextButton({remove=null}){Text("Cancel")}}) }
}
