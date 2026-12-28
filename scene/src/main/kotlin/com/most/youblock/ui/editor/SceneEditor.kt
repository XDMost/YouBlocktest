package com.most.youblock

import com.most.youblock.common.R
import android.content.res.Configuration
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun SceneEditor(
    project: ProjectData,
    scene: SceneData,
    onBack: () -> Unit,
    onPlay: () -> Unit = {},
    onOpenVisualEditor: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    val titleFont = FontFamily(Font(R.font.russo_one, FontWeight.Normal))
    val buttonFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))

    val bgColor = Color(0xFF2C2C2C)
    val textPrimary = Color(0xFFE4E6DE)
    val textSecondary = Color(0xFF8E928D)
    val cardBg = Color(0xFF383838)
    val borderColor = Color(0xFF4A4A4A)

    var activeTab by remember { mutableStateOf("objects") }
    var refreshTick by remember { mutableIntStateOf(0) }
    var assets by remember { mutableStateOf<List<SceneAsset>>(emptyList()) }
    var pendingImage by remember { mutableStateOf<Uri?>(null) }
    var assetToRename by remember { mutableStateOf<SceneAsset?>(null) }
    var assetToDelete by remember { mutableStateOf<SceneAsset?>(null) }
    var fontToPreview by remember { mutableStateOf<SceneAsset?>(null) }
    var mediaToPreview by remember { mutableStateOf<SceneAsset?>(null) }
    var sceneMode by remember { mutableStateOf(ProjectManager.getSceneMode(project.id, scene.id)) }
    var modelPickerOpen by remember { mutableStateOf(false) }
    var spriteTarget by remember { mutableStateOf<SceneAsset?>(null) }
    var textureTarget by remember { mutableStateOf<SceneAsset?>(null) }
    var textureFromSprite by remember { mutableStateOf(false) }
    var pendingModels by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var modelChoiceOpen by remember { mutableStateOf(false) }
    var pendingModelObject by remember { mutableStateOf(false) }
    var pendingShape by remember { mutableStateOf<String?>(null) }
    var replaceTarget by remember { mutableStateOf<SceneAsset?>(null) }
    var editingObject by remember { mutableStateOf<SceneAsset?>(null) }
    var editingStandaloneScript by remember { mutableStateOf<SceneAsset?>(null) }
    var showVisualEditor by remember { mutableStateOf(false) }
    var showSharedFolder by remember { mutableStateOf(false) }
    var sharedFolderInitialTab by remember { mutableStateOf("sprites") }
    var showNewScriptDialog by remember { mutableStateOf(false) }
    var standaloneScripts by remember { mutableStateOf<List<ObjectScriptSummary>>(emptyList()) }

    val projectDir = remember(project.id) { ProjectManager.getProjectDir(project.id) }
    val sceneDir = remember(project.id, scene.id) { ProjectManager.getSceneDir(project.id, scene.id) }
    val assetType: String = if (activeTab == "scripts") {
        SceneAssetManager.TYPE_SCRIPTS
    } else {
        SceneAssetManager.TYPE_OBJECTS
    }

    BackHandler(enabled = editingObject == null && editingStandaloneScript == null && !showVisualEditor && !showSharedFolder) { onBack() }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) pendingImage = uri
    }
    val pickFont = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) pendingImage = uri
    }
    val pickSound = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) pendingImage = uri
    }
    val pickVideo = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) pendingImage = uri
    }
    val pickModel = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) pendingModels = uris
    }
    val pickTexture = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val target = textureTarget
        textureTarget = null
        val dir = sceneDir
        if (uri != null && target != null && dir != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) { SceneAssetManager.setTextureFileFor(context, dir, assetType ?: SceneAssetManager.TYPE_MODELS, target.id, uri) }
                if (ok) refreshTick++
                Toast.makeText(context, LanguageManager.get(if (ok) "options_saved" else "error_action"), Toast.LENGTH_SHORT).show()
            }
        }
    }
    // ---------- Замена файлов модели, которую нельзя удалить ----------
    val pickReplace = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        val t = replaceTarget
        replaceTarget = null
        val dir = sceneDir
        if (uris.isNotEmpty() && t != null && dir != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) { SceneAssetManager.replaceModelFiles(context, dir, t.id, uris) }
                if (ok) refreshTick++
                Toast.makeText(context, LanguageManager.get(if (ok) "options_saved" else "error_action"), Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(activeTab, refreshTick) {
        assets = emptyList()
        val dir = sceneDir
        val type = assetType
        if (dir != null && activeTab == "scripts") {
            val isEn = AppSettings.getLanguage(context) == AppSettings.LANG_EN
            standaloneScripts = withContext(Dispatchers.IO) {
                fun triggerLabel(def: BrickTypeDef, params: Map<String, String>): String = when (def.typeId) {
                    "when_started" -> if (isEn) "On start" else "Старт"
                    "when_tapped", "when_object_tapped" -> {
                        val t = params["target"]?.trim().orEmpty()
                        if (t.isNotEmpty()) {
                            if (isEn) "Tap: $t" else "Тап: $t"
                        } else {
                            if (isEn) "Tap object" else "Тап по объ."
                        }
                    }
                    "when_released", "when_object_released" -> {
                        val t = params["target"]?.trim().orEmpty()
                        if (t.isNotEmpty()) {
                            if (isEn) "Release: $t" else "Отп.: $t"
                        } else {
                            if (isEn) "Release object" else "Отп. от объ."
                        }
                    }
                    "when_screen_released" -> if (isEn) "Release screen" else "Отп. от экрана"
                    "when_broadcast" -> if (isEn) "Message" else "Сообщение"
                    "when_clone_started" -> {
                        val n = params["name"]?.trim().orEmpty()
                        if (n.isNotEmpty()) {
                            if (isEn) "Clone: $n" else "Клон: $n"
                        } else {
                            if (isEn) "Clone" else "Клон"
                        }
                    }
                    "when_condition" -> if (isEn) "Condition" else "Условие"
                    "when_collides" -> if (isEn) "Collision" else "Столкн."
                    else -> def.template(isEn)
                }

                val scriptFiles = SceneAssetManager.load(dir, SceneAssetManager.TYPE_SCRIPTS)
                scriptFiles.map { sf ->
                    val sfDir = SceneAssetManager.getAssetDir(dir, SceneAssetManager.TYPE_SCRIPTS, sf.id)
                    val blocks = if (sfDir != null) ScriptStorage.load(sfDir) else emptyList()
                    val triggers = blocks.mapNotNull { b ->
                        val def = b.def
                        if (def != null && def.shape == BrickShape.HAT) triggerLabel(def, b.params) else null
                    }.distinct()
                    ObjectScriptSummary(
                        asset = sf,
                        brickCount = blocks.size,
                        lookCount = 0,
                        triggers = triggers,
                        isStandalone = true
                    )
                }
            }
        } else {
            assets = if (dir != null && type != null) {
                withContext(Dispatchers.IO) { SceneAssetManager.load(dir, type) }
            } else {
                emptyList()
            }
        }
    }

    val onPlus: () -> Unit = {
        if (activeTab == "scripts") {
            showNewScriptDialog = true
        } else if (sceneDir != null) {
            if (sceneMode == "3d") modelChoiceOpen = true else pickImage.launch("image/*")
        } else {
            Toast.makeText(context, LanguageManager.get("soon"), Toast.LENGTH_SHORT).show()
        }
    }

    // Что показывать в меню объекта: «Текстура» или «Удалить текстуру», если текстура уже есть
    val textureActionFor: (SceneAsset) -> ItemAction = { a ->
        val d = sceneDir
        if (d != null && SceneAssetManager.hasTexture(d, assetType, a.id)) {
            ItemAction.REMOVE_TEXTURE
        } else {
            ItemAction.TEXTURE
        }
    }

    val onAssetAction: (SceneAsset, ItemAction) -> Unit = { asset, action ->
        val dir = sceneDir
        val type = assetType
        if (dir != null && type != null) {
            when (action) {
                ItemAction.COPY -> {
                    val newName = ProjectManager.copyName(asset.name, LanguageManager.get("copy_suffix"))
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) {
                            SceneAssetManager.copy(dir, type, asset.id, newName)
                        }
                        if (ok) refreshTick++
                        Toast.makeText(
                            context,
                            LanguageManager.get(if (ok) "item_copied" else "error_action"),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
                ItemAction.RENAME -> assetToRename = asset
                ItemAction.DELETE -> {
                    val usedBy = if (type == SceneAssetManager.TYPE_MODELS) {
                        SceneAssetManager.objectsUsingModel(dir, asset.id)
                    } else {
                        emptyList()
                    }
                    if (!AppSettings.isConfirmDeleteEnabled(context) && usedBy.isEmpty()) {
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                SceneAssetManager.delete(dir, type, asset.id)
                            }
                            if (ok) refreshTick++
                            Toast.makeText(
                                context,
                                LanguageManager.get(if (ok) "item_deleted" else "error_action"),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    } else {
                        assetToDelete = asset
                    }
                }
                ItemAction.OPTIONS -> Toast.makeText(context, LanguageManager.get("options_soon"), Toast.LENGTH_SHORT).show()
                ItemAction.TEXTURE -> textureTarget = asset
                ItemAction.PICK_SPRITE -> spriteTarget = asset
                ItemAction.REMOVE_TEXTURE -> {
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) { SceneAssetManager.removeTexture(dir, type, asset.id) }
                        if (ok) refreshTick++
                        Toast.makeText(context, LanguageManager.get(if (ok) "item_deleted" else "error_action"), Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    // ---------- Диалоги ----------

    if (showNewScriptDialog) {
        val dir = sceneDir
        val isEn = AppSettings.getLanguage(context) == AppSettings.LANG_EN
        val defaultName = if (isEn) "Script ${standaloneScripts.size + 1}" else "Скрипт ${standaloneScripts.size + 1}"
        NameInputDialog(
            title = LanguageManager.get("new_script_title"),
            initialName = defaultName,
            isTaken = { n -> dir != null && SceneAssetManager.isNameTaken(dir, SceneAssetManager.TYPE_SCRIPTS, n) },
            onDismiss = { showNewScriptDialog = false },
            onConfirm = { name ->
                showNewScriptDialog = false
                if (dir != null) {
                    scope.launch {
                        val created = withContext(Dispatchers.IO) {
                            SceneAssetManager.addScript(dir, name)
                        }
                        if (created != null) {
                            refreshTick++
                            editingStandaloneScript = created
                        } else {
                            Toast.makeText(context, LanguageManager.get("error_action"), Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        )
    }

    pendingImage?.let { uri ->
        val dir = sceneDir
        val type = assetType
        NameInputDialog(
            isTaken = { n -> dir != null && type != null && SceneAssetManager.isNameTaken(dir, type, n) },
            title = LanguageManager.get(
                when (type) {
                    SceneAssetManager.TYPE_SPRITES -> "new_sprite_title"
                    SceneAssetManager.TYPE_FONTS -> "new_font_title"
                    SceneAssetManager.TYPE_SOUNDS -> "new_sound_title"
                    SceneAssetManager.TYPE_VIDEO -> "new_video_title"
                    SceneAssetManager.TYPE_MODELS -> "new_model_title"
                    else -> "new_object_title"
                }
            ),
            initialName = "",
            onDismiss = { pendingImage = null },
            onConfirm = { name ->
                pendingImage = null
                if (dir != null && type != null) {
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) {
                            SceneAssetManager.add(context, dir, type, name, uri)
                        }
                        if (ok) refreshTick++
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

    assetToRename?.let { target ->
        val dir = sceneDir
        val type = assetType
        NameInputDialog(
            isTaken = { n -> dir != null && type != null && SceneAssetManager.isNameTaken(dir, type, n, target.id) },
            title = LanguageManager.get("rename_title"),
            initialName = target.name,
            onDismiss = { assetToRename = null },
            onConfirm = { newName ->
                assetToRename = null
                if (dir != null && type != null && newName != target.name) {
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) {
                            SceneAssetManager.rename(dir, type, target.id, newName)
                        }
                        if (ok) refreshTick++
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

    assetToDelete?.let { target ->
        val dir = sceneDir
        val type = assetType
        val usedBy = if (dir != null && type == SceneAssetManager.TYPE_MODELS) {
            SceneAssetManager.objectsUsingModel(dir, target.id)
        } else {
            emptyList()
        }
        DeleteItemDialog(
            name = target.name,
            warning = if (usedBy.isEmpty()) null else LanguageManager.get("model_in_use") + ": " + usedBy.joinToString(", "),
            confirmEnabled = usedBy.isEmpty(),
            extraText = if (usedBy.isEmpty()) null else LanguageManager.get("replace_model"),
            onExtra = if (usedBy.isEmpty()) null else {
                {
                    replaceTarget = target
                    assetToDelete = null
                    pickReplace.launch("*/*")
                }
            },
            onDismiss = { assetToDelete = null },
            onConfirm = {
                assetToDelete = null
                if (dir != null && type != null) {
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) {
                            SceneAssetManager.delete(dir, type, target.id)
                        }
                        if (ok) refreshTick++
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

    fontToPreview?.let { f ->
        FontPreviewDialog(
            name = f.name,
            fontPath = f.imagePath,
            onDismiss = { fontToPreview = null }
        )
    }

    mediaToPreview?.let { m ->
        if (assetType == SceneAssetManager.TYPE_VIDEO) {
            VideoPreviewDialog(name = m.name, path = m.imagePath, onDismiss = { mediaToPreview = null })
        } else {
            SoundPreviewDialog(name = m.name, path = m.imagePath, onDismiss = { mediaToPreview = null })
        }
    }

    // ---------- Добавление объекта: файлы / библиотека / галерея / фигуры ----------
    if (modelChoiceOpen) {
        AddObjectDialog(
            title = LanguageManager.get(if (sceneMode == "3d") "model_choice_title" else "new_object_title"),
            is3d = sceneMode == "3d",
            onFromFiles = {
                modelChoiceOpen = false
                pendingModelObject = true
                pickModel.launch("*/*")
            },
            onFromLibrary = {
                modelChoiceOpen = false
                val hasModels = sceneDir != null &&
                    SceneAssetManager.loadShared(projectDir, sceneDir, SceneAssetManager.TYPE_MODELS).isNotEmpty()
                if (!hasModels) {
                    sharedFolderInitialTab = "models"
                    showSharedFolder = true
                    Toast.makeText(context, LanguageManager.get("models_first"), Toast.LENGTH_LONG).show()
                } else {
                    modelPickerOpen = true
                }
            },
            onFromGallery = {
                modelChoiceOpen = false
                pickImage.launch("image/*")
            },
            onCreateShape = { shape ->
                modelChoiceOpen = false
                pendingShape = shape
            },
            onDismiss = { modelChoiceOpen = false }
        )
    }

    pendingShape?.let { shape ->
        val dir = sceneDir
        val baseLabel = LanguageManager.get(
            when (shape) {
                "circle" -> "shape_name_circle"
                "triangle" -> "shape_name_triangle"
                "cylinder" -> "shape_name_cylinder"
                else -> "shape_name_square"
            }
        )
        val defaultName = remember(shape, assets) {
            var n = 1
            while (assets.any { it.name.equals("$baseLabel $n", ignoreCase = true) }) n++
            "$baseLabel $n"
        }
        NameInputDialog(
            title = LanguageManager.get(
                when (shape) {
                    "circle" -> "shape_circle"
                    "triangle" -> "shape_triangle"
                    "cylinder" -> "shape_cylinder"
                    else -> "shape_square"
                }
            ),
            initialName = defaultName,
            isTaken = { n -> dir != null && SceneAssetManager.isNameTaken(dir, SceneAssetManager.TYPE_OBJECTS, n) },
            onDismiss = { pendingShape = null },
            onConfirm = { name ->
                pendingShape = null
                if (dir != null) {
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) {
                            SceneAssetManager.addPrimitive(dir, name, shape)
                        }
                        if (ok) refreshTick++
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

    // ---------- Импорт модели из выбранных файлов (obj, mtl, текстуры) ----------

    if (pendingModels.isNotEmpty()) {
        val uris = pendingModels
        val asObject = pendingModelObject
        NameInputDialog(
            title = LanguageManager.get("new_model_title"),
            initialName = "",
            isTaken = { n ->
                sceneDir != null && SceneAssetManager.isNameTaken(
                    sceneDir,
                    if (asObject) SceneAssetManager.TYPE_OBJECTS else SceneAssetManager.TYPE_MODELS,
                    n
                )
            },
            onDismiss = {
                pendingModels = emptyList()
                pendingModelObject = false
            },
            onConfirm = { name ->
                pendingModels = emptyList()
                pendingModelObject = false
                val dir = sceneDir
                if (dir != null) {
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) {
                            val type = if (asObject) SceneAssetManager.TYPE_OBJECTS else SceneAssetManager.TYPE_MODELS
                            SceneAssetManager.addModel(context, dir, name, uris, type) != null
                        }
                        if (ok) refreshTick++
                        Toast.makeText(context, LanguageManager.get(if (ok) "options_saved" else "error_action"), Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    // ---------- Выбор 3D модели для объекта (режим 3D) ----------
    if (modelPickerOpen) {
        val modelItems = remember(refreshTick, showSharedFolder) {
            SceneAssetManager.loadShared(projectDir, sceneDir, SceneAssetManager.TYPE_MODELS)
        }
        AssetPickerDialog(
            title = LanguageManager.get("pick_model_title"),
            items = modelItems,
            emptyText = LanguageManager.get("models_first"),
            onPick = { m ->
                modelPickerOpen = false
                val dir = sceneDir
                if (dir != null) {
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) {
                            SceneAssetManager.addRef(dir, SceneAssetManager.TYPE_OBJECTS, m.name, "modelId", m.id)
                        }
                        if (ok) refreshTick++
                        Toast.makeText(context, LanguageManager.get(if (ok) "options_saved" else "error_action"), Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onDismiss = { modelPickerOpen = false }
        )
    }

    // ---------- Выбор спрайта для 2D объекта ----------
    spriteTarget?.let { target ->
        val spriteItems = remember(target.id, refreshTick, showSharedFolder) {
            SceneAssetManager.loadShared(projectDir, sceneDir, SceneAssetManager.TYPE_SPRITES)
        }
        AssetPickerDialog(
            title = LanguageManager.get("pick_sprite_title"),
            items = spriteItems,
            emptyText = LanguageManager.get("no_sprites"),
            onPick = { sprite ->
                spriteTarget = null
                val dir = sceneDir
                if (dir != null) {
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) {
                            SceneAssetManager.setRef(dir, SceneAssetManager.TYPE_OBJECTS, target.id, "spriteId", sprite.id)
                        }
                        if (ok) refreshTick++
                    }
                }
            },
            onDismiss = { spriteTarget = null },
            clearText = LanguageManager.get("clear_ref"),
            onClear = {
                spriteTarget = null
                val dir = sceneDir
                if (dir != null) {
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) {
                            SceneAssetManager.setRef(dir, SceneAssetManager.TYPE_OBJECTS, target.id, "spriteId", null)
                        }
                        if (ok) refreshTick++
                    }
                }
            }
        )
    }

    // ---------- Текстура модели: файл или спрайт ----------
    textureTarget?.let { target ->
        if (!textureFromSprite) {
            TextureChoiceDialog(
                modelName = target.name,
                onFile = { pickTexture.launch("image/*") },
                onSprite = { textureFromSprite = true },
                onDismiss = { textureTarget = null }
            )
        } else {
            val spriteItems = remember(target.id, refreshTick, showSharedFolder) {
                SceneAssetManager.loadShared(projectDir, sceneDir, SceneAssetManager.TYPE_SPRITES)
            }
            AssetPickerDialog(
                title = LanguageManager.get("pick_sprite_title"),
                items = spriteItems,
                emptyText = LanguageManager.get("no_sprites"),
                onPick = { sprite ->
                    textureTarget = null
                    textureFromSprite = false
                    val dir = sceneDir
                    if (dir != null) {
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                SceneAssetManager.setTextureSpriteFor(dir, assetType ?: SceneAssetManager.TYPE_MODELS, target.id, sprite.id)
                            }
                            if (ok) refreshTick++
                        }
                    }
                },
                onDismiss = {
                    textureFromSprite = false
                    textureTarget = null
                }
            )
        }
    }

    // ---------- Общие элементы ----------

    val backButton: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(cardBg)
                .border(1.dp, borderColor, CircleShape)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onBack() },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(20.dp)) {
                val strokeWidth = 2.dp.toPx()
                val cap = StrokeCap.Round
                drawLine(textPrimary, Offset(size.width, size.height / 2), Offset(size.width * 0.1f, size.height / 2), strokeWidth, cap)
                drawLine(textPrimary, Offset(size.width * 0.1f, size.height / 2), Offset(size.width * 0.4f, size.height * 0.1f), strokeWidth, cap)
                drawLine(textPrimary, Offset(size.width * 0.1f, size.height / 2), Offset(size.width * 0.4f, size.height * 0.9f), strokeWidth, cap)
            }
        }
    }

    val header: @Composable () -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 36.dp, start = 16.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            backButton()
            Text(
                text = scene.name,
                color = textPrimary,
                fontSize = 24.sp,
                fontFamily = titleFont,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 16.dp).weight(1f)
            )
        }
    }

    val plusButton: @Composable (Dp, () -> Unit) -> Unit = { btnSize, onClick ->
        Box(
            modifier = Modifier
                .size(btnSize)
                .clip(RoundedCornerShape(16.dp))
                .background(cardBg)
                .border(1.dp, borderColor, RoundedCornerShape(16.dp))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClick() }
                .semantics { contentDescription = LanguageManager.get("new_object_title") }
                .testTag("scene_plus_button"),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(btnSize * 0.44f)) {
                val stroke = 3.dp.toPx()
                val cap = StrokeCap.Round
                drawLine(textPrimary, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), stroke, cap)
                drawLine(textPrimary, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), stroke, cap)
            }
        }
    }

    val playButton: @Composable (Dp) -> Unit = { btnSize ->
        Box(
            modifier = Modifier
                .size(btnSize)
                .clip(RoundedCornerShape(16.dp))
                .background(cardBg)
                .border(1.dp, borderColor, RoundedCornerShape(16.dp))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onPlay() }
                .semantics { contentDescription = LanguageManager.get("scripts_play") }
                .testTag("scene_play_button"),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(btnSize * 0.44f)) {
                val path = Path().apply {
                    moveTo(size.width * 0.2f, 0f)
                    lineTo(size.width * 0.2f, size.height)
                    lineTo(size.width, size.height / 2)
                    close()
                }
                drawPath(path = path, color = textPrimary)
            }
        }
    }

    val contentArea: @Composable (Modifier) -> Unit = { modifier ->
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            when {
                activeTab == "scripts" -> {
                    SceneScriptsTab(
                        standaloneScripts = standaloneScripts,
                        onSelectScriptFile = { sf -> editingStandaloneScript = sf },
                        onScriptFileAction = { sf, action -> onAssetAction(sf, action) },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                assets.isEmpty() -> {
                    Text(
                        text = LanguageManager.get("no_objects"),
                        color = textSecondary,
                        fontSize = 16.sp,
                        fontFamily = buttonFont,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 32.dp)
                    )
                }
                assetType == SceneAssetManager.TYPE_OBJECTS && sceneMode == "3d" -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(assets, key = { it.id }) { asset ->
                            ModelRow(
                                name = asset.name,
                                extra = textureActionFor(asset),
                                primitive = asset.primitive,
                                onAction = { action -> onAssetAction(asset, action) },
                                onClick = { editingObject = asset }
                            )
                        }
                    }
                }
                assetType == SceneAssetManager.TYPE_FONTS -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(assets, key = { it.id }) { asset ->
                            FontRow(
                                asset = asset,
                                onPreview = { fontToPreview = asset },
                                onAction = { action -> onAssetAction(asset, action) }
                            )
                        }
                    }
                }
                assetType == SceneAssetManager.TYPE_MODELS -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(assets, key = { it.id }) { asset ->
                            ModelRow(
                                name = asset.name,
                                extra = textureActionFor(asset),
                                onAction = { action -> onAssetAction(asset, action) }
                            )
                        }
                    }
                }
                assetType == SceneAssetManager.TYPE_SOUNDS || assetType == SceneAssetManager.TYPE_VIDEO -> {
                    val isVideo = assetType == SceneAssetManager.TYPE_VIDEO
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(assets, key = { it.id }) { asset ->
                            MediaRow(
                                isVideo = isVideo,
                                name = asset.name,
                                onPreview = { mediaToPreview = asset },
                                onAction = { action -> onAssetAction(asset, action) }
                            )
                        }
                    }
                }
                else -> {
                    LazyVerticalGrid(
                        columns = if (isLandscape) GridCells.Adaptive(minSize = 120.dp) else GridCells.Fixed(2),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(assets, key = { it.id }) { asset ->
                            val path = asset.imagePath
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(cardBg)
                                    .border(1.dp, borderColor, RoundedCornerShape(12.dp))
                                    .let { base ->
                                        if (assetType == SceneAssetManager.TYPE_OBJECTS) {
                                            base.clickable { editingObject = asset }
                                        } else {
                                            base
                                        }
                                    }
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize().padding(8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    if (path != null) {
                                        Image(
                                            painter = rememberAsyncImagePainter(
                                                model = ImageRequest.Builder(context)
                                                    .data(File(path))
                                                    .memoryCacheKey("$path|${File(path).lastModified()}|$refreshTick")
                                                    .crossfade(true)
                                                    .build()
                                            ),
                                            contentDescription = "Asset",
                                            modifier = Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(8.dp)),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else if (!asset.primitive.isNullOrBlank()) {
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(bgColor),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            PrimitiveShapeIcon(
                                                shape = asset.primitive,
                                                modifier = Modifier.size(64.dp)
                                            )
                                        }
                                    } else {
                                        Image(
                                            painter = painterResource(id = R.drawable.defscene),
                                            contentDescription = "Default Asset",
                                            modifier = Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(8.dp)),
                                            contentScale = ContentScale.Crop
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = asset.name,
                                        color = textPrimary,
                                        fontSize = 14.sp,
                                        fontFamily = titleFont,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                ItemActionsButton(
                                    showOptions = false,
                                    extraAction = if (assetType == SceneAssetManager.TYPE_OBJECTS) ItemAction.PICK_SPRITE else null,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xCC383838))
                                ) { action -> onAssetAction(asset, action) }
                            }
                        }
                    }
                }
            }
        }
    }

    // ---------- Разметка ----------

    val currentEditingObject = editingObject
    val currentStandaloneScript = editingStandaloneScript
    val openVisualEditor: () -> Unit = {
        val launcher = onOpenVisualEditor
        if (launcher != null) launcher() else showVisualEditor = true
    }

    if (showSharedFolder) {
        SharedAssetsScreen(
            projectDir = projectDir,
            sceneDir = sceneDir,
            initialTab = sharedFolderInitialTab,
            onBack = {
                showSharedFolder = false
                refreshTick++
            }
        )
    } else if (showVisualEditor) {
        VisualSceneEditor(
            sceneDir = sceneDir,
            sceneName = scene.name,
            is3d = sceneMode == "3d",
            isVertical = project.isVertical,
            onBack = {
                showVisualEditor = false
                refreshTick++
            }
        )
    } else if (currentStandaloneScript != null) {
        val projectScenes = remember(project.id) {
            ProjectManager.loadScenes(context, project.id).map { it.name }
        }
        ObjectScriptsEditor(
            sceneDir = sceneDir,
            asset = currentStandaloneScript,
            is3d = sceneMode == "3d",
            projectScenes = projectScenes,
            isStandaloneScript = true,
            onOpenSceneEditor = openVisualEditor,
            onBack = {
                editingStandaloneScript = null
                refreshTick++
            },
            onPlay = onPlay
        )
    } else if (currentEditingObject != null) {
        val projectScenes = remember(project.id) {
            ProjectManager.loadScenes(context, project.id).map { it.name }
        }
        ObjectScriptsEditor(
            sceneDir = sceneDir,
            asset = currentEditingObject,
            is3d = sceneMode == "3d",
            projectScenes = projectScenes,
            isStandaloneScript = false,
            onOpenSceneEditor = openVisualEditor,
            onBack = {
                editingObject = null
                refreshTick++
            },
            onPlay = onPlay
        )
    } else if (isLandscape) {
        val landscapeBtnSize = 64.dp
        Column(modifier = Modifier.fillMaxSize().background(bgColor)) {
            header()

            Spacer(modifier = Modifier.height(12.dp))

            ObjectsScriptsToggle(
                activeTab = activeTab,
                objectsLabel = LanguageManager.get("tab_objects"),
                scriptsLabel = LanguageManager.get("tab_scripts"),
                onSelect = { activeTab = it },
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .padding(horizontal = 16.dp)
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                contentArea(Modifier.weight(1f).fillMaxHeight().padding(start = 8.dp))

                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .navigationBarsPadding()
                        .padding(start = 12.dp, end = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    plusButton(landscapeBtnSize, onPlus)
                    FolderCanvasButton(
                        onClick = {
                            sharedFolderInitialTab = "sprites"
                            showSharedFolder = true
                        },
                        contentDescription = LanguageManager.get("shared_folder_title"),
                        buttonSize = landscapeBtnSize
                    )
                    EyeCanvasButton(
                        onClick = openVisualEditor,
                        contentDescription = LanguageManager.get("scene_editor_title"),
                        buttonSize = landscapeBtnSize
                    )
                    playButton(landscapeBtnSize)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    } else {
        val portraitBtnSize = 64.dp
        Column(modifier = Modifier.fillMaxSize().background(bgColor)) {
            header()

            Spacer(modifier = Modifier.height(16.dp))

            ObjectsScriptsToggle(
                activeTab = activeTab,
                objectsLabel = LanguageManager.get("tab_objects"),
                scriptsLabel = LanguageManager.get("tab_scripts"),
                onSelect = { activeTab = it },
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            Spacer(modifier = Modifier.height(14.dp))

            contentArea(Modifier.weight(1f).fillMaxWidth())

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(top = 8.dp, bottom = 20.dp, start = 12.dp, end = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                plusButton(portraitBtnSize, onPlus)
                FolderCanvasButton(
                    onClick = {
                        sharedFolderInitialTab = "sprites"
                        showSharedFolder = true
                    },
                    contentDescription = LanguageManager.get("shared_folder_title"),
                    buttonSize = portraitBtnSize
                )
                EyeCanvasButton(
                    onClick = openVisualEditor,
                    contentDescription = LanguageManager.get("scene_editor_title"),
                    buttonSize = portraitBtnSize
                )
                playButton(portraitBtnSize)
            }
        }
    }
}

@Composable
internal fun NameInputDialog(
    title: String,
    initialName: String,
    isTaken: (String) -> Boolean = { false },
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf(initialName) }
    val taken = text.trim().isNotEmpty() && isTaken(text.trim())

    val textPrimary = Color(0xFFE4E6DE)
    val textSecondary = Color(0xFF8E928D)
    val cardBg = Color(0xFF383838)
    val borderColor = Color(0xFF4A4A4A)
    val titleFont = FontFamily(Font(R.font.russo_one, FontWeight.Normal))
    val buttonFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = cardBg,
        title = { Text(title, color = textPrimary, fontFamily = titleFont) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                isError = taken,
                supportingText = {
                    if (taken) Text(LanguageManager.get("name_taken"), color = Color(0xFFE07A7A), fontFamily = buttonFont)
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = textPrimary,
                    unfocusedTextColor = textPrimary,
                    focusedBorderColor = textPrimary,
                    unfocusedBorderColor = borderColor,
                    cursorColor = textPrimary
                )
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(text.trim()) },
                enabled = text.isNotBlank() && !taken
            ) {
                Text(
                    LanguageManager.get("save"),
                    color = if (text.isNotBlank() && !taken) textPrimary else textSecondary,
                    fontFamily = buttonFont
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(LanguageManager.get("cancel"), color = textSecondary, fontFamily = buttonFont)
            }
        }
    )
}
