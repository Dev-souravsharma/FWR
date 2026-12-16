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

import java.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.*
import javax.crypto.spec.*
import androidx.compose.ui.text.input.PasswordVisualTransformation

private fun passwordKey(password:String,salt:ByteArray):SecretKey {
    require(password.length>=10)
    val spec=PBEKeySpec(password.toCharArray(),salt,600000,256)
    return SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded,"AES")
}
private val encoder=Base64.getEncoder()
private val decoder=Base64.getDecoder()
fun seal(text:String,password:String):String{
    val salt=ByteArray(16).also{SecureRandom().nextBytes(it)}
    val cipher=Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE,passwordKey(password,salt))
    return "QFS1:"+encoder.encodeToString(salt+cipher.iv+cipher.doFinal(text.toByteArray()))
}
fun unseal(code:String,password:String):String{
    val bytes=decoder.decode(code.removePrefix("QFS1:"))
    val cipher=Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.DECRYPT_MODE,passwordKey(password,bytes.copyOfRange(0,16)),GCMParameterSpec(128,bytes.copyOfRange(16,28)))
    return String(cipher.doFinal(bytes.copyOfRange(28,bytes.size)),Charsets.UTF_8)
}

@Composable fun Unlock(code:String,show:(String)->Unit){
    if(code.startsWith("QFS1:")) PasswordBox(code,true,show)
}

@Composable fun PasswordBox(code:String,unlock:Boolean,show:(String)->Unit){
    val scope=rememberCoroutineScope()
    var password by remember(code){mutableStateOf("")}
    var message by remember(code){mutableStateOf("")}
    var busy by remember{mutableStateOf(false)}
    if(!unlock) Text("Use a unique passphrase of at least 10 characters. Share it separately. Only QRForge can open this format.")
    OutlinedTextField(password,{password=it},label={Text("Passphrase")},visualTransformation=PasswordVisualTransformation())
    Button({
        busy=true
        scope.launch {
            val result=withContext(Dispatchers.Default){runCatching{if(unlock) unseal(code,password) else seal(code,password)}}
            password=""
            busy=false
            result.onSuccess{if(unlock) message=it else show(it)}.onFailure{message="Unable to open or encode. Check the passphrase and code."}
        }
    },enabled=!busy && password.length>=10 && code.isNotBlank()){Text(if(unlock)"Decrypt locally" else "Create encrypted QR")}
    if(message.isNotBlank()){Text(message);TextButton({message=""}){Text("Clear")}}
}

fun digest(data:ByteArray):String=Base64.getUrlEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256").digest(data))
fun packets(data:ByteArray):List<String>{
    require(data.size in 1..8192)
    val parts=encoder.encodeToString(data).chunked(320)
    val id=digest(data)
    return parts.mapIndexed{i,v -> "QFT1:$id:${parts.size}:$i:$v"}
}
class Receiver{
    val chunks=mutableMapOf<Int,String>()
    var id=""
    var count=0
    fun accept(frame:String):ByteArray?{
        val (version,key,total,index,part)=frame.split(':',limit=5)
        val n=total.toInt()
        val i=index.toInt()
        require(version=="QFT1" && n in 1..35 && i in 0 until n && part.length in 1..320 && key.length==43)
        require(id.isEmpty() || (id==key && count==n))
        id=key
        count=n
        chunks[i]=part
        if(chunks.size!=n)return null
        val data=decoder.decode((0 until n).joinToString(""){chunks.getValue(it)})
        require(data.size<=8192 && digest(data)==key)
        return data
    }
}

