package com.sahiljadhav.sjcodestudio

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewAssetLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipInputStream

private val Bg = Color(0xFF080D14)
private val Panel = Color(0xFF111B27)
private val Cyan = Color(0xFF38DDF5)
private val Muted = Color(0xFF91A4B7)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WebView.setWebContentsDebuggingEnabled(false)
        setContent { MaterialTheme(colorScheme = darkColorScheme(
            primary = Cyan, background = Bg, surface = Panel,
            onPrimary = Color.Black, onBackground = Color.White, onSurface = Color.White
        )) { StudioApp() } }
    }
}

data class Project(val name: String, val dir: File) {
    fun files(): List<File> = dir.walkTopDown().filter { it.isFile }.toList()
    fun entry(): File? = File(dir, "index.html").takeIf { it.exists() }
}

@Composable
fun StudioApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val base = remember { File(context.filesDir, "projects").apply { mkdirs() } }
    var projects by remember { mutableStateOf(loadProjects(base)) }
    var current by remember { mutableStateOf<Project?>(null) }
    var selectedFile by remember { mutableStateOf("index.html") }
    var editorMode by remember { mutableStateOf("TABS") }
    var page by remember { mutableStateOf("HOME") }
    var code by remember { mutableStateOf("") }
    var previewFull by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Ready · Offline") }
    var showCreate by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("My Project") }
    var showFiles by remember { mutableStateOf(false) }

    fun refresh() { projects = loadProjects(base) }
    fun openProject(p: Project) {
        current = p
        selectedFile = p.files().firstOrNull { it.name == "index.html" }?.name
            ?: p.files().firstOrNull()?.name ?: "index.html"
        code = File(p.dir, selectedFile).takeIf { it.exists() }?.readText().orEmpty()
        page = "WORKSPACE"
        status = "Opened ${p.name}"
    }
    fun saveCurrent() {
        val p = current ?: return
        val target = File(p.dir, selectedFile)
        target.parentFile?.mkdirs()
        target.writeText(code)
        status = "Saved"
        refresh()
    }

    val zipPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            val result = withContext(Dispatchers.IO) { importZip(context, uri, base) }
            if (result != null) { refresh(); openProject(result); status = "ZIP imported" }
            else status = "ZIP import failed"
        }
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            val name = queryName(context, uri) ?: "imported.html"
            val content = withContext(Dispatchers.IO) { context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } }
            val p = current ?: createProject(base, "Imported Files").also { refresh(); current = it }
            if (content != null) {
                File(p.dir, name).writeText(content)
                selectedFile = name
                code = content
                refresh()
                status = "File imported"
            }
        }
    }

    if (showCreate) {
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text("Create project") },
            text = { OutlinedTextField(newName, { newName = it }, label = { Text("Project name") }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    val p = createProject(base, newName.ifBlank { "New Project" })
                    File(p.dir, "index.html").writeText(defaultHtml)
                    File(p.dir, "style.css").writeText("body { font-family: sans-serif; padding: 24px; }")
                    File(p.dir, "script.js").writeText("console.log('SJ Code Studio');")
                    refresh(); showCreate = false; openProject(p)
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text("Cancel") } }
        )
    }

    Surface(Modifier.fillMaxSize(), color = Bg) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().background(Panel).padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("SJ CODE STUDIO", color = Cyan, fontWeight = FontWeight.Black, letterSpacing = 1.4.sp)
                    Text(if (current == null) "Offline Development Workspace" else current!!.name,
                        color = Muted, fontSize = 11.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(onClick = { zipPicker.launch("application/zip") }) {
                        Icon(Icons.Default.FolderZip, null, tint = Cyan)
                    }
                    IconButton(onClick = { showCreate = true }) {
                        Icon(Icons.Default.AddCircleOutline, null, tint = Cyan)
                    }
                }
            }

            if (page == "HOME" || current == null) {
                HomeScreen(projects, onCreate = { showCreate = true }, onImport = { zipPicker.launch("application/zip") }, onOpen = { openProject(it) })
            } else {
                Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ModeButton("CODE", page == "WORKSPACE", { page = "WORKSPACE" })
                    ModeButton("PREVIEW", page == "PREVIEW", { saveCurrent(); page = "PREVIEW" })
                    ModeButton("PROJECTS", false, { saveCurrent(); current = null; page = "HOME"; refresh() })
                }
                if (page == "WORKSPACE") {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ModeButton("Tabbed", editorMode == "TABS", {
                            if (editorMode == "COMBINED") saveCombined(current!!, code)
                            editorMode = "TABS"
                            selectedFile = "index.html"
                            code = File(current!!.dir, selectedFile).takeIf { it.exists() }?.readText().orEmpty()
                        })
                        ModeButton("Combined", editorMode == "COMBINED", {
                            if (editorMode == "TABS") saveCurrent()
                            editorMode = "COMBINED"
                            code = combinedText(current!!)
                        })
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = { filePicker.launch("*/*") }) { Text("+ File") }
                    }
                    if (editorMode == "TABS") {
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            current!!.files().filter { it.extension.lowercase() in listOf("html","htm","css","js","json") }.forEach { f ->
                                ModeButton(f.name, selectedFile == f.name, {
                                    saveCurrent(); selectedFile = f.relativeTo(current!!.dir).invariantSeparatorsPath
                                    code = f.readText()
                                })
                            }
                        }
                    } else {
                        Text("Combined view · file sections are labelled", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp))
                    }
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = { code = code }) { Text("Editor") }
                        TextButton(onClick = { val clip = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager; clip.setPrimaryClip(android.content.ClipData.newPlainText("code", code)); status = "Copied" }) { Text("Copy All") }
                        TextButton(onClick = {
                            val clip = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            code = clip.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                            status = "Pasted"
                        }) { Text("Paste") }
                        TextButton(onClick = {
                            if (editorMode == "TABS") saveCurrent() else saveCombined(current!!, code)
                            status = "Saved"
                            refresh()
                        }) { Text("Save") }
                    }
                    OutlinedTextField(
                        value = code, onValueChange = { code = it; status = "Unsaved changes" },
                        modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 10.dp),
                        textStyle = TextStyle(color = Color(0xFFE5F3FF), fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 18.sp),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrect = false),
                        placeholder = { Text("Paste or write your code here…", color = Muted) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Cyan, unfocusedBorderColor = Color(0xFF294052),
                            cursorColor = Cyan, focusedContainerColor = Panel, unfocusedContainerColor = Panel
                        )
                    )
                    Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(status, color = Muted, fontSize = 11.sp)
                        Button(onClick = {
                            if (editorMode == "TABS") saveCurrent()
                            else { saveCombined(current!!, code); refresh(); status = "Combined project saved" }
                            page = "PREVIEW"
                        }) { Icon(Icons.Default.PlayArrow, null); Text(" Run Preview") }
                    }
                } else {
                    PreviewScreen(project = current!!, modifier = Modifier.weight(1f))
                    Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(status, color = Muted, fontSize = 11.sp)
                        Button(onClick = {
                            page = "WORKSPACE"
                            code = if (editorMode == "TABS") File(current!!.dir, selectedFile).takeIf { it.exists() }?.readText().orEmpty()
                                   else combinedText(current!!)
                        }) { Text("Back to Code") }
                    }
                }
            }
        }
    }
}

