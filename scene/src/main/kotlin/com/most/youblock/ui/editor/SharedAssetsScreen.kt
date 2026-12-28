package com.most.youblock

import android.content.res.Configuration
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.most.youblock.common.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Кнопка «Папка», полностью нарисованная через Compose Canvas,
 * открывающая общую папку ресурсов проекта (спрайты, звуки, шрифты, видео, 3D модели).
 */
@Composable
fun FolderCanvasButton(
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    testTag: String = "scene_folder_button",
    buttonSize: Dp = 72.dp
) {
    val cardBg = Color(0xFF383838)
    val borderColor = Color(0xFF4A4A4A)
    val iconColor = Color(0xFFE4E6DE)

    Box(
        modifier = modifier
            .size(buttonSize)
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .border(1.dp, borderColor, RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .semantics { this.contentDescription = contentDescription }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(buttonSize * 0.48f)) {
            val w = size.width
            val h = size.height
            val stroke = 2.4.dp.toPx()
            val corner = w * 0.12f

            val folderPath = Path().apply {
                moveTo(w * 0.08f, h * 0.28f + corner * 0.6f)
                quadraticTo(w * 0.08f, h * 0.18f, w * 0.18f, h * 0.18f)
                lineTo(w * 0.38f, h * 0.18f)
                lineTo(w * 0.48f, h * 0.31f)
                lineTo(w * 0.82f, h * 0.31f)
                quadraticTo(w * 0.92f, h * 0.31f, w * 0.92f, h * 0.41f)
                lineTo(w * 0.92f, h * 0.74f)
                quadraticTo(w * 0.92f, h * 0.84f, w * 0.82f, h * 0.84f)
                lineTo(w * 0.18f, h * 0.84f)
                quadraticTo(w * 0.08f, h * 0.84f, w * 0.08f, h * 0.74f)
                close()
            }

            // Лёгкая заливка внутри папки для объёма
            drawPath(
                path = folderPath,
                color = iconColor.copy(alpha = 0.12f)
            )
            drawPath(
                path = folderPath,
                color = iconColor,
                style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            // Внутренняя линия клапана папки
            drawLine(
                color = iconColor.copy(alpha = 0.72f),
                start = Offset(w * 0.10f, h * 0.44f),
                end = Offset(w * 0.90f, h * 0.44f),
                strokeWidth = stroke * 0.72f,
                cap = StrokeCap.Round
            )
            // Небольшой декоративный бейдж-индикатор в правом нижнем углу (общая папка)
            drawRoundRect(
                color = cardBg,
                topLeft = Offset(w * 0.54f, h * 0.55f),
                size = Size(w * 0.28f, h * 0.16f),
                cornerRadius = CornerRadius(h * 0.05f, h * 0.05f)
            )
            drawRoundRect(
                color = iconColor.copy(alpha = 0.55f),
                topLeft = Offset(w * 0.54f, h * 0.55f),
                size = Size(w * 0.28f, h * 0.16f),
                cornerRadius = CornerRadius(h * 0.05f, h * 0.05f),
                style = Stroke(width = stroke * 0.45f)
            )
        }
    }
}

/**
 * Сегментированный переключатель между вкладками «Объекты» и «Скрипты».
 */
@Composable
fun ObjectsScriptsToggle(
    activeTab: String,
    objectsLabel: String,
    scriptsLabel: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val trackBg = Color(0xFF232323)
    val borderColor = Color(0xFF4A4A4A)
    val activeBg = Color(0xFFE4E6DE)
    val activeText = Color(0xFF2C2C2C)
    val inactiveText = Color(0xFF8E928D)
    val buttonFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(trackBg)
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        listOf(
            "objects" to objectsLabel,
            "scripts" to scriptsLabel
        ).forEach { (key, label) ->
            val selected = activeTab == key
            val bg by animateColorAsState(
                targetValue = if (selected) activeBg else Color.Transparent,
                animationSpec = tween(durationMillis = 160),
                label = "toggle_bg_$key"
            )
            val fg by animateColorAsState(
                targetValue = if (selected) activeText else inactiveText,
                animationSpec = tween(durationMillis = 160),
                label = "toggle_fg_$key"
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(bg)
                    .clickable { onSelect(key) }
                    .testTag("scene_toggle_$key"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    color = fg,
                    fontSize = 15.sp,
                    fontFamily = buttonFont,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
            }
        }
    }
}

/**
 * Экран общей папки проекта: спрайты, звуки, шрифты, видео и 3D модели.
 * Новые ресурсы сохраняются в <projectDir>/assets/<type>/ и доступны из любой сцены проекта;
 * старые ресурсы, лежащие в конкретной сцене, также подгружаются для обратной совместимости.
 */
@Composable
fun SharedAssetsScreen(
    projectDir: File?,
    sceneDir: File?,
    initialTab: String = "sprites",
    onBack: () -> Unit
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

    val writeRoot = projectDir ?: sceneDir

    var activeTab by remember(initialTab) {
        mutableStateOf(
            if (initialTab in setOf("sprites", "sounds", "fonts", "video", "models")) initialTab else "sprites"
        )
    }
    var refreshTick by remember { mutableIntStateOf(0) }
    var assets by remember { mutableStateOf<List<SceneAsset>>(emptyList()) }
    var pendingFile by remember { mutableStateOf<Uri?>(null) }
    var pendingModels by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var assetToRename by remember { mutableStateOf<SceneAsset?>(null) }
    var assetToDelete by remember { mutableStateOf<SceneAsset?>(null) }
    var fontToPreview by remember { mutableStateOf<SceneAsset?>(null) }
    var mediaToPreview by remember { mutableStateOf<SceneAsset?>(null) }
    var textureTarget by remember { mutableStateOf<SceneAsset?>(null) }
    var textureFromSprite by remember { mutableStateOf(false) }
    var replaceTarget by remember { mutableStateOf<SceneAsset?>(null) }

    val assetType = when (activeTab) {
        "sprites" -> SceneAssetManager.TYPE_SPRITES
        "sounds" -> SceneAssetManager.TYPE_SOUNDS
        "fonts" -> SceneAssetManager.TYPE_FONTS
        "video" -> SceneAssetManager.TYPE_VIDEO
        "models" -> SceneAssetManager.TYPE_MODELS
        else -> SceneAssetManager.TYPE_SPRITES
    }

    BackHandler { onBack() }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) pendingFile = uri
    }
    val pickFont = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) pendingFile = uri
    }
    val pickSound = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) pendingFile = uri
    }
    val pickVideo = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) pendingFile = uri
    }
    val pickModel = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) pendingModels = uris
    }
    val pickTexture = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val target = textureTarget
        textureTarget = null
        val owner = target?.let { SceneAssetManager.findSharedOwnerDir(projectDir, sceneDir, assetType, it.id) }
        if (uri != null && target != null && owner != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    SceneAssetManager.setTextureFileFor(context, owner, assetType, target.id, uri)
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
    val pickReplace = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        val target = replaceTarget
        replaceTarget = null
        val owner = target?.let { SceneAssetManager.findSharedOwnerDir(projectDir, sceneDir, SceneAssetManager.TYPE_MODELS, it.id) }
        if (uris.isNotEmpty() && target != null && owner != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    SceneAssetManager.replaceModelFiles(context, owner, target.id, uris)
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

    LaunchedEffect(activeTab, refreshTick, projectDir, sceneDir) {
        assets = withContext(Dispatchers.IO) {
            SceneAssetManager.loadShared(projectDir, sceneDir, assetType)
        }
    }

    val tabs = listOf(
        "sprites" to LanguageManager.get("tab_sprites"),
        "sounds" to LanguageManager.get("tab_sounds"),
        "fonts" to LanguageManager.get("tab_fonts"),
        "video" to LanguageManager.get("tab_video"),
        "models" to LanguageManager.get("tab_models")
    )

    val onPlus: () -> Unit = {
        when (assetType) {
            SceneAssetManager.TYPE_FONTS -> pickFont.launch("*/*")
            SceneAssetManager.TYPE_SOUNDS -> pickSound.launch("audio/*")
            SceneAssetManager.TYPE_VIDEO -> pickVideo.launch("video/*")
            SceneAssetManager.TYPE_MODELS -> pickModel.launch("*/*")
            else -> pickImage.launch("image/*")
        }
    }

    val textureActionFor: (SceneAsset) -> ItemAction = { a ->
        val owner = SceneAssetManager.findSharedOwnerDir(projectDir, sceneDir, assetType, a.id)
        if (owner != null && SceneAssetManager.hasTexture(owner, assetType, a.id)) {
            ItemAction.REMOVE_TEXTURE
        } else {
            ItemAction.TEXTURE
        }
    }

    val modelUsagesFor: (SceneAsset) -> List<String> = { a ->
        val owner = SceneAssetManager.findSharedOwnerDir(projectDir, sceneDir, SceneAssetManager.TYPE_MODELS, a.id)
        when {
            owner == null -> emptyList()
            projectDir != null && owner == projectDir -> SceneAssetManager.objectsUsingModelInProject(projectDir, a.id)
            else -> SceneAssetManager.objectsUsingModel(owner, a.id)
        }
    }

    val onAssetAction: (SceneAsset, ItemAction) -> Unit = { asset, action ->
        val owner = SceneAssetManager.findSharedOwnerDir(projectDir, sceneDir, assetType, asset.id)
        if (owner != null) {
            when (action) {
                ItemAction.COPY -> {
                    val newName = ProjectManager.copyName(asset.name, LanguageManager.get("copy_suffix"))
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) {
                            SceneAssetManager.copy(owner, assetType, asset.id, newName)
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
                    val usedBy = if (assetType == SceneAssetManager.TYPE_MODELS) modelUsagesFor(asset) else emptyList()
                    if (!AppSettings.isConfirmDeleteEnabled(context) && usedBy.isEmpty()) {
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                SceneAssetManager.deleteShared(projectDir, sceneDir, assetType, asset.id)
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
                ItemAction.PICK_SPRITE -> Unit
                ItemAction.REMOVE_TEXTURE -> {
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) {
                            SceneAssetManager.removeTexture(owner, assetType, asset.id)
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
        }
    }

    // ---------- Диалоги ----------

    pendingFile?.let { uri ->
        val root = writeRoot
        NameInputDialog(
            isTaken = { n -> root != null && SceneAssetManager.isNameTaken(root, assetType, n) },
            title = LanguageManager.get(
                when (assetType) {
                    SceneAssetManager.TYPE_SPRITES -> "new_sprite_title"
                    SceneAssetManager.TYPE_FONTS -> "new_font_title"
                    SceneAssetManager.TYPE_SOUNDS -> "new_sound_title"
                    SceneAssetManager.TYPE_VIDEO -> "new_video_title"
                    else -> "new_model_title"
                }
            ),
            initialName = "",
            onDismiss = { pendingFile = null },
            onConfirm = { name ->
                pendingFile = null
                if (root != null) {
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) {
                            SceneAssetManager.add(context, root, assetType, name, uri)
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

    if (pendingModels.isNotEmpty()) {
        val uris = pendingModels
        val root = writeRoot
        NameInputDialog(
            title = LanguageManager.get("new_model_title"),
            initialName = "",
            isTaken = { n -> root != null && SceneAssetManager.isNameTaken(root, SceneAssetManager.TYPE_MODELS, n) },
            onDismiss = { pendingModels = emptyList() },
            onConfirm = { name ->
                pendingModels = emptyList()
                if (root != null) {
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) {
                            SceneAssetManager.addModel(context, root, name, uris, SceneAssetManager.TYPE_MODELS) != null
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
        val owner = SceneAssetManager.findSharedOwnerDir(projectDir, sceneDir, assetType, target.id)
        NameInputDialog(
            isTaken = { n -> owner != null && SceneAssetManager.isNameTaken(owner, assetType, n, target.id) },
            title = LanguageManager.get("rename_title"),
            initialName = target.name,
            onDismiss = { assetToRename = null },
            onConfirm = { newName ->
                assetToRename = null
                if (owner != null && newName != target.name) {
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) {
                            SceneAssetManager.rename(owner, assetType, target.id, newName)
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
        val usedBy = if (assetType == SceneAssetManager.TYPE_MODELS) modelUsagesFor(target) else emptyList()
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
                scope.launch {
                    val ok = withContext(Dispatchers.IO) {
                        SceneAssetManager.deleteShared(projectDir, sceneDir, assetType, target.id)
                    }
                    if (ok) refreshTick++
                    Toast.makeText(
                        context,
                        LanguageManager.get(if (ok) "item_deleted" else "error_action"),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        )
    }

    fontToPreview?.let { f ->
        FontPreviewDialog(name = f.name, fontPath = f.imagePath, onDismiss = { fontToPreview = null })
    }

    mediaToPreview?.let { m ->
        if (assetType == SceneAssetManager.TYPE_VIDEO) {
            VideoPreviewDialog(name = m.name, path = m.imagePath, onDismiss = { mediaToPreview = null })
        } else {
            SoundPreviewDialog(name = m.name, path = m.imagePath, onDismiss = { mediaToPreview = null })
        }
    }

    textureTarget?.let { target ->
        if (!textureFromSprite) {
            TextureChoiceDialog(
                modelName = target.name,
                onFile = { pickTexture.launch("image/*") },
                onSprite = { textureFromSprite = true },
                onDismiss = { textureTarget = null }
            )
        } else {
            val spriteItems = remember(target.id, refreshTick) {
                SceneAssetManager.loadShared(projectDir, sceneDir, SceneAssetManager.TYPE_SPRITES)
            }
            AssetPickerDialog(
                title = LanguageManager.get("pick_sprite_title"),
                items = spriteItems,
                emptyText = LanguageManager.get("no_sprites"),
                onPick = { sprite ->
                    textureTarget = null
                    textureFromSprite = false
                    val owner = SceneAssetManager.findSharedOwnerDir(projectDir, sceneDir, assetType, target.id)
                    if (owner != null) {
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                SceneAssetManager.setTextureSpriteFor(owner, assetType, target.id, sprite.id)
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
                .size(48.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onBack() }
                .semantics { contentDescription = LanguageManager.get("back") }
                .testTag("shared_folder_back_button"),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(cardBg)
                    .border(1.dp, borderColor, CircleShape),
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
    }

    val header: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(top = 12.dp, start = 12.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            backButton()
            Column(modifier = Modifier.padding(start = 12.dp).weight(1f)) {
                Text(
                    text = LanguageManager.get("shared_folder_title"),
                    color = textPrimary,
                    fontSize = 22.sp,
                    fontFamily = titleFont,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = LanguageManager.get("shared_folder_subtitle"),
                    color = textSecondary,
                    fontSize = 12.sp,
                    fontFamily = buttonFont,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    val tabChip: @Composable (key: String, title: String, modifier: Modifier) -> Unit = { key, title, modifier ->
        val isSelected = activeTab == key
        Box(
            modifier = modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (isSelected) textPrimary else cardBg)
                .border(1.dp, if (isSelected) textPrimary else borderColor, RoundedCornerShape(12.dp))
                .clickable { activeTab = key }
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .testTag("shared_tab_$key"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = title,
                color = if (isSelected) bgColor else textSecondary,
                fontSize = 14.sp,
                fontFamily = buttonFont,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    val plusButton: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(cardBg)
                .border(1.dp, borderColor, RoundedCornerShape(16.dp))
                .clickable { onPlus() }
                .semantics { contentDescription = LanguageManager.get("shared_folder_title") }
                .testTag("shared_folder_plus_button"),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(32.dp)) {
                val stroke = 3.dp.toPx()
                val cap = StrokeCap.Round
                drawLine(textPrimary, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), stroke, cap)
                drawLine(textPrimary, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), stroke, cap)
            }
        }
    }

    val contentArea: @Composable (Modifier) -> Unit = { modifier ->
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            when {
                assets.isEmpty() -> {
                    Text(
                        text = LanguageManager.get(
                            when (assetType) {
                                SceneAssetManager.TYPE_SPRITES -> "no_sprites"
                                SceneAssetManager.TYPE_FONTS -> "no_fonts"
                                SceneAssetManager.TYPE_SOUNDS -> "no_sounds"
                                SceneAssetManager.TYPE_VIDEO -> "no_video"
                                else -> "no_models"
                            }
                        ),
                        color = textSecondary,
                        fontSize = 16.sp,
                        fontFamily = buttonFont,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 32.dp)
                    )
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
                                            contentDescription = asset.name,
                                            modifier = Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(8.dp)),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        Image(
                                            painter = painterResource(id = R.drawable.defscene),
                                            contentDescription = asset.name,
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

    if (isLandscape) {
        Column(modifier = Modifier.fillMaxSize().background(bgColor)) {
            header()
            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                LazyColumn(
                    modifier = Modifier
                        .width(170.dp)
                        .fillMaxHeight()
                        .padding(bottom = 16.dp),
                    contentPadding = PaddingValues(start = 16.dp, end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
                ) {
                    items(tabs) { (key, title) ->
                        tabChip(key, title, Modifier.fillMaxWidth())
                    }
                }
                contentArea(Modifier.weight(1f).fillMaxHeight())
                Column(
                    modifier = Modifier.fillMaxHeight().navigationBarsPadding().padding(end = 24.dp, start = 12.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    plusButton()
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    } else {
        Column(modifier = Modifier.fillMaxSize().background(bgColor)) {
            header()
            Spacer(modifier = Modifier.height(14.dp))
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(tabs) { (key, title) ->
                    tabChip(key, title, Modifier)
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            contentArea(Modifier.weight(1f).fillMaxWidth())
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(top = 8.dp, bottom = 20.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                plusButton()
            }
        }
    }
}
