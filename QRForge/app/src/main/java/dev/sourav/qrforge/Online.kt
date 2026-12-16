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

import org.json.*
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import com.android.billingclient.api.*

private fun request(origin:String,token:String,path:String,body:String?=null):String{
    val base=java.net.URI(origin.trim().trimEnd('/'))
    require(base.scheme=="https" && base.host!=null && base.userInfo==null && base.query==null && base.fragment==null && base.path.isEmpty())
    require(token.length>=32)
    val c=URL("$base/admin/$path").openConnection() as HttpsURLConnection
    try {
        c.connectTimeout=8000
        c.readTimeout=if(path=="art")100000 else 12000
        c.instanceFollowRedirects=false
        c.setRequestProperty("Authorization","Bearer $token")
        if(body!=null){
            c.doOutput=true
            c.setRequestProperty("Content-Type","application/json")
            c.outputStream.use{ it.write(body.toByteArray()) }
        }
        check(c.responseCode==200)
        return c.inputStream.bufferedReader().use {it.readText()}
    } finally {c.disconnect()}
}

@Composable fun Online(show:(String)->Unit){
    val scope=rememberCoroutineScope()
    var origin by remember{mutableStateOf("")}
    var token by remember{mutableStateOf("")}
    var kind by remember{mutableStateOf("Link")}
    var id by remember{mutableStateOf("")}
    var status by remember{mutableStateOf("")}
    var records by remember{mutableStateOf(emptyList<JSONObject>())}
    val fields=remember{mutableStateMapOf<String,String>()}
    var busy by remember{mutableStateOf(false)}
    var artwork by remember{mutableStateOf(false)}
    Text("Self-hosted workspace · only use your own HTTPS server. Content is sent when you publish. Anyone with the QR can open its public page.")
    Field("https://your-domain",origin){ origin=it;records=emptyList();id="";token="" }
    OutlinedTextField(token,{token=it},visualTransformation=androidx.compose.ui.text.input.PasswordVisualTransformation(),label={Text("Workspace token")})
    fun call(save:Boolean){
        val host=origin.trim().trimEnd('/')
        val credential=token
        val data=JSONObject(fields.toMap()).put("kind",kind).put("id",id).toString()
        busy=true
        scope.launch{
            runCatching{withContext(Dispatchers.IO){
                request(host,credential,if(save)"save" else "list",if(save)data else null)
            }}.onSuccess{response ->
                runCatching{
                    if(save){
                        val key=JSONObject(response).getString("id")
                        require(key.matches(Regex("[a-f0-9]{32}")))
                        show("$host/q/$key")
                    }else{
                        val array=JSONArray(response)
                        records=List(array.length()){array.getJSONObject(it)}
                        status="${records.size} codes · daily page requests in UTC"
                    }
                }.onFailure{ status="Unexpected response" }
            }.onFailure{status="Check the server, token, HTTPS links and date fields."}
            busy=false
        }
    }
    FilterChip(artwork,{artwork=!artwork},{Text("AI backgrounds")})
    if(artwork){Art(origin,token);return}
    Button({call(false)},enabled=!busy){Text("Load analytics and inbox")}
    Text(status)
    records.forEach{record ->
        Text(record.optString("title"),style=MaterialTheme.typography.titleMedium)
        val days=record.optJSONArray("daily")?:JSONArray()
        repeat(days.length()){val row=days.getJSONObject(it);Text("${row.optString("day")} · ${row.optInt("n")} opens")}
        val messages=record.optJSONArray("messages")?:JSONArray()
        repeat(messages.length()){Text(messages.getJSONObject(it).optString("msg"))}
        Strip{
            OutlinedButton({
                id=record.getString("id")
                kind=record.getString("kind")
                fields.clear()
                record.keys().forEach{if(it !in listOf("daily","messages","kind","id")) fields[it]=record.optString(it)}
            }){Text("Edit")}
            TextButton({show(origin.trimEnd('/')+"/q/"+record.optString("id"))}){Text("Show QR")}
        }
    }
    if(id.isNotEmpty()) TextButton({id="";fields.clear()}){Text("Cancel edit")}
    Strip { listOf("Link","Capsule","Menu","Lost","Event").forEach{ type ->
        FilterChip(type==kind,{kind=type;fields.clear()},{Text(type)})
    } }
    fun names()=buildList{
        add("title")
        if(kind=="Link") addAll(listOf("url","android","ios","desktop","morning","evening","weekend"))
        else add("body")
        if(kind=="Capsule")add("release")
        add("expiry");add("expired")
    }
    Text("Dates use UTC, e.g. 2027-01-01T00:00Z. Expiry and expired destination are optional.")
    if(kind=="Link")Text("Enter a default HTTPS URL. Optional overrides apply in order of weekend, time of day (IST), then device.")
    if(kind=="Event")Text("Public self check-in. Entries are unverified.")
    if(kind=="Lost")Text("Finders can leave a message in your inbox.")
    names().forEach { key -> Field(key,fields[key].orEmpty()){fields[key]=it} }
    Button({call(true)},enabled=!busy){Text(if(id.isEmpty())"Publish and create QR" else "Update published code")}
}


@Composable private fun Art(host:String,token:String){
    val scope=rememberCoroutineScope()
    var prompt by remember{mutableStateOf("")}
    var data by remember{mutableStateOf("")}
    var status by remember{mutableStateOf("")}
    var picture by remember{mutableStateOf<Bitmap?>(null)}
    Text("Only the background prompt goes to the configured image provider. The QR content is added locally. Generating spends one workspace credit and may incur provider charges.")
    Field("Describe a background",prompt){prompt=it.take(400)}
    Field("QR content",data){data=it.take(1200)}
    Button({
        val text=data
        val description=prompt
        status="Generating…"
        picture=null
        scope.launch{
            runCatching{withContext(Dispatchers.IO){
                val code=render(text,Color.BLACK,false,pixels=700)
                val response=request(host,token,"art",JSONObject().put("prompt",description).toString())
                val bytes=java.util.Base64.getDecoder().decode(JSONObject(response).getString("image"))
                val opts=BitmapFactory.Options().apply{inJustDecodeBounds=true}
                BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts)
                require(opts.outWidth in 1..2048 && opts.outHeight in 1..2048)
                val background=BitmapFactory.decodeByteArray(bytes,0,bytes.size)!!
                Bitmap.createBitmap(1024,1024,Bitmap.Config.ARGB_8888).also{
                    val canvas=Canvas(it)
                    canvas.drawBitmap(background,null,Rect(0,0,1024,1024),null)
                    canvas.drawBitmap(code,(1024-code.width)/2f,(1024-code.height)/2f,null)
                }
            }}.onSuccess{picture=it;status=""}.onFailure{status="Check server configuration, credits and code length."}
        }
    },enabled=status!="Generating…" && prompt.isNotBlank() && data.isNotBlank()){Text("Generate · 1 credit")}
    Text(status)
    picture?.let{pic ->
        Image(pic.asImageBitmap(),"QR with artwork",Modifier.fillMaxWidth().height(310.dp))
        Output("art.png","image/png","Save artwork"){pic.compress(Bitmap.CompressFormat.PNG,100,it)}
    }
}
