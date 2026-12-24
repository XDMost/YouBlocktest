package com.most.youblock

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    // Меняется при каждом возвращении в приложение, чтобы перечитать файлы
    // после того, как пользователь выдал доступ в системных настройках
    private var resumeTick by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LanguageManager.load(this, "ru")

        if (!ProjectManager.hasStorageAccess()) {
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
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

            // Перечитываем проекты при старте и при каждом возврате в приложение
            LaunchedEffect(resumeTick) {
                try {
                    projects = withContext(Dispatchers.IO) {
                        ProjectManager.hideFromGallery(context)
                        ProjectManager.migrateLegacy(context)
                        ProjectManager.loadProjects(context)
                    }
                } catch (e: Exception) {
                    Toast.makeText(context, "Error loading", Toast.LENGTH_SHORT).show()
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
                    ItemAction.DELETE -> projectToDelete = project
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
                        ItemAction.DELETE -> sceneToDelete = scene
                        ItemAction.OPTIONS -> sceneToEdit = scene
                        ItemAction.TEXTURE, ItemAction.PICK_SPRITE, ItemAction.REMOVE_TEXTURE -> Unit
                    }
                }
            }

            when (currentScreen) {
                "main" -> {
                    MainMenu(
                        projects = projects,
                        isLoading = isLoading,
                        onOpenProjects = { currentScreen = "projects" },
                        onCreateNewProject = { showNewProjectDialog = true },
                        onOpenProject = openProject
                    )
                }
                "projects" -> {
                    ProjectsMenu(
                        projects = projects,
                        onBack = { currentScreen = "main" },
                        onCreateNewProject = { showNewProjectDialog = true },
                        onOpenProject = openProject,
                        onItemAction = onProjectAction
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
                            }
                        )
                    }
                }
            }

            // ---------- Настройки ----------

            projectToEdit?.let { target ->
                ProjectOptionsDialog(
                    isNameTaken = { n -> ProjectManager.isProjectNameTaken(n, target.id) },
                    project = target,
                    onDismiss = { projectToEdit = null },
                    onSave = { name, pocket, vertical ->
                        projectToEdit = null
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                ProjectManager.updateProjectOptions(context, target.id, name, pocket, vertical)
                            }
                            if (currentProject?.id == target.id) {
                                currentProject = currentProject?.copy(name = name, pocketName = pocket, isVertical = vertical)
                            }
                            reloadProjects()
                            Toast.makeText(
                                context,
                                LanguageManager.get(if (ok) "options_saved" else "error_action"),
                                Toast.LENGTH_SHORT
                            ).show()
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
                NewSceneDialog(
                    isNameTaken = { n -> currentProject?.let { ProjectManager.isSceneNameTaken(it.id, n) } ?: false },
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
        else listOf(data.id, data.name, data.pocketName, data.isVertical, data.iconUri ?: "", data.createdAt)
    },
    restore = { saved ->
        @Suppress("UNCHECKED_CAST")
        val list = saved as List<Any>
        ProjectData(
            id = list[0] as String,
            name = list[1] as String,
            pocketName = list[2] as String,
            isVertical = list[3] as Boolean,
            iconUri = (list[4] as String).ifBlank { null },
            createdAt = list[5] as Long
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