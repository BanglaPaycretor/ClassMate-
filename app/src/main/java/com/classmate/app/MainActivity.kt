package com.classmate.app

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.room.Room
import com.classmate.app.data.local.*
import com.classmate.app.data.sync.SyncWorker
import com.classmate.app.export.ExportConfig
import com.classmate.app.export.NotePdfExporter
import com.classmate.app.security.BiometricLockManager
import kotlinx.coroutines.launch
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import com.classmate.app.editor.NoteInsertTemplates
import com.classmate.app.editor.UndoRedoTextBuffer
import com.classmate.app.ui.MySubjectsSection
import com.classmate.app.ui.NotebookFormattingBar

class MainActivity : FragmentActivity() {

    private lateinit var db: ClassMateDatabase

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        db = Room.databaseBuilder(applicationContext, ClassMateDatabase::class.java, "classmate.db")
            .fallbackToDestructiveMigration()
            .build()

        setContent {
            ClassMateRoot(activity = this, db = db)
        }
    }
}

private enum class AppTab(val label: String) {
    HOME("Home"),
    NOTES("Notes"),
    SUBJECTS("Subjects"),
    CREATE("Create"),
    PLANNER("Planner"),
    PROFILE("Profile")
}

private data class StrokePath(
    val points: List<Offset>,
    val color: Color,
    val width: Float,
    val eraser: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ClassMateRoot(activity: FragmentActivity, db: ClassMateDatabase) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dao = remember { db.dao() }

    val ownerUid = "local_student"
    val notebooks by dao.observeNotebooks(ownerUid).collectAsState(initial = emptyList())

    var darkMode by remember { mutableStateOf(false) }
    var isLocked by remember { mutableStateOf(false) }
    var activeTab by remember { mutableStateOf(AppTab.HOME) }
    var selectedNotebook by remember { mutableStateOf<NotebookEntity?>(null) }
    var institutionName by remember { mutableStateOf("ClassMate! Academy") }
    var watermarkEnabled by remember { mutableStateOf(true) }

    var editorTitle by remember { mutableStateOf("নতুন ক্লাস নোট") }
    var editorSubject by remember { mutableStateOf("সাধারণ") }
    var editorBody by remember { mutableStateOf("") }
    var drawMode by remember { mutableStateOf(false) }
    var eraserMode by remember { mutableStateOf(false) }
    val strokes = remember { mutableStateListOf<StrokePath>() }
    var currentStroke by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var statusMsg by remember { mutableStateOf("Offline Ready ✓") }

    val examName by remember { mutableStateOf("Final Exam") }
    val examDaysLeft by remember { mutableIntStateOf(14) }
    val todos = remember { mutableStateListOf("অধ্যায় ১ রিভিশন", "ল্যাব রিপোর্ট জমা", "MCQ প্র্যাকটিস") }
    var newTodo by remember { mutableStateOf("") }
    var formatState by remember { mutableStateOf(EditorFormattingState()) }
val undoBuffer = remember { UndoRedoTextBuffer("") }
var canUndo by remember { mutableStateOf(false) }
var canRedo by remember { mutableStateOf(false) }
val subjects = remember {
    mutableStateListOf(
        SubjectEntity("s_math", ownerUid, "Math", "Science"),
        SubjectEntity("s_eng", ownerUid, "English", "Languages")
    )
}

    fun saveCurrentNote() {
        scope.launch {
            val id = selectedNotebook?.id ?: "nb_${System.currentTimeMillis()}"
            val entity = NotebookEntity(
                id = id,
                ownerUid = ownerUid,
                title = editorTitle.ifBlank { "Untitled Note" },
                subject = editorSubject.ifBlank { "General" },
                coverColor = 0xFF0F766E,
                updatedAt = System.currentTimeMillis(),
                syncState = SyncState.PENDING
            )
            dao.upsertNotebook(entity)
            dao.upsertPage(
                PageEntity(
                    id = "${id}_p1",
                    notebookId = id,
                    ownerUid = ownerUid,
                    pageNumber = 1,
                    textContent = editorBody,
                    updatedAt = System.currentTimeMillis(),
                    syncState = SyncState.PENDING
                )
            )
            selectedNotebook = entity
            statusMsg = "Saved locally • Sync queued"Person
            SyncWorker.enqueueSync(context)
        }
    }

    MaterialTheme(colorScheme = if (darkMode) darkColorScheme() else lightColorScheme()) {
        if (isLocked) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("ClassMate! Locked", style = MaterialTheme.typography.headlineSmall)
                    Button(onClick = {
                        if (BiometricLockManager.canAuthenticate(activity)) {
                            BiometricLockManager.authenticate(
                                activity = activity,
                                onSuccess = { isLocked = false },
                                onError = { isLocked = false }
                            )
                        } else {
                            isLocked = false
                        }
                    }) {
                        Text("Unlock with Biometric / PIN")
                    }
               Person
                }
            return@MaterialTheme
        }

        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("ClassMate!", fontWeight = FontWeight.Bold) },
                    actions = {
                        IconButton(onClick = { saveCurrentNote() }) {
                            Icon(Icons.Outlined.Save, "Save")
                        }
                        IconButton(onClick = {
                            val file = NotePdfExporter.exportPageToPdf(
                                context = context,
                                bodyText = editorBody.ifBlank { "ClassMate! Note" },
                                config = ExportConfig(
                                    title = editorTitle,
                                    subject = editorSubject,
                                    institutionName = institutionName,
                                    watermarkEnabled = watermarkEnabled,
                                    pageNumber = 1
                                )
                            )
                            NotePdfExporter.sharePdf(context, file)
                        }) {
                            Icon(Icons.Outlined.PictureAsPdf, "Export PDF")
                        }
                    }
                )
            },
            bottomBar = {
                NavigationBar {
                    AppTab.entries.forEach { tab ->
                        val icon = when (tab) {
                            AppTab.HOME -> Icons.Outlined.Home
                            AppTab.NOTES -> Icons.Outlined.MenuBook
                            AppTab.CREATE -> Icons.Outlined.AddCircle
                            AppTab.PLANNER -> Icons.Outlined.CalendarMonth
                            AppTab.PROFILE -> Icons.Outlined.Person
                            AppTab.SUBJECTS -> Icons.Outlined.FolderFolder
AppTab.SUBJECTS -> {
    MySubjectsSection(
        subjects = subjects,
        notebooks = notebooks,
        onCreateSubject = { name, folder ->
            subjects.add(
                SubjectEntity(
                    id = "sub_${System.currentTimeMillis()}",
                    ownerUid = ownerUid,
                    name = name,
                    folderName = folder
                )
            )
            statusMsg = "Subject added: $name"
        },
        onRenameSubject = { target, newName ->
            val idx = subjects.indexOfFirst { it.id == target.id }
            if (idx >= 0) {
                subjects[idx] = target.copy(name = newName, updatedAt = System.currentTimeMillis())
                statusMsg = "Subject renamed"
            }
        },
        onDeleteSubject = { target ->
            subjects.removeAll { it.id == target.id }
            statusMsg = "Subject deleted"
        },
        onOpenNotebook = { nb ->
            selectedNotebook = nb
            editorTitle = nb.title
            editorSubject = nb.subject
            activeTab = AppTab.NOTES
        }
    )
}

                        }
                        NavigationBarItem(
                            selected = activeTab == tab,
                            onClick = {
                                if (tab == AppTab.CREATE) {
                                    selectedNotebook = null
                                    editorTitle = "নতুন ক্লাস নোট"
                                    editorBody = ""
                                    strokes.clear()
                                    activeTab = AppTab.NOTES
                                } else {
                                    activeTab = tab
                                }
                            },
                            icon = { Icon(icon, tab.label) },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                Text(
                    text = statusMsg,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )

                when (activeTab) {
                    AppTab.HOME -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item {
                                Card {
                                    Column(Modifier.padding(16.dp)) {
                                        Text("স্বাগতম, ClassMate!", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                        Text("মোট নোটবুক: ${notebooks.size} • Exam Countdown: $examDaysLeft দিন")
                                    }
                                }
                            }
                            items(notebooks, key = { it.id }) { nb ->
                                Card(
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        selectedNotebook = nb
                                        editorTitle = nb.title
                                        editorSubject = nb.subject
                                        activeTab = AppTab.NOTES
                                    }
                                ) {
                                    Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Column {
                                            Text(nb.title, fontWeight = FontWeight.SemiBold)
                                            Text(nb.subject, style = MaterialTheme.typography.bodySmall)
                                        }
                                        Text(nb.syncState.name, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }

                    AppTab.NOTES, AppTab.CREATE -> {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = editorTitle,
                                onValueChange = { editorTitle = it; saveCurrentNote() },
                                label = { Text("শিরোনাম") },
                                modifier = Modifier.weight(1f),
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = editorSubject,
                                onValueChange = { editorSubject = it },
                                label = { Text("বিষয়") },
                                modifier = Modifier.width(120.dp),
                                singleLine = true
                            )
                            textStyle = LocalTextStyle.current.copy(
    fontSize = formatState.fontSizeSp.sp,
    lineHeight = formatState.lineHeightSp.sp,
    fontFamily = if (formatState.useBengaliFont) FontFamily.SansSerif else FontFamily.Serif,
    textAlign = when (formatState.alignMode) {
        TextAlignMode.LEFT -> TextAlign.Start
        TextAlignMode.CENTER -> TextAlign.Center
        TextAlignMode.RIGHT -> TextAlign.End
        TextAlignMode.JUSTIFY -> TextAlign.Justify
    }
)
                            NotebookFormattingBar(
    state = formatState,
    canUndo = canUndo,
    canRedo = canRedo,
    onStateChange = { formatState = it },
    onUndo = {
        undoBuffer.undo()?.let { prev ->
            editorBody = prev
            canUndo = false
            canRedo = true
            saveCurrentNote()
        }
    },
    onRedo = {
        undoBuffer.redo()?.let { next ->
            editorBody = next
            canUndo = true
            canRedo = false
            saveCurrentNote()
        }
    },
    onInsertTable = {
        undoBuffer.push(editorBody)
        editorBody += NoteInsertTemplates.markdownTable(2, 2)
        canUndo = true
        saveCurrentNote()
    },
    onInsertEquation = {
        undoBuffer.push(editorBody)
        editorBody += NoteInsertTemplates.equationBlock()
        canUndo = true
        saveCurrentNote()
    },
    onInsertLink = {
        undoBuffer.push(editorBody)
        editorBody += NoteInsertTemplates.linkBlock("Reference", "https://example.com")
        canUndo = true
        saveCurrentNote()
    }
)
                        }

                        Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = !drawMode, onClick = { drawMode = false; eraserMode = false }, label = { Text("Text") })
                            FilterChip(selected = drawMode && !eraserMode, onClick = { drawMode = true; eraserMode = false }, label = { Text("Pen") })
                            FilterChip(selected = drawMode && eraserMode, onClick = { drawMode = true; eraserMode = true }, label = { Text("Eraser") })
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp)
                                .background(Color.White, MaterialTheme.shapes.medium)
                                .padding(14.dp)
                        ) {
                            if (watermarkEnabled && institutionName.isNotBlank()) {
                                Text(
                                    text = institutionName,
                                    modifier = Modifier.align(Alignment.Center).alpha(0.08f),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = Color.Black
                                )
                            }
                            OutlinedTextField(
                                value = editorBody,
                                onValueChange = { editorBody = it; saveCurrentNote() },
                                modifier = Modifier.fillMaxSize(),
                                placeholder = { Text("এখানে নোট লিখুন (বাংলা / English)...") },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Color.Transparent,
                                    unfocusedBorderColor = Color.Transparent
                                )
                            )
                            if (drawMode) {
                                Canvas(
                                    modifier = Modifier.fillMaxSize().pointerInput(eraserMode) {
                                        detectDragGestures(
                                            onDragStart = { currentStroke = listOf(it) },
                                            onDrag = { change, _ -> change.consume(); currentStroke = currentStroke + change.position },
                                            onDragEnd = {
                                                if (currentStroke.isNotEmpty()) {
                                                    strokes.add(
                                                        StrokePath(
                                                            points = currentStroke,
                                                            color = if (eraserMode) Color.White else Color(0xFF0F172A),
                                                            width = if (eraserMode) 28f else 5f,
                                                            eraser = eraserMode
                                                        )
                                                    )
                                                }
                                                currentStroke = emptyList()
                                            }
                                        )
                                    }
                                ) {
                                    (strokes + listOfNotNull(
                                        currentStroke.takeIf { it.isNotEmpty() }?.let {
                                            StrokePath(it, Color(0xFF0F172A), 5f, false)
                                        }
                                    )).forEach { s ->
                                        val path = Path().apply {
                                            moveTo(s.points.first().x, s.points.first().y)
                                            for (i in 1 until s.points.size) lineTo(s.points[i].x, s.points[i].y)
                                        }
                                        drawPath(
                                            path = path,
                                            color = s.color,
                                            style = Stroke(width = s.width, cap = StrokeCap.Round, join = StrokeJoin.Round),
                                            blendMode = if (s.eraser) BlendMode.Clear else BlendMode.SrcOver
                                        )
                                    }
                                }
                            }
                        }
                    }

                    AppTab.PLANNER -> {
                        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("$examName — $examDaysLeft দিন বাকি", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = newTodo, onValueChange = { newTodo = it }, modifier = Modifier.weight(1f), label = { Text("নতুন টাস্ক") })
                                Button(onClick = {
                                    if (newTodo.isNotBlank()) {
                                        todos.add(newTodo.trim())
                                        newTodo = ""
                                    }
                                }) { Text("Add") }
                            }
                            todos.forEach { item ->
                                Card(Modifier.fillMaxWidth()) { Text(item, Modifier.padding(12.dp)) }
                            }
                        }
                    }

                    AppTab.PROFILE -> {
                        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedTextField(
                                value = institutionName,
                                onValueChange = { institutionName = it },
                                label = { Text("Institution / Watermark Name") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Watermark on Page & PDF")
                                Switch(checked = watermarkEnabled, onCheckedChange = { watermarkEnabled = it })
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Dark Mode")
                                Switch(checked = darkMode, onCheckedChange = { darkMode = it })
                            }
                            Button(onClick = { isLocked = true }) { Text("Lock App (Biometric / PIN)") }
                        }
                    }
                }
            }
        }
    }
}
