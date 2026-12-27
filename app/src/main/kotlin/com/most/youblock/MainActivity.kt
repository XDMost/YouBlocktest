package com.most.youblock

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.most.youblock.common.R
import com.most.youblock.export.ApkExporter
import com.most.youblock.export.ProjectArchiveManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    // Меняется при каждом возвращении в приложение, чтобы перечитать файлы
    // после того, как пользователь выдал доступ в системных настройках
    private var resumeTick by mutableIntStateOf(0)
    private var startupInitDone = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LanguageManager.load(this, AppSettings.getLanguage(this))

        if (savedInstanceState == null &&
            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R &&
            !ProjectManager.hasStorageAccess()
        ) {
            try {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                )
            } catch (_: Exception) {
                // На части эмуляторов/прошивок системный экран недоступен — не блокируем запуск
            }
        }

        setContent {
            val context = LocalContext.current
            val scope = rememberCoroutineScope()

            var projects by remember { mutableStateOf<List<ProjectData>>(emptyList()) }
            var isLoading by remember { mutableStateOf(true) }

            var currentProject by rememberSaveable(stateSaver = ProjectDataSaver) { mutableStateOf<ProjectData?>(null) }
            var currentScene by rememberSaveable(stateSaver = SceneDataSaver) { mutableStateOf<SceneData?>(null) }

            var scenes by remember { mutableStateOf<List<SceneData>>(emptyList()) }
            var isLoadingScenes by remember { mutableStateOf(false) }

            var currentScreen by rememberSaveable { mutableStateOf("main") }
            var showNewProjectDialog by remember { mutableStateOf(false) }
            var showNewSceneDialog by remember { mutableStateOf(false) }

            var projectToRename by remember { mutableStateOf<ProjectData?>(null) }
            var projectToDelete by remember { mutableStateOf<ProjectData?>(null) }
            var projectToEdit by remember { mutableStateOf<ProjectData?>(null) }
            var sceneToRename by remember { mutableStateOf<SceneData?>(null) }
            var sceneToDelete by remember { mutableStateOf<SceneData?>(null) }
            var sceneToEdit by remember { mutableStateOf<SceneData?>(null) }

            var pendingExportProject by remember { mutableStateOf<ProjectData?>(null) }
            var busyMessage by remember { mutableStateOf<String?>(null) }
            var errorDialogMessage by remember { mutableStateOf<Pair<String, String>?>(null) }
            var showPrivacyPolicy by remember { mutableStateOf(false) }
            var languageTick by remember { mutableIntStateOf(0) }

            fun reloadProjects() {
                scope.launch {
                    projects = withContext(Dispatchers.IO) { ProjectManager.loadProjects(context) }
                }
            }

            fun reloadScenes(projectId: String) {
                scope.launch {
                    scenes = withContext(Dispatchers.IO) { ProjectManager.loadScenes(context, projectId) }
                }
            }

            val exportYbLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/octet-stream")
            ) { uri ->
                val target = pendingExportProject
                pendingExportProject = null
                if (uri != null && target != null) {
                    scope.launch {
                        busyMessage = LanguageManager.get("exporting_yb")
                        val result = withContext(Dispatchers.IO) {
                            ProjectArchiveManager.exportYb(context, target, uri)
                        }
                        busyMessage = null
                        result.fold(
                            onSuccess = {
                                Toast.makeText(context, LanguageManager.get("export_yb_done"), Toast.LENGTH_SHORT).show()
                            },
                            onFailure = { e ->
                                errorDialogMessage = LanguageManager.get("export_error") to (e.message ?: LanguageManager.get("error_action"))
                            }
                        )
                    }
                }
            }

            val exportApkLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/vnd.android.package-archive")
            ) { uri ->
                val target = pendingExportProject
                pendingExportProject = null
                if (uri != null && target != null) {
                    scope.launch {
                        busyMessage = LanguageManager.get("exporting_apk")
                        val result = withContext(Dispatchers.IO) {
                            ApkExporter.exportApk(context, target, uri) { status ->
                                scope.launch(Dispatchers.Main) {
                                    if (busyMessage != null) busyMessage = status
                                }
                            }
                        }
                        busyMessage = null
                        result.fold(
                            onSuccess = { sizeBytes ->
                                val mb = String.format(java.util.Locale.US, "%.1f", sizeBytes / (1024.0 * 1024.0))
                                Toast.makeText(
                                    context,
                                    "${LanguageManager.get("export_apk_done")} ($mb МБ)",
                                    Toast.LENGTH_LONG
                                ).show()
                            },
                            onFailure = { e ->
                                errorDialogMessage = LanguageManager.get("export_error") to (e.message ?: LanguageManager.get("error_action"))
                            }
                        )
                    }
                }
            }

            val importYbLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    scope.launch {
                        busyMessage = LanguageManager.get("importing_project")
                        val result = withContext(Dispatchers.IO) {
                            ProjectArchiveManager.importYb(context, uri)
                        }
                        busyMessage = null
                        result.fold(
                            onSuccess = { imported ->
                                reloadProjects()
                                Toast.makeText(
                                    context,
                                    "${LanguageManager.get("import_done")}: ${imported.name}",
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            onFailure = { e ->
                                errorDialogMessage = LanguageManager.get("import_error") to (e.message ?: LanguageManager.get("invalid_yb_file"))
                            }
                        )
                    }
                }
            }

            // Перечитываем проекты при старте и возврате; тяжёлую миграцию и скрытие .nomedia делаем один раз
            LaunchedEffect(resumeTick) {
                try {
                    val loaded = withContext(Dispatchers.IO) {
                        if (!startupInitDone) {
                            startupInitDone = true
                            ProjectManager.hideFromGallery(context)
                            ProjectManager.migrateLegacy(context)
                        }
                        ProjectManager.loadProjects(context)
                    }
                    projects = loaded
                } catch (e: Exception) {
                    Toast.makeText(context, "Ошибка загрузки", Toast.LENGTH_SHORT).show()
                } finally {
                    isLoading = false
                }
            }

            LaunchedEffect(currentScreen, currentProject) {
                if (currentScreen == "scenes" && currentProject != null && scenes.isEmpty()) {
                    isLoadingScenes = true
                    scenes = withContext(Dispatchers.IO) {
                        ProjectManager.loadScenes(context, currentProject!!.id)
                    }
                    isLoadingScenes = false
                }
            }

            val openProject: (ProjectData) -> Unit = { project ->
                currentProject = project
                isLoadingScenes = true
                scope.launch {
                    scenes = withContext(Dispatchers.IO) {
                        ProjectManager.loadScenes(context, project.id)
                    }
                    isLoadingScenes = false
                }
                currentScreen = "scenes"
            }

            val onProjectAction: (ProjectData, ItemAction) -> Unit = { project, action ->
                when (action) {
                    ItemAction.COPY -> {
                        val newName = ProjectManager.copyName(project.name, LanguageManager.get("copy_suffix"))
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                ProjectManager.copyProject(context, project.id, newName)
                            }
                            if (ok) reloadProjects()
                            Toast.makeText(
                                context,
                                LanguageManager.get(if (ok) "item_copied" else "error_action"),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                    ItemAction.RENAME -> projectToRename = project
                    ItemAction.DELETE -> {
                        if (!AppSettings.isConfirmDeleteEnabled(context)) {
                            scope.launch {
                                val ok = withContext(Dispatchers.IO) {
                                    ProjectManager.deleteProject(context, project.id)
                                }
                                if (currentProject?.id == project.id) {
                                    currentProject = null
                                    scenes = emptyList()
                                    currentScreen = "projects"
                                }
                                reloadProjects()
                                Toast.makeText(
                                    context,
                                    LanguageManager.get(if (ok) "item_deleted" else "error_action"),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        } else {
                            projectToDelete = project
                        }
                    }
                    ItemAction.OPTIONS -> projectToEdit = project
                    ItemAction.TEXTURE, ItemAction.PICK_SPRITE, ItemAction.REMOVE_TEXTURE -> Unit
                }
            }

            val onSceneAction: (SceneData, ItemAction) -> Unit = { scene, action ->
                val project = currentProject
                if (project != null) {
                    when (action) {
                        ItemAction.COPY -> {
                            val newName = ProjectManager.copyName(scene.name, LanguageManager.get("copy_suffix"))
                            scope.launch {
                                val ok = withContext(Dispatchers.IO) {
                                    ProjectManager.copyScene(context, project.id, scene.id, newName)
                                }
                                if (ok) reloadScenes(project.id)
                                Toast.makeText(
                                    context,
                                    LanguageManager.get(if (ok) "item_copied" else "error_action"),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                        ItemAction.RENAME -> sceneToRename = scene
                        ItemAction.DELETE -> {
                            if (!AppSettings.isConfirmDeleteEnabled(context)) {
                                scope.launch {
                                    val ok = withContext(Dispatchers.IO) {
                                        ProjectManager.deleteScene(context, project.id, scene.id)
                                    }
                                    reloadScenes(project.id)
                                    Toast.makeText(
                                        context,
                                        LanguageManager.get(if (ok) "item_deleted" else "error_action"),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            } else {
                                sceneToDelete = scene
                            }
                        }
                        ItemAction.OPTIONS -> sceneToEdit = scene
                        ItemAction.TEXTURE, ItemAction.PICK_SPRITE, ItemAction.REMOVE_TEXTURE -> Unit
                    }
                }
            }

            key(languageTick) {
            when (currentScreen) {
                "main" -> {
                    MainMenu(
                        projects = projects,
                        isLoading = isLoading,
                        onOpenProjects = { currentScreen = "projects" },
                        onCreateNewProject = { showNewProjectDialog = true },
                        onOpenProject = openProject,
                        onOpenSettings = { currentScreen = "settings" },
                        onOpenPrivacyPolicy = { showPrivacyPolicy = true }
                    )
                }
                "settings" -> {
                    SettingsMenu(
                        onBack = { currentScreen = "main" },
                        onLanguageChanged = { lang ->
                            LanguageManager.load(context, lang)
                            languageTick++
                        }
                    )
                }
                "projects" -> {
                    ProjectsMenu(
                        projects = projects,
                        onBack = { currentScreen = "main" },
                        onCreateNewProject = { showNewProjectDialog = true },
                        onOpenProject = openProject,
                        onItemAction = onProjectAction,
                        onImportProject = { importYbLauncher.launch(arrayOf("*/*")) }
                    )
                }
                "scenes" -> {
                    SceneMenu(
                        projectName = currentProject?.name ?: "Project",
                        scenes = scenes,
                        isLoading = isLoadingScenes,
                        onBack = { currentScreen = "projects" },
                        onCreateNewScene = { showNewSceneDialog = true },
                        onOpenScene = { scene ->
                            currentScene = scene
                            currentScreen = "editor"
                        },
                        onSceneAction = onSceneAction
                    )
                }
                "editor" -> {
                    if (currentScene != null && currentProject != null) {
                        SceneEditor(
                            project = currentProject!!,
                            scene = currentScene!!,
                            onBack = { currentScreen = "scenes" },
                            onPlay = {
                                val dir = ProjectManager.getSceneDir(currentProject!!.id, currentScene!!.id)
                                startActivity(
                                    Intent(this@MainActivity, GameActivity::class.java)
                                        .putExtra(GameActivity.EXTRA_SCENE_DIR, dir?.absolutePath)
                                )
                            },
                            onOpenVisualEditor = {
                                val dir = ProjectManager.getSceneDir(currentProject!!.id, currentScene!!.id)
                                startActivity(
                                    Intent(this@MainActivity, GameActivity::class.java)
                                        .putExtra(GameActivity.EXTRA_SCENE_DIR, dir?.absolutePath)
                                        .putExtra(GameActivity.EXTRA_EDITOR_MODE, true)
                                )
                            }
                        )
                    }
                }
            }
            }

            // ---------- Настройки ----------

            projectToEdit?.let { target ->
                ProjectOptionsDialog(
                    isNameTaken = { n -> ProjectManager.isProjectNameTaken(n, target.id) },
                    project = target,
                    onDismiss = { projectToEdit = null },
                    onSave = { name, pocket, vertical, newIconUri, removeIcon ->
                        projectToEdit = null
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                val optsOk = ProjectManager.updateProjectOptions(context, target.id, name, pocket, vertical)
                                val iconOk = when {
                                    newIconUri != null -> ProjectManager.updateProjectIcon(context, target.id, newIconUri)
                                    removeIcon -> ProjectManager.removeProjectIcon(target.id)
                                    else -> true
                                }
                                optsOk && iconOk
                            }
                            if (currentProject?.id == target.id) {
                                val updatedIcon = when {
                                    removeIcon -> null
                                    newIconUri != null -> ProjectManager.getProjectDir(target.id)?.let { java.io.File(it, "icon.png").takeIf { f -> f.exists() }?.absolutePath }
                                    else -> currentProject?.iconUri
                                }
                                currentProject = currentProject?.copy(name = name, pocketName = pocket, isVertical = vertical, iconUri = updatedIcon)
                            }
                            reloadProjects()
                            Toast.makeText(
                                context,
                                LanguageManager.get(if (ok) "options_saved" else "error_action"),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    onExportYb = { name, pocket, vertical, newIconUri, removeIcon ->
                        projectToEdit = null
                        scope.launch {
                            val updated = withContext(Dispatchers.IO) {
                                if (!ProjectManager.isProjectNameTaken(name, target.id)) {
                                    ProjectManager.updateProjectOptions(context, target.id, name, pocket, vertical)
                                }
                                when {
                                    newIconUri != null -> ProjectManager.updateProjectIcon(context, target.id, newIconUri)
                                    removeIcon -> ProjectManager.removeProjectIcon(target.id)
                                }
                                val iconPath = ProjectManager.getProjectDir(target.id)
                                    ?.let { java.io.File(it, "icon.png").takeIf { f -> f.exists() }?.absolutePath }
                                target.copy(name = name, pocketName = pocket, isVertical = vertical, iconUri = iconPath)
                            }
                            if (currentProject?.id == target.id) {
                                currentProject = updated
                            }
                            pendingExportProject = updated
                            reloadProjects()
                            exportYbLauncher.launch(ProjectArchiveManager.suggestYbFileName(updated.name))
                        }
                    },
                    onExportApk = { name, pocket, vertical, newIconUri, removeIcon ->
                        projectToEdit = null
                        scope.launch {
                            val updated = withContext(Dispatchers.IO) {
                                ProjectManager.updateProjectOptions(context, target.id, name, pocket, vertical)
                                when {
                                    newIconUri != null -> ProjectManager.updateProjectIcon(context, target.id, newIconUri)
                                    removeIcon -> ProjectManager.removeProjectIcon(target.id)
                                }
                                val iconPath = ProjectManager.getProjectDir(target.id)
                                    ?.let { java.io.File(it, "icon.png").takeIf { f -> f.exists() }?.absolutePath }
                                target.copy(name = name, pocketName = pocket, isVertical = vertical, iconUri = iconPath)
                            }
                            if (currentProject?.id == target.id) {
                                currentProject = updated
                            }
                            pendingExportProject = updated
                            reloadProjects()
                            exportApkLauncher.launch(ApkExporter.suggestApkFileName(updated.name))
                        }
                    }
                )
            }

            sceneToEdit?.let { target ->
                SceneOptionsDialog(
                    isNameTaken = { n -> currentProject?.let { ProjectManager.isSceneNameTaken(it.id, n, target.id) } ?: false },
                    scene = target,
                    onDismiss = { sceneToEdit = null },
                    onSave = { name, note ->
                        sceneToEdit = null
                        val project = currentProject
                        if (project != null) {
                            scope.launch {
                                val ok = withContext(Dispatchers.IO) {
                                    ProjectManager.updateSceneOptions(context, project.id, target.id, name, note)
                                }
                                if (currentScene?.id == target.id) {
                                    currentScene = currentScene?.copy(name = name, note = note)
                                }
                                reloadScenes(project.id)
                                Toast.makeText(
                                    context,
                                    LanguageManager.get(if (ok) "options_saved" else "error_action"),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }
                )
            }

            // ---------- Переименование и удаление ----------

            projectToRename?.let { target ->
                RenameItemDialog(
                    isTaken = { n -> ProjectManager.isProjectNameTaken(n, target.id) },
                    currentName = target.name,
                    onDismiss = { projectToRename = null },
                    onConfirm = { input ->
                        val newName = input.trim()
                        projectToRename = null
                        if (newName.isNotEmpty() && newName != target.name) {
                            scope.launch {
                                val ok = withContext(Dispatchers.IO) {
                                    ProjectManager.renameProject(context, target.id, newName)
                                }
                                if (currentProject?.id == target.id) {
                                    currentProject = currentProject?.copy(name = newName)
                                }
                                reloadProjects()
                                Toast.makeText(
                                    context,
                                    LanguageManager.get(if (ok) "item_renamed" else "error_action"),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }
                )
            }

            projectToDelete?.let { target ->
                DeleteItemDialog(
                    name = target.name,
                    onDismiss = { projectToDelete = null },
                    onConfirm = {
                        projectToDelete = null
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                ProjectManager.deleteProject(context, target.id)
                            }
                            if (currentProject?.id == target.id) {
                                currentProject = null
                                scenes = emptyList()
                                currentScreen = "projects"
                            }
                            reloadProjects()
                            Toast.makeText(
                                context,
                                LanguageManager.get(if (ok) "item_deleted" else "error_action"),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                )
            }

            sceneToRename?.let { target ->
                RenameItemDialog(
                    isTaken = { n -> currentProject?.let { ProjectManager.isSceneNameTaken(it.id, n, target.id) } ?: false },
                    currentName = target.name,
                    onDismiss = { sceneToRename = null },
                    onConfirm = { input ->
                        val newName = input.trim()
                        sceneToRename = null
                        val project = currentProject
                        if (project != null && newName.isNotEmpty() && newName != target.name) {
                            scope.launch {
                                val ok = withContext(Dispatchers.IO) {
                                    ProjectManager.renameScene(context, project.id, target.id, newName)
                                }
                                if (currentScene?.id == target.id) {
                                    currentScene = currentScene?.copy(name = newName)
                                }
                                reloadScenes(project.id)
                                Toast.makeText(
                                    context,
                                    LanguageManager.get(if (ok) "item_renamed" else "error_action"),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }
                )
            }

            sceneToDelete?.let { target ->
                DeleteItemDialog(
                    name = target.name,
                    onDismiss = { sceneToDelete = null },
                    onConfirm = {
                        sceneToDelete = null
                        val project = currentProject
                        if (project != null) {
                            scope.launch {
                                val ok = withContext(Dispatchers.IO) {
                                    ProjectManager.deleteScene(context, project.id, target.id)
                                }
                                reloadScenes(project.id)
                                Toast.makeText(
                                    context,
                                    LanguageManager.get(if (ok) "item_deleted" else "error_action"),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }
                )
            }

            // ---------- Создание ----------

            if (showNewProjectDialog) {
                NewProjectDialog(
                    isNameTaken = { n -> ProjectManager.isProjectNameTaken(n) },
                    autofillEnabled = AppSettings.isAutofillEnabled(context),
                    onDismiss = { showNewProjectDialog = false },
                    onCreate = { newProject, imageUri ->
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                val saved = ProjectManager.saveProject(context, newProject, imageUri)
                                if (saved) projects = ProjectManager.loadProjects(context)
                                saved
                            }
                            if (ok) showNewProjectDialog = false
                            Toast.makeText(
                                context,
                                if (ok) "'${newProject.name}' created!" else LanguageManager.get("error_action"),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                )
            }

            if (showNewSceneDialog) {
                val baseSceneName = if (AppSettings.getLanguage(context) == AppSettings.LANG_EN) "Scene" else "Сцена"
                val suggestedSceneName = remember(scenes, baseSceneName) {
                    var n = scenes.size + 1
                    while (currentProject?.let { ProjectManager.isSceneNameTaken(it.id, "$baseSceneName $n") } == true) {
                        n++
                    }
                    "$baseSceneName $n"
                }
                NewSceneDialog(
                    isNameTaken = { n -> currentProject?.let { ProjectManager.isSceneNameTaken(it.id, n) } ?: false },
                    autofillEnabled = AppSettings.isAutofillEnabled(context),
                    suggestedName = suggestedSceneName,
                    onDismiss = { showNewSceneDialog = false },
                    onCreate = { newScene, imageUri, mode ->
                        val project = currentProject
                        if (project != null) {
                            scope.launch {
                                val ok = withContext(Dispatchers.IO) {
                                    val saved = ProjectManager.saveScene(context, project.id, newScene, imageUri)
                                    if (saved && mode == "3d") ProjectManager.setSceneMode(project.id, newScene.id, mode)
                                    if (saved) scenes = ProjectManager.loadScenes(context, project.id)
                                    saved
                                }
                                if (ok) showNewSceneDialog = false
                                Toast.makeText(
                                    context,
                                    if (ok) "'${newScene.name}' created!" else LanguageManager.get("error_action"),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        } else {
                            showNewSceneDialog = false
                        }
                    }
                )
            }

            // ---------- Прогресс и ошибки экспорта/импорта ----------

            busyMessage?.let { msg ->
                val textPrimary = Color(0xFFE4E6DE)
                val cardBg = Color(0xFF383838)
                val buttonFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))
                AlertDialog(
                    onDismissRequest = {},
                    containerColor = cardBg,
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                color = textPrimary,
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.width(16.dp))
                            Text(msg, color = textPrimary, fontSize = 15.sp, fontFamily = buttonFont)
                        }
                    },
                    confirmButton = {}
                )
            }

            errorDialogMessage?.let { (title, message) ->
                val textPrimary = Color(0xFFE4E6DE)
                val textSecondary = Color(0xFF8E928D)
                val cardBg = Color(0xFF383838)
                val titleFont = FontFamily(Font(R.font.russo_one, FontWeight.Normal))
                val buttonFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))
                AlertDialog(
                    onDismissRequest = { errorDialogMessage = null },
                    containerColor = cardBg,
                    title = { Text(title, color = textPrimary, fontFamily = titleFont) },
                    text = { Text(message, color = textSecondary, fontSize = 14.sp, fontFamily = buttonFont) },
                    confirmButton = {
                        TextButton(onClick = { errorDialogMessage = null }) {
                            Text(LanguageManager.get("close"), color = textPrimary, fontFamily = buttonFont)
                        }
                    }
                )
            }
            if (showPrivacyPolicy) {
                PrivacyPolicyDialog(onDismiss = { showPrivacyPolicy = false })
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumeTick++
    }
}

val ProjectDataSaver = androidx.compose.runtime.saveable.Saver<ProjectData?, Any>(
    save = { data ->
        if (data == null) null
        else listOf(data.id, data.name, data.pocketName, data.isVertical, data.iconUri ?: "", data.createdAt, data.updatedAt)
    },
    restore = { saved ->
        @Suppress("UNCHECKED_CAST")
        val list = saved as List<Any>
        val createdAt = list[5] as Long
        ProjectData(
            id = list[0] as String,
            name = list[1] as String,
            pocketName = list[2] as String,
            isVertical = list[3] as Boolean,
            iconUri = (list[4] as String).ifBlank { null },
            createdAt = createdAt,
            updatedAt = (list.getOrNull(6) as? Long) ?: createdAt
        )
    }
)

val SceneDataSaver = androidx.compose.runtime.saveable.Saver<SceneData?, Any>(
    save = { data ->
        if (data == null) null
        else listOf(data.id, data.name, data.note, data.iconUri ?: "", data.createdAt)
    },
    restore = { saved ->
        @Suppress("UNCHECKED_CAST")
        val list = saved as List<Any>
        SceneData(
            id = list[0] as String,
            name = list[1] as String,
            note = list[2] as String,
            iconUri = (list[3] as String).ifBlank { null },
            createdAt = list[4] as Long
        )
    }
)