@Composable fun Transfer(){
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    var frames by remember{mutableStateOf(emptyList<String>())}
    var index by remember{mutableIntStateOf(0)}
    var auto by remember{mutableStateOf(false)}
    var receiver by remember{mutableStateOf(Receiver())}
    var status by remember{mutableStateOf("")}
    var bytes by remember{mutableStateOf<ByteArray?>(null)}
    val select=rememberLauncherForActivityResult(GetContent()){uri ->
        if(uri!=null) scope.launch {
            runCatching{withContext(Dispatchers.IO){
                ctx.contentResolver.openInputStream(uri)!!.use{input ->
                    val data=ByteArray(8193)
                    var n=0
                    while(n<data.size){
                        val read=input.read(data,n,data.size-n)
                        if(read<=0) break
                        n+=read
                    }
                    packets(data.copyOf(n))
                }
            }}.onSuccess{index=0;frames=it;auto=false}.onFailure{status="Choose a file between 1 byte and 8 KiB."}
        }
    }
    Text("Anyone can scan these frames. Choose a non-sensitive file up to 8 KiB. On the other phone, scan each frame here in any order.")
    Button({select.launch("*/*")}){Text("Choose file")}
    if(frames.isNotEmpty()){
        LaunchedEffect(frames,auto){while(auto){delay(1800);index=(index+1)%frames.size}}
        val pic=remember(frames,index){render(frames[index],Color.BLACK,false,pixels=820)}
        Image(pic.asImageBitmap(),"Frame",Modifier.fillMaxWidth().height(320.dp))
        Text("Frame ${index+1} of ${frames.size}")
        Strip {
            Button({index=(index+1)%frames.size}){Text("Next")}
            Button({auto=!auto}){Text(if(auto)"Pause" else "Play")}
        }
    }
    Button({
        com.google.mlkit.vision.codescanner.GmsBarcodeScanning.getClient(ctx).startScan().addOnSuccessListener{
            runCatching{ receiver.accept(it.rawValue.orEmpty()) }.onSuccess{data ->
                bytes=data
                status=if(data!=null)"SHA-256 verified" else "${receiver.chunks.size} of ${receiver.count} received"
            }.onFailure{status="Invalid or mixed transfer. Check the file or reset."}
        }.addOnFailureListener{status="Scanner unavailable"}
    }){Text("Receive one frame")}
    Text(status)
    bytes?.let { data -> Output("received.bin","application/octet-stream","Save received file"){it.write(data)} }
    TextButton({receiver=Receiver();bytes=null;status="";frames=emptyList();auto=false}){Text("Reset transfer")}
}

@Composable fun Toolkit(show:(String)->Unit,scan:String,saved:List<String>){
    val options=listOf("Business posters","Sticker sheets","Encrypted QR","Vault","Transfer","Compare","Widget","Online tools","Plans","Business card")
    var selected by remember{mutableStateOf("")}
    if(selected.isEmpty()) options.forEach{ title ->
        OutlinedButton({selected=title},Modifier.fillMaxWidth()){Text(title)}
    } else {
        TextButton({selected=""}){Text("‹ All tools")}
        Text(selected,style=MaterialTheme.typography.headlineSmall)
        if(!LocalStore.current.pro && selected in listOf(options[0],options[1],options[2],options[3],options[4],options[6])){Plans();return}
        when(selected){
            options[0]->Business()
            options[1]->Batch()
            options[2]->{
                var text by remember{mutableStateOf("")}
                Field("Private message",text){if(it.toByteArray().size<=1000)text=it}
                PasswordBox(text,false,show)
            }
            options[3]->Vault()
            options[4]->Transfer()
            options[5]->{
                var current by remember{mutableStateOf(scan)}
                Field("Current code",current){current=it}
                CompareCode(current,saved)
            }
            options[6]->WidgetSetup(saved)
            options[7]->Online(show)
            options[9]->CardBuilder(show)
            else->Plans()
        }
    }
}

@Composable private fun CardBuilder(show:(String)->Unit){
    val values=remember{mutableStateListOf("","","","","","")}
    listOf("Full name","Phone","Email","Company","Job title","Website").forEachIndexed{ index,title ->
        Field(title,values[index]){values[index]=it.take(100)}
    }
    val card=runCatching{businessCard(values[0],values[1],values[2],values[3],values[4],values[5])}
    card.onSuccess{content ->
        Button({show(content)}){Text("Create contact QR")}
        Output("contact.vcf","text/vcard","Export vCard"){it.write(content.toByteArray())}
    }.onFailure{Text(it.message?:"Check contact details")}
}
