package dev.sourav.qrlinko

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
    var applied by mutableStateOf<AppliedDesign?>(null)
    var editing by mutableStateOf(false)
    fun begin(ink:Int,rounded:Boolean){
        style=applied?.style ?: Style(ink="%06X".format(ink and 0xffffff),pattern=if(rounded)1 else 0,eye=0)
        logo=applied?.logo
        history.clear()
        tab=0
        editing=true
    }
    fun clear(){
        applied=null
        editing=false
        logo=null
        history.clear()
    }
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


data class AppliedDesign(val style:Style,val logo:String?,val draft:Draft)

@Composable fun DesignDialog(editor:Editor,content:String){
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    var busy by remember {mutableStateOf(false)}
    val style=editor.style
    val logo=editor.logo
    val design by key(content,style,logo){
        produceState<Result<Draft>?>(null){
            delay(180)
            value=withContext(Dispatchers.Default){runCatching{draft(content,style,logo)}}
        }
    }
    val current=design?.getOrNull()
    val ready=current!=null && !busy
    fun close(){if(!busy)editor.editing=false}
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

    val saveSvg=rememberLauncherForActivityResult(CreateDocument("image/svg+xml"),write)
    fun saveVector(){
        val item=current ?: return
        if(busy)return
        busy=true
        scope.launch {
            try {
                val verified=withContext(Dispatchers.Default){item.verifiedExport()!=null}
                if(verified){
                    editor.pending=item.svg.toByteArray()
                    saveSvg.launch("QR Linko.svg")
                }else notify("Couldn’t read this QR. Simplify the style or remove the logo.")
            }catch(e:CancellationException){throw e}
            catch(_:Exception){notify("Could not save SVG.")}
            finally{busy=false}
        }
    }
    AlertDialog(
        onDismissRequest={close()},
        title={Text("Edit design",fontWeight=FontWeight.Bold)},
        text={
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)){
                Box(Modifier.fillMaxWidth().height(190.dp),contentAlignment=Alignment.Center){
                    if(current!=null)Image(current.preview.asImageBitmap(),"Edited QR",Modifier.fillMaxHeight())
                    else if(design==null)CircularProgressIndicator()
                    else Text(if(design?.exceptionOrNull() is IllegalArgumentException)
                        design?.exceptionOrNull()?.message.orEmpty() else "Try shorter content for custom styling.")
                }
                if(current!=null && !current.readable)Text("Preview scan failed. You can apply the design and check it again at export size.")
                if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
                Chips(listOf("Styles","Colors","Shapes","Logo"),editor.tab){editor.tab=it}
                when(editor.tab){
                    0->Presets(editor)
                    1->ColorPanel(editor)
                    2->ShapePanel(editor)
                    else->{
                        Text("Choose a square logo. SVG exports include the logo as a PNG.")
                        Button({pick.launch("image/*")},enabled=!busy){Text(if(logo==null)"Choose logo" else "Replace logo")}
                        if(logo!=null)TextButton({editor.logo=null}){Text("Remove logo")}
                    }
                }
                Strip{
                    TextButton({editor.undo()},enabled=editor.canUndo){Text("Undo style")}
                    TextButton({saveVector()},enabled=ready){Text("Save SVG")}
                }
            }
        },
        dismissButton={TextButton({close()},enabled=!busy){Text("Cancel")}},
        confirmButton={
            Button(onClick={
                // Commit exactly the preview shown, without starting an export job.
                if(current!=null && !busy){
                    editor.applied=AppliedDesign(style,logo,current)
                    editor.editing=false
                }
            },enabled=ready){
                Text(if(design==null) "Rendering…" else "Apply")
            }
        }
    )
}
@Composable private fun Heading(text:String){
    Text(text,fontSize=17.sp,fontWeight=FontWeight.SemiBold)
}

@Composable private fun Presets(e:Editor){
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