@Composable
fun HomeScreen(projects: List<Project>, onCreate: () -> Unit, onImport: () -> Unit, onOpen: (Project) -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Your workspace", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text("Projects stay on this phone. No account or internet required.", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = onCreate, modifier = Modifier.weight(1f)) { Icon(Icons.Default.Add, null); Text(" New") }
            OutlinedButton(onClick = onImport, modifier = Modifier.weight(1f)) { Icon(Icons.Default.FolderZip, null); Text(" Import ZIP") }
        }
        Spacer(Modifier.height(18.dp))
        Text("SAVED PROJECTS", color = Cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        if (projects.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No projects yet\nCreate a project or import a ZIP.", color = Muted)
            }
        } else LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(projects) { p ->
                Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth().clickable { onOpen(p) }) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Code, null, tint = Cyan, modifier = Modifier.size(30.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.name, color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text("${p.files().size} files · Local project", color = Muted, fontSize = 11.sp)
                        }
                        Icon(Icons.Default.ChevronRight, null, tint = Muted)
                    }
                }
            }
        }
    }
}

@Composable
fun ModeButton(label: String, selected: Boolean, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = if (selected) Color.Black else Cyan),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (selected) Cyan else Color(0xFF315064)),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.heightIn(min = 38.dp)
    ) { if (selected) Text(label, fontWeight = FontWeight.Bold) else Text(label) }
}

@Composable
fun PreviewScreen(project: Project, modifier: Modifier = Modifier) {
    var refreshKey by remember { mutableIntStateOf(0) }
    val html = remember(project, refreshKey) { buildPreviewHtml(project) }
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("LIVE PREVIEW", color = Cyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            TextButton(onClick = { refreshKey++ }) { Icon(Icons.Default.Refresh, null); Text("Refresh") }
        }
        AndroidView(
            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    webChromeClient = WebChromeClient()
                    webViewClient = WebViewClient()
                }
            },
            update = { it.loadDataWithBaseURL("https://appassets.androidplatform.net/", html, "text/html", "UTF-8", null) }
        )
    }
}

