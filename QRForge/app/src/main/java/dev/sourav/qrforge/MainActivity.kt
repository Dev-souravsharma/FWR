package dev.sourav.qrforge

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import kotlinx.coroutines.*

class Editor : ViewModel(){
    var type by mutableStateOf("Website")
    val fields=mutableStateListOf("","","")
    var tab by mutableIntStateOf(0)
    var style by mutableStateOf(presets.getValue("Lagoon"))
    var logo by mutableStateOf<String?>(null)
    var pending:ByteArray?=null
    private val history=mutableStateListOf<Style>()
    val canUndo get()=history.isNotEmpty()
    fun undo(){ if(canUndo)style=history.removeAt(history.lastIndex) }
    fun update(next:Style){
        if(next==style)return
        if(history.size==40)history.removeAt(0)
        history.add(style)
        style=next
    }
}

class MainActivity:ComponentActivity(){
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val editor=ViewModelProvider(this)[Editor::class.java]
        setContent{
            val colors=if(isSystemInDarkTheme()) darkColorScheme(primary=Color(0xff84e4ce),onPrimary=Color(0xff00372d),
                background=Color(0xff10191f),surface=Color(0xff19262c))
            else lightColorScheme(primary=Color(0xff006754),background=Color(0xfff0f5f5),
                surface=Color.White,onSurface=Color(0xff142338),onBackground=Color(0xff142338))
            MaterialTheme(colorScheme=colors){Studio(editor)}
        }
    }
}

private fun color(hex:String)=Color(android.graphics.Color.parseColor("#$hex"))

@Composable private fun Strip(content:@Composable RowScope.()->Unit){
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp),
        verticalAlignment=Alignment.CenterVertically,content=content)
}

