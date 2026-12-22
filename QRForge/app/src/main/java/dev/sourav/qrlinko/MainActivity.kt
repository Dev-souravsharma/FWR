package dev.sourav.qrlinko
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import android.content.*
import dev.sourav.qrlinko.security.*
import androidx.compose.ui.res.stringResource
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.*
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.*
import org.json.JSONArray
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val session = androidx.lifecycle.ViewModelProvider(this)[ScanSession::class.java]
        if (savedInstanceState == null) {
            runCatching {
                sharedLink(intent.action,intent.type,intent.getCharSequenceExtra(Intent.EXTRA_TEXT))
            }.getOrNull()?.let(session::receive)
        }
        setContent {
            val colors = if (isSystemInDarkTheme()) darkColorScheme(
                primary = Color(0xff7fe1cd), background = Color(0xff101c29),
                surface = Color(0xff152332), onPrimary = Color(0xff00382e)
            ) else lightColorScheme(
                primary = Color(0xff006b5c), background = Color(0xffeff4f7),
                surface = Color.White, onSurface = Color(0xff142841)
            )
            MaterialTheme(colorScheme = colors) { Studio(androidx.lifecycle.ViewModelProvider(this@MainActivity)[Editor::class.java],session) }
        }
    }
}
private val inks = listOf(0xff142841,0xff006354,0xff304eb0,0xff672395,0xff982549).map { Color(it) }
@Composable
private fun Studio(editor: Editor, session: ScanSession) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val prefs = remember { ctx.getSharedPreferences("codes",Context.MODE_PRIVATE) }
    var saved by remember {
        val json = JSONArray(prefs.getString("items","[]") ?: "[]")
        mutableStateOf(List(json.length()) { json.getString(it) })
    }
    fun store(entries: List<String>) {
        saved = entries.distinct().take(50)
        prefs.edit().putString("items",JSONArray(saved).toString()).apply()
    }
    fun tell(message: String) = Toast.makeText(ctx,message,Toast.LENGTH_SHORT).show()
    var page by rememberSaveable { mutableIntStateOf(if (session.content.isEmpty()) 0 else 1) }
    var type by rememberSaveable { mutableStateOf("Website") }
    var a by rememberSaveable { mutableStateOf("") }
    var b by rememberSaveable { mutableStateOf("") }
    var c by rememberSaveable { mutableStateOf("") }
    var ink by rememberSaveable { mutableIntStateOf(0) }
    var rounded by rememberSaveable { mutableStateOf(false) }
    var result by rememberSaveable { mutableStateOf("") }
    val scanned = session.content
    val security = remember { SecurityStore(ctx) }
    var viewingScan by rememberSaveable { mutableStateOf(scanned.isNotEmpty()) }
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    fun show(value: String) {
        keyboard?.hide()
        bitmap = null
        editor.clear()
        result = value
        page = 0
        scope.launch { scroll.scrollTo(0) }
    }
    LaunchedEffect(result,ink,rounded) {
        bitmap = null
        if (result.isNotEmpty()) {
            try {
                bitmap = withContext(Dispatchers.Default) { render(result,inks[ink].toArgb(),rounded) }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { result = ""; tell("Could not encode this content. Try a shorter value.") }
        }
    }
    fun read(uri: Uri, photo: Boolean = false) {
        busy = true
        scope.launch {
            try {
                val image = withContext(Dispatchers.IO) { InputImage.fromFilePath(ctx,uri) }
                decode(image) {
                    busy = false
                    if (it.isNullOrEmpty()) {
                        tell("No QR found. Try a closer, sharper photo.")
                    } else {
                        session.receive(it)
                        viewingScan = page == 1
                    }
                }
            } catch (_: Exception) { busy = false; tell("Unable to read image.") }
            finally { if (photo) ctx.imageFile("camera.jpg").delete() }
        }
    }
    val camera = rememberLauncherForActivityResult(TakePicture()) {
        if (it) read(ctx.imageUri("camera.jpg"),true) else ctx.imageFile("camera.jpg").delete()
    }
    val gallery = rememberLauncherForActivityResult(GetContent()) { if (it != null) read(it) }
    val save = rememberLauncherForActivityResult(CreateDocument("image/png")) { uri ->
        if (uri != null) scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    ctx.imageFile("export.png").inputStream().use { input ->
                        checkNotNull(ctx.contentResolver.openOutputStream(uri)).use { input.copyTo(it) }
                    }
                }
                tell("PNG saved")
            } catch (_: Exception) { tell("Couldn't save the file.") }
        }
    }
    fun export(image: Bitmap, share: Boolean) {
        val design = editor.applied?.draft
        busy = true
        scope.launch {
            try {
                val output = if (design == null) image else {
                    withContext(Dispatchers.Default) { design.verifiedExport() } ?: run {
                        tell("Couldn’t read this QR. Simplify the style or remove the logo.")
                        return@launch
                    }
                }
                val name = if (share) "QR Linko-${System.currentTimeMillis()}.png" else "export.png"
                withContext(Dispatchers.IO) {
                    ctx.imageFile(name).outputStream().use { check(output.compress(Bitmap.CompressFormat.PNG,100,it)) }
                }
                if (share) {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "image/png"
                        putExtra(Intent.EXTRA_STREAM,ctx.imageUri(name))
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    ctx.startActivity(Intent.createChooser(intent,"Share QR code"))
                } else save.launch("QR Linko.png")
            } catch (_: Exception) { tell("Could not export this image.") }
            finally { busy = false }
        }
    }
    if (page == 1 && viewingScan && scanned.isNotEmpty()) {
        ScanResultScreen(
            content = scanned,
            store = security,
            session = session,
            onBack = { viewingScan = false },
            onClear = {
                session.content = ""
                viewingScan = false
            },
            onCopy = {
                val clip = ClipData.newPlainText("QR", scanned)
                clip.description.extras = android.os.PersistableBundle().apply {
                    // Suppress sensitive clipboard previews on supported Android versions.
                    putBoolean("android.content.extra.IS_SENSITIVE", true)
                }
                ctx.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(clip)
                tell("Copied")
            },
            onRecreate = {
                viewingScan = false
                show(scanned)
            }
        )
        return
    }
    BackHandler(page != 0 || result.isNotEmpty()) {
        if (page != 0) page = 0 else { editor.clear(); result = "" }
    }
    val tabs = listOf("Create","Scan","Saved")
    val palette = MaterialTheme.colorScheme
    Scaffold(bottomBar = {
        NavigationBar(containerColor = palette.surface) {
            tabs.forEachIndexed { i, label ->
                NavigationBarItem(selected = page == i, onClick = {
                    keyboard?.hide()
                    page = i
                    scope.launch { scroll.scrollTo(0) }
                }, icon = {
                    if (i == 1) Glyph("Scan") else Icon(if (i == 0) Icons.Default.Add else Icons.Default.Favorite,null)
                },colors = NavigationBarItemDefaults.colors(indicatorColor = palette.primary.copy(alpha = .13f),
                    selectedIconColor = palette.primary, selectedTextColor = palette.primary),
                    label = { Text(label,fontWeight = FontWeight.SemiBold) })
            }
        }
    }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().imePadding().verticalScroll(scroll)
            .padding(20.dp),verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.mark),null,Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(androidx.compose.ui.res.colorResource(R.color.link_navy)))
                Spacer(Modifier.width(10.dp))
                Text(androidx.compose.ui.res.stringResource(R.string.app_name),fontWeight = FontWeight.Bold,fontSize = 21.sp,letterSpacing = (-0.6).sp)
                Spacer(Modifier.weight(1f))
                Text("On device",Modifier.background(palette.primary.copy(alpha = .10f),CircleShape).padding(horizontal = 12.dp,vertical = 6.dp),
                    color = palette.primary,fontSize = 12.sp,fontWeight = FontWeight.SemiBold)
            }
            Banner(when(page) { 1 -> "Scan a code"; 2 -> "Saved codes"; else -> if (result.isEmpty()) "Create a code" else "Your QR code" },
                when(page) { 1 -> "CAMERA  /  GALLERY"; 2 -> "MY COLLECTION"; else -> if (result.isEmpty()) "QR STUDIO" else "STYLE & EXPORT" })
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            when (page) {
                0 -> if (result.isEmpty()) {
                    var expanded by remember { mutableStateOf(false) }
                    var reveal by remember(type) { mutableStateOf(false) }
                    val quick = listOf("Website","Wi-Fi","Text","UPI")
                    Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        (quick + "More").forEach { key ->
                            val selected = type == key || (key == "More" && type !in quick)
                            Surface(onClick = {
                                if (key == "More") expanded = true
                                else if (key != type) { type = key; a = ""; b = ""; c = "" }
                            },modifier = Modifier.weight(1f),shape = RoundedCornerShape(17.dp),
                                color = if (selected) palette.primary else palette.surface,
                                contentColor = if (selected) palette.onPrimary else palette.onSurface) {
                                Column(Modifier.padding(vertical = 12.dp),horizontalAlignment = Alignment.CenterHorizontally) {
                                    Glyph(key)
                                    Spacer(Modifier.height(6.dp))
                                    Text(if (key == "Website") "Link" else key,fontSize = 12.sp,fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                    if (expanded) AlertDialog(onDismissRequest = { expanded = false },
                        title = { Text("More code types") },
                        text = {
                            Column(Modifier.verticalScroll(rememberScrollState())) {
                                formats.keys.filterNot { it in quick }.forEach { key ->
                                    DropdownMenuItem(text = { Text(key) },onClick = {
                                        if (key != type) { type = key; a = ""; b = ""; c = "" }
                                        expanded = false
                                    })
                                }
                            }
                        },confirmButton = { TextButton({ expanded = false }) { Text("Close") } })
                    Panel {
                        Text(if (type == "Wi-Fi") "Network details" else "$type details",
                            fontSize = 20.sp,fontWeight = FontWeight.Bold)
                        formats.getValue(type).forEachIndexed { i, label ->
                            val secret = type == "Wi-Fi" && i == 1
                            val multi = type == "Text" || label.startsWith("Body") || label.startsWith("Message")
                            OutlinedTextField(listOf(a,b,c)[i],{ value ->
                                if (value.length <= 2000) when(i) { 0 -> a = value; 1 -> b = value; else -> c = value }
                            },Modifier.fillMaxWidth(),label = { Text(if (secret) "WPA password" else label) },
                                trailingIcon = if (secret) {{ TextButton({ reveal = !reveal }) { Text(if (reveal) "Hide" else "Show") } }} else null,
                                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                    keyboardType = if (secret) KeyboardType.Password else if (type == "Website") KeyboardType.Uri else KeyboardType.Text),
                                visualTransformation = if (secret && !reveal) PasswordVisualTransformation() else VisualTransformation.None,
                                singleLine = !multi,minLines = if (type == "Text") 4 else 1,
                                colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = palette.outlineVariant),
                                shape = RoundedCornerShape(15.dp))
                        }
                        if (type == "Wi-Fi") Text("Leave blank for an open network. Anyone who scans this code can read the password.",
                            style = MaterialTheme.typography.bodySmall,color = palette.onSurfaceVariant)
                        if (type == "UPI") Text("Verify the payee before sharing.",style = MaterialTheme.typography.bodySmall)
                        Button({
                            try { show(payload(type,a,b,c)) }
                            catch (e: IllegalArgumentException) { tell(e.message ?: "Check your input.") }
                        },Modifier.fillMaxWidth().heightIn(min = 54.dp),shape = RoundedCornerShape(16.dp)) {
                            Text("Generate QR code",fontWeight = FontWeight.Bold,fontSize = 16.sp)
                            Spacer(Modifier.width(10.dp))
                            Icon(Icons.Default.KeyboardArrowRight,null)
                        }
                    }
                } else {
                    val image = editor.applied?.draft?.preview ?: bitmap
                    if (editor.editing) DesignDialog(editor, result)
                    Panel {
                        Box(Modifier.fillMaxWidth().background(Color.White,RoundedCornerShape(20.dp)),contentAlignment = Alignment.Center) {
                            if (image == null) CircularProgressIndicator()
                            else Image(image.asImageBitmap(),"Generated QR code",Modifier.size(280.dp).clip(RoundedCornerShape(18.dp)))
                        }
                        if (editor.applied == null) {
                            Text("Ink color",fontWeight = FontWeight.Bold)
                            Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.SpaceBetween) {
                                inks.forEachIndexed { i, color ->
                                    Box(Modifier.size(44.dp).background(color,CircleShape).clickable { ink = i },contentAlignment = Alignment.Center) {
                                        if (ink == i) Icon(Icons.Default.Check,"Selected ink",tint = Color.White)
                                    }
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Rounded dots",Modifier.weight(1f))
                                Switch(rounded,{ rounded = it })
                            }
                        } else {
                            if (editor.applied?.draft?.readable == false) {
                                Text("Preview scan failed. Save and Share will check the full-size QR.",
                                    style = MaterialTheme.typography.bodySmall)
                            }
                            TextButton({ editor.clear() }) { Text("Restore original") }
                        }
                        OutlinedButton({ editor.begin(inks[ink].toArgb(), rounded) },
                            Modifier.fillMaxWidth(), enabled = image != null && !busy) {
                            Text("Edit design")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button({ image?.let { export(it,false) } },Modifier.weight(1f),enabled = image != null && !busy) { Text("Save PNG") }
                        OutlinedButton({ image?.let { export(it,true) } },Modifier.weight(1f),enabled = image != null && !busy) { Text("Share") }
                    }
                    if (!result.trimStart().startsWith("WIFI:",true)) {
                        TextButton({ store(listOf(result) + saved); tell("Saved on device") },enabled = result !in saved) {
                            Text(if (result in saved) "In saved codes" else "Keep in saved codes")
                        }
                    }
                    OutlinedButton({ editor.clear(); result = "" },Modifier.fillMaxWidth()) { Text("Back to creator") }
                }
                1 -> {
                    Panel {
                        Text("Scan from a photo",fontWeight = FontWeight.Bold,fontSize = 20.sp)
                        Text("Keep all four corners in view. You can also pick a screenshot.",color = palette.onSurfaceVariant)
                        Button({ try { camera.launch(ctx.imageUri("camera.jpg")) } catch (_: Exception) { tell("Camera unavailable. Choose an image.") } },
                            Modifier.fillMaxWidth(),enabled = !busy) { Text("Take a photo") }
                        OutlinedButton({ gallery.launch("image/*") },Modifier.fillMaxWidth(),enabled = !busy) { Text("Choose image") }
                        Text("Scanned links never open automatically.",style = MaterialTheme.typography.bodySmall)
                    }
                    Panel {
                        Text(stringResource(R.string.sec_manual),style = MaterialTheme.typography.titleLarge)
                        ScanTools(security,!busy) {
                            keyboard?.hide()
                            session.receive(it)
                            viewingScan = true
                        }
                    }
                    if (scanned.isNotEmpty()) {
                        OutlinedButton({ viewingScan = true }, Modifier.fillMaxWidth(), enabled = !busy) {
                            Text("View last scan")
                        }
                    }
                }
                else -> {
                    if (saved.isEmpty()) {
                        Panel {
                            Icon(Icons.Default.Favorite,null,tint = palette.primary,modifier = Modifier.size(32.dp))
                            Text("Your collection is empty",style = MaterialTheme.typography.titleLarge)
                            Text("Generate a code and choose “Keep in saved codes” to find it here.")
                            Button({ show("") }) { Text("Create a code") }
                        }
                    } else Text("${saved.size} of 50 saved on this device",color = palette.onSurfaceVariant)
                    saved.forEach { item ->
                        Surface(shape = RoundedCornerShape(18.dp)) {
                            Row(Modifier.fillMaxWidth().padding(12.dp),verticalAlignment = Alignment.CenterVertically) {
                                Text(item,Modifier.weight(1f).clickable { show(item) }.padding(8.dp),maxLines = 3)
                                IconButton({ show(item) }) { Icon(Icons.Default.KeyboardArrowRight,"Show code") }
                                IconButton({ store(saved - item) }) { Icon(Icons.Default.Delete,"Delete") }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScanResultScreen(
    content: String,
    store: SecurityStore,
    session: ScanSession,
    onBack: () -> Unit,
    onClear: () -> Unit,
    onCopy: () -> Unit,
    onRecreate: () -> Unit
) {
    BackHandler(onBack = onBack)
    val palette = MaterialTheme.colorScheme
    Scaffold { padding ->
        Column(Modifier.padding(padding).fillMaxSize().padding(horizontal = 20.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text("Back") }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onClear) { Text("Clear", color = palette.error) }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Banner(stringResource(R.string.sec_offline), "QR LINKO")
                SecurityReport(content,store,session.recording) { session.recording = false }
                Panel {
                    Text("Scanned content", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    if (content.trimStart().startsWith("WIFI:",true) || content.trimStart().startsWith("upi:",true))
                        Text(stringResource(R.string.sec_private_data))
                    else SelectionContainer { Text(content, Modifier.fillMaxWidth()) }
                }
                Text("Scanned links never open automatically.", color = palette.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(4.dp))
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onCopy, Modifier.weight(1f)) { Text("Copy contents") }
                Button(onRecreate, Modifier.weight(1f)) { Text("Recreate code") }
            }
        }
    }
}

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(),shape = RoundedCornerShape(24.dp),shadowElevation = 1.dp) {
        Column(Modifier.padding(18.dp),verticalArrangement = Arrangement.spacedBy(14.dp),content = content)
    }
}

@Composable
private fun Banner(title: String, caption: String) {
    val mint = Color(0xff76f1cd)
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
        .background(Brush.linearGradient(listOf(Color(0xff11233e),Color(0xff114c53))))) {
        androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
            val center = Offset(size.width - 36.dp.toPx(),size.height * .48f)
            repeat(5) { i ->
                drawCircle(mint.copy(alpha = .13f), (28 + 16*i).dp.toPx(),center,
                    style = Stroke(1.dp.toPx()))
            }
            val unit = 6.dp.toPx()
            val pattern = listOf("1110101","1010011","1110100","0001011","1011101","0110010","1101101")
            pattern.forEachIndexed { y, row ->
                row.forEachIndexed { x, bit ->
                    if (bit == '1') drawRect(mint,center + Offset((x-3.5f)*unit,(y-3.5f)*unit),Size(unit*.84f,unit*.84f))
                }
            }
        }
        Column(Modifier.padding(start = 20.dp,end = 70.dp,top = 21.dp,bottom = 21.dp)) {
            Text(caption,color = mint,fontSize = 11.sp,letterSpacing = 1.6.sp,fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(title,color = Color.White,fontSize = 27.sp,lineHeight = 32.sp,
                letterSpacing = (-.8).sp,fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun Glyph(kind: String) {
    val color = LocalContentColor.current
    if (kind == "UPI" || kind == "Text") {
        Box(Modifier.size(24.dp),contentAlignment = Alignment.Center) {
            Text(if (kind == "UPI") "₹" else "Tt",fontSize = 19.sp,lineHeight = 22.sp,fontWeight = FontWeight.Bold)
        }
        return
    }
    androidx.compose.foundation.Canvas(Modifier.size(24.dp)) {
        val u = size.width / 24f
        val pen = Stroke(2*u,cap = StrokeCap.Round)
        fun p(x: Int,y: Int) = Offset(x*u,y*u)
        fun line(a: Offset,b: Offset) = drawLine(color,a,b,2*u,StrokeCap.Round)
        when (kind) {
            "Wi-Fi" -> {
                for (r in listOf(6,10,14)) drawArc(color,225f,90f,false,p(12-r,19-r),Size(2*r*u,2*r*u),style = pen)
                drawCircle(color,1.6f*u,p(12,19))
            }
            "Website" -> {
                drawCircle(color,9*u,style = pen)
                drawOval(color,p(8,3),Size(8*u,18*u),style = pen)
                line(p(3,12),p(21,12))
            }
            "Scan" -> {
                for (x in listOf(3,21)) for (y in listOf(3,21)) {
                    line(p(x,y),p(if (x == 3) 8 else 16,y))
                    line(p(x,y),p(x,if (y == 3) 8 else 16))
                }
                line(p(5,12),p(19,12))
            }
            else -> for (x in listOf(5,12,19)) drawCircle(color,1.8f*u,p(x,12))
        }
    }
}