private fun loadProjects(base: File): List<Project> =
    base.listFiles()?.filter { it.isDirectory }?.sortedByDescending { it.lastModified() }?.map { Project(it.name, it) } ?: emptyList()

private fun safeName(name: String): String = name.replace(Regex("[^A-Za-z0-9._ -]"), "_").trim().ifBlank { "Project" }

private fun createProject(base: File, name: String): Project {
    val dir = File(base, safeName(name) + "_" + System.currentTimeMillis())
    dir.mkdirs()
    return Project(name, dir)
}

private fun queryName(context: android.content.Context, uri: Uri): String? {
    context.contentResolver.query(uri, null, null, null, null)?.use { c ->
        val index = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
        if (c.moveToFirst() && index >= 0) return c.getString(index)
    }
    return uri.lastPathSegment?.substringAfterLast('/')
}

private fun importZip(context: android.content.Context, uri: Uri, base: File): Project? {
    return try {
        val name = queryName(context, uri)?.substringBeforeLast('.') ?: "Imported Project"
        val p = createProject(base, name)
        context.contentResolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input).use { zip ->
                var entry = zip.nextEntry
                var count = 0
                while (entry != null) {
                    val dest = File(p.dir, entry.name).canonicalFile
                    if (!dest.path.startsWith(p.dir.canonicalPath + File.separator) && dest != p.dir.canonicalFile) {
                        throw SecurityException("Unsafe ZIP path")
                    }
                    if (entry.isDirectory) dest.mkdirs()
                    else {
                        count++
                        if (count > 3000) throw IllegalArgumentException("Too many files")
                        dest.parentFile?.mkdirs()
                        dest.outputStream().use { out -> zip.copyTo(out) }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        }
        p
    } catch (_: Exception) { null }
}

private fun combinedText(p: Project): String {
    var html = p.entry()?.readText() ?: defaultHtml
    val css = File(p.dir, "style.css")
    val js = File(p.dir, "script.js")
    if (css.exists() && !html.contains("<style", ignoreCase = true)) {
        html = html.replace("</head>", "<style>\n${css.readText()}\n</style>\n</head>", ignoreCase = true)
    }
    if (js.exists() && !html.contains("<script", ignoreCase = true)) {
        html = html.replace("</body>", "<script>\n${js.readText()}\n</script>\n</body>", ignoreCase = true)
    }
    return html
}

private fun saveCombined(p: Project, source: String) {
    // Combined mode is one complete HTML document. Inline style/script blocks are
    // extracted back into the project's separate files so Tabbed mode stays in sync.
    val styleRegex = Regex("<style[^>]*>([\\s\\S]*?)</style>", RegexOption.IGNORE_CASE)
    val scriptRegex = Regex("<script(?![^>]*\\bsrc\\s*=)[^>]*>([\\s\\S]*?)</script>", RegexOption.IGNORE_CASE)
    val css = styleRegex.find(source)?.groupValues?.getOrNull(1)
    val js = scriptRegex.find(source)?.groupValues?.getOrNull(1)
    var html = source
    if (css != null) {
        File(p.dir, "style.css").writeText(css.trim())
        html = styleRegex.replaceFirst(html, "")
    }
    if (js != null) {
        File(p.dir, "script.js").writeText(js.trim())
        html = scriptRegex.replaceFirst(html, "")
    }
    File(p.dir, "index.html").writeText(html)
}

private fun buildPreviewHtml(p: Project): String {
    val index = p.entry()
    if (index == null) return "<h2>No index.html found</h2><p>Add an index.html file to preview this project.</p>"
    var html = index.readText()
    val css = File(p.dir, "style.css")
    val js = File(p.dir, "script.js")
    if (css.exists() && !html.contains("style.css")) html = html.replace("</head>", "<style>${css.readText()}</style></head>", ignoreCase = true)
    if (js.exists() && !html.contains("script.js")) html = html.replace("</body>", "<script>${js.readText()}</script></body>", ignoreCase = true)
    return html
}

private val defaultHtml = """<!doctype html>
<html>
<head>
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>My Project</title>
<style>body{font-family:Arial,sans-serif;background:#0b1220;color:white;padding:24px}button{padding:12px 18px;border:1px solid #38ddf5;border-radius:12px;background:transparent;color:#38ddf5}</style>
</head>
<body>
<h1>Hello, SJ Code Studio!</h1>
<p>Edit this project and tap Run Preview.</p>
<button onclick="document.querySelector('p').textContent='It works offline!'">Test Button</button>
</body>
</html>"""