@Composable private fun Chips(items:List<String>,selected:Int,select:(Int)->Unit){
    Strip{
        items.forEachIndexed{i,item->
            val active=selected==i
            Surface(onClick={select(i)},shape=RoundedCornerShape(14.dp),
                color=if(active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                contentColor=if(active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface){
                Box(Modifier.heightIn(min=46.dp).padding(horizontal=15.dp),contentAlignment=Alignment.Center){
                    Text(item,fontWeight=FontWeight.SemiBold,fontSize=14.sp)
                }
            }
        }
    }
}

@Composable private fun Studio(editor:Editor){
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    val palette=MaterialTheme.colorScheme
    val type=editor.type
    val entries=editor.fields.toList()
    val style=editor.style
    val logo=editor.logo
    val sample=entries.all{it.isBlank()}
    val result=remember(type,entries){
        runCatching{if(sample)"https://example.com" else payload(type,entries[0],entries[1],entries[2])}
    }
    val content=result.getOrNull()
    var busy by remember{mutableStateOf(false)}
    val design by key(content,style,logo){
        produceState<Result<Draft>?>(null){
            if(content!=null){
                delay(200)
                value=withContext(Dispatchers.Default){runCatching{draft(content,style,logo)}}
            }
        }
    }
    val current=design?.getOrNull()
    val message=when{
        result.isFailure->result.exceptionOrNull()?.message
        design?.isFailure==true->design?.exceptionOrNull()?.message?:"Try shorter content."
        current==null->"Updating preview…"
        sample->"Sample preview · enter your content to export"
        !current.readable->"Couldn’t read this design. Simplify it or remove the logo."
        else->"✓  Readable preview"
    }
    fun notify(text:String)=Toast.makeText(ctx,text,Toast.LENGTH_LONG).show()
    val pick=rememberLauncherForActivityResult(GetContent()){uri->
        if(uri!=null)scope.launch{
            busy=true
            try{editor.logo=withContext(Dispatchers.IO){ctx.readLogo(uri)}}
            catch(_:Exception){notify("Choose a different image.")}
            finally{busy=false}
        }
    }
    val write:(android.net.Uri?)->Unit={uri->
        val data=editor.pending
        editor.pending=null
        if(uri!=null && data!=null)scope.launch{
            busy=true
            try{
                withContext(Dispatchers.IO){ctx.contentResolver.openOutputStream(uri,"wt")!!.use{it.write(data)}}
                notify("QR saved")
            }catch(_:Exception){notify("Unable to write this file.")}
            finally{busy=false}
        } else if(uri!=null)notify("The export expired. Please save again.")
    }
    val savePng=rememberLauncherForActivityResult(CreateDocument("image/png"),write)
    val saveSvg=rememberLauncherForActivityResult(CreateDocument("image/svg+xml"),write)
    fun export(vector:Boolean,share:Boolean=false){
        val item=current?:return
        if(sample || busy || !item.readable)return
        busy=true
        scope.launch{
            try{
                val bytes=withContext(Dispatchers.Default){item.bytes(vector)}
                if(share){
                    val uri=withContext(Dispatchers.IO){ctx.sharedPng(bytes)}
                    val send=Intent(Intent.ACTION_SEND).apply{
                        this.type="image/png"
                        putExtra(Intent.EXTRA_STREAM,uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    ctx.startActivity(Intent.createChooser(send,"Share QR"))
                }else{
                    editor.pending=bytes
                    if(vector)saveSvg.launch("QRForge.svg") else savePng.launch("QRForge.png")
                }
            }catch(e:Exception){editor.pending=null;notify("Export failed. Try a simpler design.")}
            finally{busy=false}
        }
    }
    val ready=current?.readable==true && !sample && !busy
    Scaffold(containerColor=palette.background,bottomBar={
        Surface(color=palette.surface){
            Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Button({export(false)},Modifier.weight(1.4f),enabled=ready){Text("Save PNG")}
                OutlinedButton({export(true)},Modifier.weight(1f),enabled=ready){Text("SVG")}
                OutlinedButton({export(false,true)},Modifier.weight(1.1f),enabled=ready){Text("Share")}
            }
        }
    }){padding->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding).imePadding()){
            val compact=maxHeight<475.dp
            val side=(maxHeight*.36f).coerceIn(128.dp,280.dp)
            Column(Modifier.fillMaxWidth().then(if(compact)Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .padding(horizontal=16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    Text("QRForge",Modifier.weight(1f),fontSize=23.sp,fontWeight=FontWeight.Bold,letterSpacing=(-.8).sp)
                    TextButton({editor.undo()},enabled=editor.canUndo){Text("Undo")}
                    TextButton({editor.update(Style(pattern=0,eye=0));editor.logo=null}){Text("Reset style")}
                }
                Surface(shape=RoundedCornerShape(26.dp),color=palette.surface){
                    Column(Modifier.fillMaxWidth().padding(12.dp),horizontalAlignment=Alignment.CenterHorizontally){
                        Box(Modifier.size(side),contentAlignment=Alignment.Center){
                            if(current!=null)Image(current.preview.asImageBitmap(),"QR preview",Modifier.fillMaxSize())
                            else if(content!=null && design==null)CircularProgressIndicator()
                            else Text("Preview unavailable")
                        }
                        Text(message.orEmpty(),color=if(ready || sample)palette.primary else palette.onSurface,fontSize=13.sp)
                    }
                }
                if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
                Surface(shape=RoundedCornerShape(16.dp),color=palette.surface){
                    Row(Modifier.fillMaxWidth().padding(4.dp)){
                        listOf("Content","Colors","Shapes","Logo").forEachIndexed { index,title ->
                            val active=editor.tab==index
                            Surface(onClick={editor.tab=index},modifier=Modifier.weight(1f),shape=RoundedCornerShape(13.dp),
                                color=if(active)palette.primary else palette.surface,
                                contentColor=if(active)palette.onPrimary else palette.onSurface){
                                Box(Modifier.heightIn(min=46.dp),contentAlignment=Alignment.Center){
                                    Text(title,fontSize=13.sp,fontWeight=FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
                key(editor.tab){
                    Column(Modifier.fillMaxWidth().then(if(compact)Modifier else Modifier.weight(1f).verticalScroll(rememberScrollState()))
                        .padding(bottom=16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
                        when(editor.tab){
                            0->ContentPanel(editor)
                            1->ColorPanel(editor)
                            2->ShapePanel(editor)
                            else->{
                                Heading("Center logo")
                                Text("Pick a square image with a transparent background for best results. SVG exports embed the logo as a PNG.")
                                Button({pick.launch("image/*")},enabled=!busy){Text(if(logo==null)"Choose image" else "Replace image")}
                                if(logo!=null)OutlinedButton({editor.logo=null}){Text("Remove logo")}
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun Heading(text:String){
    Text(text,fontSize=17.sp,fontWeight=FontWeight.SemiBold)
}

@Composable private fun ContentPanel(e:Editor){
    val keys=formats.keys.toList()
    Chips(keys,keys.indexOf(e.type)){i->
        if(e.type!=keys[i]){
            e.type=keys[i]
            e.fields.indices.forEach{e.fields[it]=""}
        }
    }
    formats.getValue(e.type).forEachIndexed{i,name->
        val secret=e.type=="Wi-Fi" && i==1
        OutlinedTextField(e.fields[i],{if(it.length<=1600)e.fields[i]=it},Modifier.fillMaxWidth(),
            label={Text(name)},shape=RoundedCornerShape(16.dp),
            visualTransformation=if(secret)PasswordVisualTransformation() else VisualTransformation.None,
            singleLine=e.type!="Text" && !name.startsWith("Message") && !name.startsWith("Body"))
    }
    if(e.type=="Wi-Fi")Text("Anyone who scans this code can read the Wi-Fi credentials.")
    if(e.type=="UPI")Text("Verify the payment details before sharing.")
    Heading("Quick styles")
    Strip{
        presets.forEach{(label,preset)->
            OutlinedButton({e.update(preset)}){
                Box(Modifier.size(15.dp).background(color(preset.ink),CircleShape))
                Spacer(Modifier.width(6.dp))
                Text(label)
            }
        }
    }
}

@Composable private fun ColorPanel(e:Editor){
    val s=e.style
    Row(verticalAlignment=Alignment.CenterVertically){
        Text("Diagonal gradient",Modifier.weight(1f),fontWeight=FontWeight.SemiBold)
        Switch(s.blend,{e.update(s.copy(blend=it))})
    }
    ColorField("Ink",s.ink){e.update(s.copy(ink=it))}
    if(s.blend)ColorField("Gradient end",s.end){e.update(s.copy(end=it))}
    ColorField("Background",s.paper,true){e.update(s.copy(paper=it))}
}

@Composable private fun ColorField(name:String,value:String,light:Boolean=false,update:(String)->Unit){
    val choices=if(light)listOf("FFFFFF","F1FAFF","FFF7E0","FCEBF5","E6FFF3","F2E9FF") else
        listOf("101820","123F98","006754","812460","632DA4","943810")
    OutlinedTextField(value,{input->
        val hex=input.removePrefix("#").uppercase()
        if(hex.length<=6 && hex.all{it in "0123456789ABCDEF"})update(hex)
    },Modifier.fillMaxWidth(),label={Text(name)},prefix={Text("#")},singleLine=true)
    Strip{
        choices.forEach{hex->
            Box(Modifier.size(46.dp).clip(CircleShape).background(color(hex))
                .border(if(value==hex)3.dp else 1.dp,MaterialTheme.colorScheme.outline,CircleShape)
                .clickable(onClickLabel="Use $hex"){update(hex)})
        }
    }
}

@Composable private fun ShapePanel(e:Editor){
    val s=e.style
    Heading("Pattern")
    ShapeChoices(patterns,s.pattern,false){e.update(s.copy(pattern=it))}
    Heading("Corner markers")
    ShapeChoices(eyes,s.eye,true){e.update(s.copy(eye=it))}
    Text("Test a printed sample with another phone before making multiple copies.",fontSize=14.sp)
}

@Composable private fun ShapeChoices(labels:List<String>,selected:Int,corner:Boolean,choose:(Int)->Unit){
    val palette=MaterialTheme.colorScheme
    Strip{
        labels.forEachIndexed{i,name->
            val icon by produceState<android.graphics.Bitmap?>(null,i,corner){
                value=withContext(Dispatchers.Default){
                    runCatching{
                        val template=Style(pattern=if(corner)0 else i,eye=if(corner)i else 0)
                        val svg=artwork("A",template)
                        val box=if(corner)"300 300 900 900" else "1170 1170 560 560"
                        raster(svg.replace("0 0 2900 2900",box),112)
                    }.getOrNull()
                }
            }
            Surface(onClick={choose(i)},shape=RoundedCornerShape(16.dp),
                color=palette.surface,
                border=BorderStroke(if(selected==i)2.dp else 1.dp,if(selected==i)palette.primary else palette.outlineVariant)){
                Column(Modifier.width(82.dp).padding(vertical=9.dp),horizontalAlignment=Alignment.CenterHorizontally){
                    Box(Modifier.size(42.dp).clip(RoundedCornerShape(8.dp)).background(Color.White)){
                        icon?.let{Image(it.asImageBitmap(),null,Modifier.fillMaxSize())}
                    }
                    Text(name,Modifier.padding(top=4.dp),fontSize=13.sp)
                }
            }
        }
    }
}
