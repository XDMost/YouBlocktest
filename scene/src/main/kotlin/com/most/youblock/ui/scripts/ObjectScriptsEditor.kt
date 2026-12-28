package com.most.youblock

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
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.most.youblock.common.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Экран визуальных скриптов объекта в стиле Pocket Code.
 * Блоки хранятся локально в файле assets/objects/<object>/scripts.json.
 */
@Composable
fun ObjectScriptsEditor(
    sceneDir: File?,
    asset: SceneAsset,
    is3d: Boolean,
    projectScenes: List<String> = emptyList(),
    isStandaloneScript: Boolean = false,
    onOpenSceneEditor: (() -> Unit)? = null,
    onBack: () -> Unit,
    onPlay: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val isEn = AppSettings.getLanguage(context) == AppSettings.LANG_EN

    val titleFont = FontFamily(Font(R.font.russo_one, FontWeight.Normal))
    val bodyFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))

    val bgColor = Color(0xFF2C2C2C)
    val dotColor = Color(0xFF3A3A3A)
    val cardBg = Color(0xFF383838)
    val borderColor = Color(0xFF4A4A4A)
    val textPrimary = Color(0xFFE4E6DE)
    val textSecondary = Color(0xFF8E928D)
    val dangerColor = Color(0xFFE07A7A)

    val objectDir = remember(sceneDir, asset.id, isStandaloneScript) {
        val dirType = if (isStandaloneScript) SceneAssetManager.TYPE_SCRIPTS else SceneAssetManager.TYPE_OBJECTS
        sceneDir?.let { SceneAssetManager.getAssetDir(it, dirType, asset.id) }
    }

    var activeTab by remember(asset.id) { mutableStateOf("scripts") }
    var blocks by remember(asset.id) { mutableStateOf<List<ScriptBlock>>(emptyList()) }
    var loaded by remember(asset.id) { mutableStateOf(false) }

    var looks by remember(asset.id) { mutableStateOf<List<ObjectLook>>(emptyList()) }
    var looksRefreshTick by remember { mutableIntStateOf(0) }
    var sceneSounds by remember(sceneDir) { mutableStateOf<List<String>>(emptyList()) }
    var sceneFonts by remember(sceneDir) { mutableStateOf<List<String>>(emptyList()) }
    var sceneSprites by remember(sceneDir) { mutableStateOf<List<SceneAsset>>(emptyList()) }
    var sceneModelAssets by remember(sceneDir) { mutableStateOf<List<SceneAsset>>(emptyList()) }
    var sceneModels by remember(sceneDir) { mutableStateOf<List<String>>(emptyList()) }
    var sceneVideos by remember(sceneDir) { mutableStateOf<List<String>>(emptyList()) }
    var sceneObjects by remember(sceneDir) { mutableStateOf<List<String>>(emptyList()) }
    var savedVariables by remember(sceneDir) { mutableStateOf<List<String>>(emptyList()) }

    var showCategories by remember { mutableStateOf(false) }
    var selectedCategory by remember { mutableStateOf<BrickCategory?>(null) }
    var menuBlock by remember { mutableStateOf<ScriptBlock?>(null) }
    var editingBlock by remember { mutableStateOf<ScriptBlock?>(null) }
    var formulaTarget by remember { mutableStateOf<Pair<ScriptBlock, BrickParamDef>?>(null) }
    var pickerTarget by remember { mutableStateOf<Pair<ScriptBlock, BrickParamDef>?>(null) }
    var varStyleTarget by remember { mutableStateOf<ScriptBlock?>(null) }
    var pendingDeleteId by remember { mutableStateOf<String?>(null) }

    var showAddLookChoice by remember { mutableStateOf(false) }
    var show3dLookAddChoice by remember { mutableStateOf(false) }
    var showSpriteLookPicker by remember { mutableStateOf(false) }
    var showModelLookPicker by remember { mutableStateOf(false) }
    var pendingLookModelUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var pendingLookShape by remember { mutableStateOf<String?>(null) }

    val pickLookModels = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) {
            pendingLookModelUris = uris
        }
    }

    val pickLookImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val dir = objectDir
        if (dir == null) {
            Toast.makeText(context, LanguageManager.get("looks_add_error"), Toast.LENGTH_SHORT).show()
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val defaultPrefix = if (isEn) "Look" else "Образ"
            val (updated, ok) = withContext(Dispatchers.IO) {
                val count = ObjectLookStorage.load(dir, "$defaultPrefix 1").size
                ObjectLookStorage.addFromUri(context, dir, "$defaultPrefix ${count + 1}", uri)
            }
            if (ok) {
                looks = updated
                looksRefreshTick++
                Toast.makeText(context, LanguageManager.get("looks_added"), Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, LanguageManager.get("looks_add_error"), Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Атомарное состояние drag-and-drop перетаскивания блоков (без мутации списка во время жеста)
    val listState = rememberLazyListState()
    var draggingBlockId by remember { mutableStateOf<String?>(null) }
    var dragOriginRange by remember { mutableStateOf<IntRange?>(null) }
    var dragPointerY by remember { mutableFloatStateOf(0f) }
    var dragGrabOffsetY by remember { mutableFloatStateOf(0f) }
    var dragAccumDeltaY by remember { mutableFloatStateOf(0f) }
    var draggingGroupIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var dropInsertIndex by remember { mutableIntStateOf(-1) }
    var autoScrollAmount by remember { mutableFloatStateOf(0f) }
    var scrollTick by remember { mutableIntStateOf(0) }
    var collapsedBlockIds by remember(objectDir) { mutableStateOf<Set<String>>(emptySet()) }

    val blocksRef by rememberUpdatedState(blocks)
    val layoutBlocks = remember(blocks, isStandaloneScript) {
        BrickCatalog.computeLayout(blocks, isGlobal = isStandaloneScript)
    }
    val visibleLayoutBlocks = remember(layoutBlocks, blocks, collapsedBlockIds) {
        if (collapsedBlockIds.isEmpty()) {
            layoutBlocks
        } else {
            val result = ArrayList<LayoutScriptBlock>(layoutBlocks.size)
            var skipUntil = -1
            for (item in layoutBlocks) {
                if (item.index <= skipUntil) continue
                val isCollapsedBranch = collapsedBlockIds.contains(item.block.id) &&
                    (item.def.shape == BrickShape.CAP_START || item.def.shape == BrickShape.HAT)
                if (isCollapsedBranch) {
                    if (item.def.shape == BrickShape.HAT) {
                        val endIdx = BrickCatalog.branchRange(blocks, item.index).last
                        if (endIdx > item.index) {
                            result.add(item.copy(isStackEnd = true))
                            skipUntil = endIdx
                            continue
                        }
                    } else {
                        val endIdx = BrickCatalog.findMatchingEndIndex(blocks, item.index)
                        if (endIdx != null && endIdx > item.index) {
                            val nextAfterEnd = layoutBlocks.firstOrNull { it.index == endIdx + 1 }
                            val endsStack = nextAfterEnd == null || nextAfterEnd.def.shape == BrickShape.HAT
                            result.add(item.copy(isStackEnd = endsStack))
                            skipUntil = endIdx
                            continue
                        }
                    }
                }
                result.add(item)
            }
            result
        }
    }
    val layoutRef by rememberUpdatedState(visibleLayoutBlocks)
    val varsFromBlocks = remember(blocks) {
        blocks.mapNotNull { b ->
            when (b.typeId) {
                "set_var", "change_var", "show_var", "hide_var",
                "set_var_pos", "set_var_size", "set_var_font", "set_var_color", "set_var_text" ->
                    b.valueOf("name").trim().takeIf { it.isNotEmpty() }
                "get_textfield_text", "bind_joystick_var" ->
                    b.valueOf("var").trim().takeIf { it.isNotEmpty() }
                else -> null
            }
        }.distinct()
    }
    val availableVariables = remember(savedVariables, varsFromBlocks) {
        (savedVariables + varsFromBlocks).distinct()
    }
    val pickerData = remember(
        sceneSounds, sceneFonts, looks, sceneSprites, sceneModels, sceneVideos, sceneObjects,
        projectScenes, availableVariables, sceneDir
    ) {
        ScriptPickerData(
            sounds = sceneSounds,
            fonts = sceneFonts,
            looks = if (is3d) {
                (looks.map { it.name } + sceneModels).distinct()
            } else {
                (looks.map { it.name } + sceneSprites.map { it.name }).distinct()
            },
            scenes = projectScenes,
            models = sceneModels,
            videos = sceneVideos,
            objects = (if (isStandaloneScript) emptyList() else listOf(if (isEn) "Self" else "Себя"))
                .plus(sceneObjects)
                .plus(sceneModels)
                .distinct(),
            variables = availableVariables,
            onCreateVariable = { varName ->
                val clean = varName.trim()
                if (clean.isNotEmpty()) {
                    savedVariables = (savedVariables + clean).distinct()
                    val sDir = sceneDir
                    if (sDir != null) {
                        scope.launch(Dispatchers.IO) {
                            ObjectLookStorage.saveSceneVariable(sDir, clean)
                        }
                    }
                }
            }
        )
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    var resumeTick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                resumeTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(objectDir, sceneDir, resumeTick) {
        val defaultLookName = if (isEn) "Look 1" else "Образ 1"
        val loadedBlocks = if (objectDir != null) {
            withContext(Dispatchers.IO) { ScriptStorage.load(objectDir) }
        } else {
            emptyList()
        }
        val loadedLooks = if (objectDir != null && !isStandaloneScript) {
            withContext(Dispatchers.IO) {
                if (is3d) ObjectLookStorage.loadFor3d(objectDir, sceneDir, defaultLookName)
                else ObjectLookStorage.load(objectDir, defaultLookName)
            }
        } else {
            emptyList()
        }
        val projectDir = sceneDir?.let { SceneAssetManager.projectDirForScene(it) }
        val loadedSounds = if (sceneDir != null) {
            withContext(Dispatchers.IO) { SceneAssetManager.loadShared(projectDir, sceneDir, SceneAssetManager.TYPE_SOUNDS).map { it.name } }
        } else emptyList()
        val loadedFonts = if (sceneDir != null) {
            withContext(Dispatchers.IO) { SceneAssetManager.loadShared(projectDir, sceneDir, SceneAssetManager.TYPE_FONTS).map { it.name } }
        } else emptyList()
        val loadedSprites = if (sceneDir != null) {
            withContext(Dispatchers.IO) { SceneAssetManager.loadShared(projectDir, sceneDir, SceneAssetManager.TYPE_SPRITES) }
        } else emptyList()
        val loadedModelAssets = if (sceneDir != null) {
            withContext(Dispatchers.IO) { SceneAssetManager.loadShared(projectDir, sceneDir, SceneAssetManager.TYPE_MODELS) }
        } else emptyList()
        val loadedVideos = if (sceneDir != null) {
            withContext(Dispatchers.IO) { SceneAssetManager.loadShared(projectDir, sceneDir, SceneAssetManager.TYPE_VIDEO).map { it.name } }
        } else emptyList()
        val loadedObjects = if (sceneDir != null) {
            withContext(Dispatchers.IO) { SceneAssetManager.load(sceneDir, SceneAssetManager.TYPE_OBJECTS).map { it.name } }
        } else emptyList()
        val loadedVars = if (sceneDir != null) {
            withContext(Dispatchers.IO) { ObjectLookStorage.loadSceneVariables(sceneDir) }
        } else emptyList()

        blocks = loadedBlocks
        looks = loadedLooks
        sceneSounds = loadedSounds
        sceneFonts = loadedFonts
        sceneSprites = loadedSprites
        sceneModelAssets = loadedModelAssets
        sceneModels = loadedModelAssets.map { it.name }
        sceneVideos = loadedVideos
        sceneObjects = loadedObjects
        savedVariables = loadedVars
        loaded = true
    }

    fun persist(updated: List<ScriptBlock>) {
        blocks = updated
        val dir = objectDir ?: return
        scope.launch(Dispatchers.IO) {
            ScriptStorage.save(dir, updated)
        }
    }

    fun addBrick(def: BrickTypeDef) {
        val initialParams = if (isStandaloneScript) {
            val resolved = def.defaultParams().toMutableMap()
            val firstObj = sceneObjects.firstOrNull()
            val secondObj = sceneObjects.getOrNull(1) ?: firstObj
            for (p in def.params) {
                if (p.type == BrickParamType.OBJECT) {
                    val cur = resolved[p.key].orEmpty()
                    if (firstObj != null && (cur.isEmpty() || cur == "Объект 1" || cur == "Себя" || cur == "Self")) {
                        resolved[p.key] = firstObj
                    } else if (secondObj != null && cur == "Объект 2") {
                        resolved[p.key] = secondObj
                    }
                }
            }
            resolved
        } else {
            def.defaultParams()
        }
        val mainBlock = ScriptBlock(typeId = def.typeId, params = initialParams)
        val additions = if (def.typeId == "if_else") {
            // «Если / Иначе» — один пункт: сразу ставим Если, Иначе и Конец
            mutableListOf(
                ScriptBlock(typeId = "if_cond", params = initialParams),
                ScriptBlock(typeId = "else_branch", params = BrickCatalog.byId("else_branch")?.defaultParams() ?: emptyMap()),
                ScriptBlock(typeId = "end_if", params = BrickCatalog.byId("end_if")?.defaultParams() ?: emptyMap())
            )
        } else {
            mutableListOf(mainBlock)
        }
        def.autoCloseTypeId?.let { closeId ->
            val closeDef = BrickCatalog.byId(closeId)
            if (closeDef != null) {
                additions.add(ScriptBlock(typeId = closeDef.typeId, params = closeDef.defaultParams()))
            }
        }
        val updated = blocks + additions
        persist(updated)
        selectedCategory = null
        showCategories = false
        scrollTick++
    }

    LaunchedEffect(scrollTick) {
        if (scrollTick > 0 && visibleLayoutBlocks.isNotEmpty()) {
            listState.animateScrollToItem(visibleLayoutBlocks.lastIndex)
        }
    }

    LaunchedEffect(draggingBlockId, autoScrollAmount) {
        val step = autoScrollAmount
        if (draggingBlockId != null && step != 0f) {
            while (draggingBlockId != null && autoScrollAmount != 0f) {
                listState.scrollBy(autoScrollAmount)
                kotlinx.coroutines.delay(16L)
            }
        }
    }

    BackHandler {
        when {
            varStyleTarget != null -> varStyleTarget = null
            formulaTarget != null -> formulaTarget = null
            pickerTarget != null -> pickerTarget = null
            editingBlock != null -> editingBlock = null
            menuBlock != null -> menuBlock = null
            showSpriteLookPicker -> showSpriteLookPicker = false
            showModelLookPicker -> showModelLookPicker = false
            pendingLookModelUris.isNotEmpty() -> pendingLookModelUris = emptyList()
            pendingLookShape != null -> pendingLookShape = null
            show3dLookAddChoice -> show3dLookAddChoice = false
            showAddLookChoice -> showAddLookChoice = false
            selectedCategory != null -> selectedCategory = null
            showCategories -> showCategories = false
            activeTab != "scripts" -> activeTab = "scripts"
            else -> onBack()
        }
    }

    // ---------- Диалоги ----------
    if (showCategories && selectedCategory == null) {
        BrickCategoryDialog(
            isEn = isEn,
            is3d = is3d,
            isGlobal = isStandaloneScript,
            onPickCategory = { selectedCategory = it },
            onDismiss = { showCategories = false }
        )
    }

    selectedCategory?.let { cat ->
        BrickPickerDialog(
            category = cat,
            isEn = isEn,
            is3d = is3d,
            isGlobal = isStandaloneScript,
            onPickBrick = { def -> addBrick(def) },
            onBackToCategories = { selectedCategory = null },
            onDismiss = {
                selectedCategory = null
                showCategories = false
            }
        )
    }

    menuBlock?.let { target ->
        val def = BrickCatalog.effectiveDef(target.typeId, isStandaloneScript)
        val index = blocks.indexOfFirst { it.id == target.id }
        if (def != null && index >= 0) {
            val isStructural = BrickCatalog.isStructural(def.typeId)
            val elseIdx = if (def.typeId == "if_cond") BrickCatalog.findMatchingElseIndex(blocks, index) else null
            val endIdx = if (def.typeId == "if_cond") BrickCatalog.findMatchingEndIndex(blocks, index) else null
            val structuralHint = if (isStructural) {
                if (isEn) {
                    "Part of a loop or condition — deleted automatically with its start block"
                } else {
                    "Часть цикла или условия — удаляется автоматически вместе с началом"
                }
            } else {
                null
            }
            val elseToggleLabel = if (def.typeId == "if_cond" && endIdx != null) {
                if (elseIdx == null) {
                    if (isEn) "Add «Else»" else "Добавить «Иначе»"
                } else {
                    if (isEn) "Remove «Else»" else "Убрать «Иначе»"
                }
            } else {
                null
            }
            val moveRange = BrickCatalog.branchRange(blocks, index)
            val isHatOrCap = def.shape == BrickShape.HAT || def.shape == BrickShape.CAP_START
            val canMoveUpSafe = moveRange.first > 0
            val canMoveDownSafe = moveRange.last < blocks.lastIndex
            BrickActionMenuDialog(
                block = blocks[index],
                def = def,
                isEn = isEn,
                canMoveUp = canMoveUpSafe,
                canMoveDown = canMoveDownSafe,
                allowFreeze = !isStructural,
                allowDuplicate = !isStructural,
                allowDelete = !isStructural,
                structuralHint = structuralHint,
                elseToggleLabel = elseToggleLabel,
                onToggleElse = if (def.typeId == "if_cond" && endIdx != null) {
                    {
                        val updated = blocks.toMutableList()
                        if (elseIdx == null) {
                            updated.add(endIdx, ScriptBlock(typeId = "else_branch"))
                        } else {
                            updated.removeAt(elseIdx)
                        }
                        persist(updated)
                        menuBlock = null
                    }
                } else {
                    null
                },
                onEditVarStyle = if (def.typeId == "show_var" || def.typeId == "show_text") {
                    {
                        val cur = blocks[index]
                        menuBlock = null
                        varStyleTarget = cur
                    }
                } else {
                    null
                },
                styleActionLabel = if (def.typeId == "show_text") {
                    if (isEn) "Text style" else "Стиль текста"
                } else {
                    null
                },
                onToggleFreeze = {
                    val cur = blocks[index]
                    val updated = blocks.toMutableList()
                    updated[index] = cur.copy(frozen = !cur.frozen)
                    persist(updated)
                    menuBlock = null
                },
                onEditParams = {
                    val cur = blocks[index]
                    menuBlock = null
                    editingBlock = cur
                },
                onDuplicate = {
                    persist(BrickCatalog.duplicateWithStructure(blocks, index))
                    menuBlock = null
                },
                onDelete = {
                    val id = target.id
                    menuBlock = null
                    val removeCount = BrickCatalog.removedCountFor(blocks, id)
                    if (removeCount > 1 || AppSettings.isConfirmDeleteEnabled(context)) {
                        pendingDeleteId = id
                    } else {
                        persist(BrickCatalog.removeWithStructure(blocks, id))
                        Toast.makeText(context, LanguageManager.get("item_deleted"), Toast.LENGTH_SHORT).show()
                    }
                },
                onMoveUp = {
                    val range = BrickCatalog.branchRange(blocks, index)
                    if (range.first > 0) {
                        val prevIdx = range.first - 1
                        val prevShape = BrickCatalog.byId(blocks[prevIdx].typeId)?.shape
                        val insertAt = if (def.shape == BrickShape.HAT) {
                            var scan = prevIdx
                            while (scan > 0 && BrickCatalog.byId(blocks[scan].typeId)?.shape != BrickShape.HAT) scan--
                            scan
                        } else if (isHatOrCap && prevShape == BrickShape.CAP_END) {
                            var depth = 0
                            var scan = prevIdx - 1
                            while (scan >= 0) {
                                val sh = BrickCatalog.byId(blocks[scan].typeId)?.shape
                                if (sh == BrickShape.CAP_END) depth++
                                else if (sh == BrickShape.CAP_START) {
                                    if (depth == 0) break
                                    depth--
                                }
                                scan--
                            }
                            scan.coerceAtLeast(0)
                        } else {
                            prevIdx
                        }
                        val group = blocks.subList(range.first, range.last + 1).toList()
                        val updated = blocks.toMutableList()
                        repeat(group.size) { updated.removeAt(range.first) }
                        updated.addAll(insertAt.coerceIn(0, updated.size), group)
                        persist(updated)
                    }
                },
                onMoveDown = {
                    val range = BrickCatalog.branchRange(blocks, index)
                    if (range.last < blocks.lastIndex) {
                        val nextIdx = range.last + 1
                        val nextRange = BrickCatalog.branchRange(blocks, nextIdx)
                        val targetAfter = if (def.shape == BrickShape.HAT || isHatOrCap) nextRange.last + 1 else nextIdx + 1
                        val group = blocks.subList(range.first, range.last + 1).toList()
                        val updated = blocks.toMutableList()
                        repeat(group.size) { updated.removeAt(range.first) }
                        val insertAt = (targetAfter - group.size).coerceIn(0, updated.size)
                        updated.addAll(insertAt, group)
                        persist(updated)
                    }
                },
                onDismiss = { menuBlock = null }
            )
        } else {
            menuBlock = null
        }
    }

    if (showAddLookChoice) {
        LookAddChoiceDialog(
            onFromGallery = {
                showAddLookChoice = false
                pickLookImage.launch("image/*")
            },
            onFromSprites = {
                showAddLookChoice = false
                showSpriteLookPicker = true
            },
            onDismiss = { showAddLookChoice = false }
        )
    }

    if (showSpriteLookPicker) {
        AssetPickerDialog(
            title = LanguageManager.get("pick_sprite_title"),
            items = sceneSprites,
            emptyText = LanguageManager.get("no_sprites"),
            onPick = { sprite ->
                showSpriteLookPicker = false
                val dir = objectDir
                val srcPath = sprite.imagePath
                if (dir != null && srcPath != null) {
                    scope.launch {
                        val beforeCount = looks.size
                        val updated = withContext(Dispatchers.IO) {
                            ObjectLookStorage.addFromFile(dir, sprite.name, File(srcPath))
                        }
                        looks = updated
                        looksRefreshTick++
                        Toast.makeText(
                            context,
                            LanguageManager.get(if (updated.size > beforeCount) "looks_added" else "looks_add_error"),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                } else {
                    Toast.makeText(context, LanguageManager.get("looks_add_error"), Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { showSpriteLookPicker = false }
        )
    }

    if (show3dLookAddChoice) {
        AddObjectDialog(
            title = LanguageManager.get("looks_add_title"),
            is3d = true,
            onFromFiles = {
                show3dLookAddChoice = false
                pickLookModels.launch("*/*")
            },
            onFromLibrary = {
                show3dLookAddChoice = false
                showModelLookPicker = true
            },
            onFromGallery = {
                show3dLookAddChoice = false
            },
            onCreateShape = { shape ->
                show3dLookAddChoice = false
                pendingLookShape = shape
            },
            onDismiss = { show3dLookAddChoice = false }
        )
    }

    if (pendingLookModelUris.isNotEmpty()) {
        val uris = pendingLookModelUris
        val sDir = sceneDir
        val pDir = remember(sDir) { sDir?.let { SceneAssetManager.projectDirForScene(it) } }
        val targetModelRoot = pDir ?: sDir
        val objDir = objectDir
        NameInputDialog(
            title = LanguageManager.get("new_model_title"),
            initialName = "",
            isTaken = { n ->
                targetModelRoot != null && SceneAssetManager.isNameTaken(targetModelRoot, SceneAssetManager.TYPE_MODELS, n)
            },
            onDismiss = { pendingLookModelUris = emptyList() },
            onConfirm = { name ->
                pendingLookModelUris = emptyList()
                if (targetModelRoot == null || objDir == null) {
                    Toast.makeText(context, LanguageManager.get("looks_add_error"), Toast.LENGTH_SHORT).show()
                    return@NameInputDialog
                }
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        val newModelId = SceneAssetManager.addModel(
                            context,
                            targetModelRoot,
                            name,
                            uris,
                            SceneAssetManager.TYPE_MODELS
                        ) ?: return@withContext null
                        val updatedLooks = ObjectLookStorage.addModelLook(objDir, name, newModelId)
                        val refreshedModels = SceneAssetManager.loadShared(pDir, sDir, SceneAssetManager.TYPE_MODELS)
                        updatedLooks to refreshedModels
                    }
                    if (result != null) {
                        looks = result.first
                        sceneModelAssets = result.second
                        sceneModels = result.second.map { it.name }
                        looksRefreshTick++
                        Toast.makeText(context, LanguageManager.get("looks_added"), Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, LanguageManager.get("looks_add_error"), Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    pendingLookShape?.let { shape ->
        val objDir = objectDir
        val baseLabel = LanguageManager.get(
            when (shape) {
                "circle" -> "shape_name_circle"
                "triangle" -> "shape_name_triangle"
                "cylinder" -> "shape_name_cylinder"
                else -> "shape_name_square"
            }
        )
        val defaultName = remember(shape, looks) {
            var n = 1
            while (looks.any { it.name.equals("$baseLabel $n", ignoreCase = true) }) n++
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
            isTaken = { n -> looks.any { it.name.equals(n, ignoreCase = true) } },
            onDismiss = { pendingLookShape = null },
            onConfirm = { name ->
                pendingLookShape = null
                if (objDir == null) {
                    Toast.makeText(context, LanguageManager.get("looks_add_error"), Toast.LENGTH_SHORT).show()
                    return@NameInputDialog
                }
                scope.launch {
                    val updated = withContext(Dispatchers.IO) {
                        ObjectLookStorage.addPrimitiveLook(objDir, name, shape)
                    }
                    looks = updated
                    looksRefreshTick++
                    Toast.makeText(context, LanguageManager.get("looks_added"), Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    if (showModelLookPicker) {
        AssetPickerDialog(
            title = LanguageManager.get("pick_model_title"),
            items = sceneModelAssets,
            emptyText = LanguageManager.get("models_first"),
            onPick = { modelAsset ->
                showModelLookPicker = false
                val dir = objectDir ?: return@AssetPickerDialog
                scope.launch {
                    val updated = withContext(Dispatchers.IO) {
                        ObjectLookStorage.addModelLook(dir, modelAsset.name, modelAsset.id)
                    }
                    looks = updated
                    looksRefreshTick++
                    Toast.makeText(context, LanguageManager.get("looks_added"), Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { showModelLookPicker = false }
        )
    }

    editingBlock?.let { target ->
        val def = BrickCatalog.effectiveDef(target.typeId, isStandaloneScript)
        val index = blocks.indexOfFirst { it.id == target.id }
        if (def != null && index >= 0) {
            BrickEditDialog(
                block = blocks[index],
                def = def,
                isEn = isEn,
                pickerData = pickerData,
                onSave = { newParams ->
                    val updated = blocks.toMutableList()
                    updated[index] = blocks[index].copy(params = newParams)
                    persist(updated)
                    editingBlock = null
                },
                onDismiss = { editingBlock = null }
            )
        } else {
            editingBlock = null
        }
    }

    pickerTarget?.let { (targetBlock, paramDef) ->
        val index = blocks.indexOfFirst { it.id == targetBlock.id }
        if (index >= 0) {
            val currentBlock = blocks[index]
            ParamPickerDialog(
                paramDef = paramDef,
                currentValue = currentBlock.valueOf(paramDef.key),
                isEn = isEn,
                pickerData = pickerData,
                onPick = { value ->
                    val updated = blocks.toMutableList()
                    val newParams = currentBlock.params.toMutableMap()
                    newParams[paramDef.key] = value
                    updated[index] = currentBlock.copy(params = newParams)
                    persist(updated)
                    pickerTarget = null
                },
                onOpenFormula = if (paramDef.type != BrickParamType.CHOICE) {
                    {
                        pickerTarget = null
                        formulaTarget = currentBlock to paramDef
                    }
                } else {
                    null
                },
                onDismiss = { pickerTarget = null }
            )
        } else {
            pickerTarget = null
        }
    }

    varStyleTarget?.let { targetBlock ->
        val index = blocks.indexOfFirst { it.id == targetBlock.id }
        if (index >= 0) {
            val currentBlock = blocks[index]
            val isTextStyle = currentBlock.typeId == "show_text"
            VariableStyleDialog(
                isEn = isEn,
                initialSample = if (isTextStyle) {
                    if (isEn) "Sample text" else "Пример текста"
                } else {
                    currentBlock.valueOf("name").ifBlank { "555" }
                },
                initialSize = currentBlock.params["size"]?.toIntOrNull() ?: 28,
                initialAlign = currentBlock.params["align"] ?: "center",
                initialColorHex = currentBlock.params["color"] ?: "#E4E6DE",
                initialOpacity = currentBlock.params["alpha"]?.toIntOrNull() ?: 100,
                dialogTitle = if (isTextStyle) {
                    if (isEn) "Text style" else "Стиль текста"
                } else {
                    null
                },
                onConfirm = { sizePx, alignVal, colorHexVal, opacityPct ->
                    val updated = blocks.toMutableList()
                    val newParams = currentBlock.params.toMutableMap()
                    newParams["size"] = sizePx.toString()
                    newParams["align"] = alignVal
                    newParams["color"] = colorHexVal
                    newParams["alpha"] = opacityPct.toString()
                    updated[index] = currentBlock.copy(params = newParams)
                    persist(updated)
                    varStyleTarget = null
                },
                onDismiss = { varStyleTarget = null }
            )
        } else {
            varStyleTarget = null
        }
    }

    formulaTarget?.let { (targetBlock, paramDef) ->
        val index = blocks.indexOfFirst { it.id == targetBlock.id }
        if (index >= 0) {
            val currentBlock = blocks[index]
            val currentDef = BrickCatalog.effectiveDef(currentBlock.typeId, isStandaloneScript)
            FormulaEditorDialog(
                title = paramDef.label(isEn),
                initialValue = currentBlock.valueOf(paramDef.key),
                isEn = isEn,
                variables = availableVariables,
                choices = paramDef.choices(isEn),
                previewBlock = currentBlock,
                previewDef = currentDef,
                previewParamKey = paramDef.key,
                onConfirm = { value ->
                    val updated = blocks.toMutableList()
                    val newParams = currentBlock.params.toMutableMap()
                    newParams[paramDef.key] = value
                    updated[index] = currentBlock.copy(params = newParams)
                    persist(updated)
                    formulaTarget = null
                },
                onDismiss = { formulaTarget = null }
            )
        } else {
            formulaTarget = null
        }
    }

    pendingDeleteId?.let { idToRemove ->
        val removeCount = BrickCatalog.removedCountFor(blocks, idToRemove)
        val confirmMessage = if (removeCount > 1) {
            if (isEn) {
                "Delete this branch and all nested blocks ($removeCount blocks total)?"
            } else {
                "Удалить эту ветку вместе со всеми вложенными блоками (всего блоков: $removeCount)?"
            }
        } else {
            LanguageManager.get("delete_message")
        }
        AlertDialog(
            onDismissRequest = { pendingDeleteId = null },
            containerColor = cardBg,
            title = { Text(LanguageManager.get("delete_title"), color = textPrimary, fontFamily = titleFont) },
            text = { Text(confirmMessage, color = textSecondary, fontFamily = bodyFont) },
            confirmButton = {
                TextButton(
                    onClick = {
                        persist(BrickCatalog.removeWithStructure(blocks, idToRemove))
                        pendingDeleteId = null
                        Toast.makeText(context, LanguageManager.get("item_deleted"), Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text(LanguageManager.get("action_delete"), color = dangerColor, fontFamily = bodyFont)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteId = null }) {
                    Text(LanguageManager.get("cancel"), color = textSecondary, fontFamily = bodyFont)
                }
            }
        )
    }

    // ---------- Общие элементы ----------
    val header: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, start = 16.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(cardBg)
                    .border(1.dp, borderColor, CircleShape)
                    .clickable { onBack() }
                    .semantics { contentDescription = LanguageManager.get("cancel") }
                    .testTag("scripts_back_button"),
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

            Spacer(modifier = Modifier.width(12.dp))

            // Миниатюра объекта
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(cardBg)
                    .border(1.dp, borderColor, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                val primaryLookFile = objectDir?.let { d -> looks.firstOrNull()?.file(d) }
                val imgPath = primaryLookFile?.takeIf { it.exists() }?.absolutePath ?: asset.imagePath
                when {
                    is3d -> CubeIcon(modifier = Modifier.size(24.dp))
                    imgPath != null -> Image(
                        painter = rememberAsyncImagePainter(
                            model = ImageRequest.Builder(context)
                                .data(File(imgPath))
                                .memoryCacheKey("$imgPath|${File(imgPath).lastModified()}|$looksRefreshTick")
                                .crossfade(true)
                                .build()
                        ),
                        contentDescription = asset.name,
                        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)),
                        contentScale = ContentScale.Crop
                    )
                    else -> Image(
                        painter = painterResource(id = R.drawable.defscene),
                        contentDescription = asset.name,
                        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)),
                        contentScale = ContentScale.Crop
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = asset.name,
                    color = textPrimary,
                    fontSize = 20.sp,
                    fontFamily = titleFont,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val subtitle = if (activeTab == "looks") {
                    if (looks.isEmpty()) LanguageManager.get("tab_looks")
                    else "${LanguageManager.get("tab_looks")} · ${looks.size}"
                } else {
                    if (blocks.isEmpty()) LanguageManager.get("scripts_subtitle")
                    else "${LanguageManager.get("scripts_subtitle")} · ${blocks.size}"
                }
                Text(
                    text = subtitle,
                    color = textSecondary,
                    fontSize = 12.sp,
                    fontFamily = bodyFont,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    val tabBar: @Composable () -> Unit = {
        if (!isStandaloneScript) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "scripts" to LanguageManager.get("tab_scripts"),
                "looks" to LanguageManager.get("tab_looks")
            ).forEach { (key, label) ->
                val selected = activeTab == key
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) textPrimary else cardBg)
                        .border(1.dp, if (selected) textPrimary else borderColor, RoundedCornerShape(12.dp))
                        .clickable { activeTab = key }
                        .testTag("object_tab_$key"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (selected) bgColor else textSecondary,
                        fontSize = 14.sp,
                        fontFamily = bodyFont,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        }
    }

    val plusButton: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(cardBg)
                .border(1.dp, borderColor, RoundedCornerShape(16.dp))
                .clickable {
                    if (activeTab == "looks") {
                        if (is3d) show3dLookAddChoice = true else showAddLookChoice = true
                    } else {
                        selectedCategory = null
                        showCategories = true
                    }
                }
                .semantics {
                    contentDescription = if (activeTab == "looks") {
                        LanguageManager.get("looks_add_title")
                    } else {
                        LanguageManager.get("scripts_add_brick")
                    }
                }
                .testTag("scripts_plus_button"),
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

    val playButton: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(cardBg)
                .border(1.dp, borderColor, RoundedCornerShape(16.dp))
                .clickable {
                    objectDir?.let { ScriptStorage.save(it, blocks) }
                    onPlay()
                }
                .semantics { contentDescription = LanguageManager.get("scripts_play") }
                .testTag("scripts_play_button"),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(32.dp)) {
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

    val canvasArea: @Composable (Modifier) -> Unit = { modifier ->
        val indentStepPx = with(density) { 18.dp.toPx() }
        val snapOverlapPx = with(density) { 5.dp.roundToPx() }

        Box(
            modifier = modifier
                .drawBehind {
                    val spacing = 26.dp.toPx()
                    var x = spacing * 0.5f
                    while (x < size.width) {
                        var y = spacing * 0.5f
                        while (y < size.height) {
                            drawCircle(color = dotColor, radius = 1.4.dp.toPx(), center = Offset(x, y))
                            y += spacing
                        }
                        x += spacing
                    }
                }
        ) {
            when {
                !loaded -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = LanguageManager.get("loading"),
                            color = textSecondary,
                            fontFamily = bodyFont
                        )
                    }
                }
                blocks.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 32.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Небольшое превью силуэта блоков в пустом состоянии
                        Box(modifier = Modifier.width(210.dp)) {
                            PocketBrickView(
                                def = BrickCatalog.byId("when_started")!!,
                                params = emptyMap(),
                                isEn = isEn,
                                compact = true,
                                modifier = Modifier.graphicsLayer { alpha = 0.32f }
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = LanguageManager.get("scripts_empty"),
                            color = textPrimary,
                            fontSize = 16.sp,
                            fontFamily = bodyFont,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = LanguageManager.get("scripts_empty_hint"),
                            color = textSecondary,
                            fontSize = 13.sp,
                            fontFamily = bodyFont,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { startOffset ->
                                        val hit = listState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                                            startOffset.y.toInt() in info.offset..(info.offset + info.size)
                                        } ?: return@detectDragGesturesAfterLongPress
                                        val item = layoutRef.getOrNull(hit.index) ?: return@detectDragGesturesAfterLongPress
                                        // Мёртвые структурные блоки (конец цикла/условия, «Иначе») нельзя перетаскивать
                                        if (BrickCatalog.isStructural(item.def.typeId)) return@detectDragGesturesAfterLongPress
                                        val currentList = blocksRef
                                        val startIdx = currentList.indexOfFirst { it.id == item.block.id }
                                        if (startIdx < 0) return@detectDragGesturesAfterLongPress
                                        val range = BrickCatalog.branchRange(currentList, startIdx)
                                        draggingBlockId = item.block.id
                                        dragOriginRange = range
                                        draggingGroupIds = currentList.subList(range.first, range.last + 1)
                                            .map { it.id }.toSet()
                                        dragPointerY = startOffset.y
                                        dragGrabOffsetY = (startOffset.y - hit.offset).coerceIn(0f, hit.size.toFloat())
                                        dragAccumDeltaY = 0f
                                        dropInsertIndex = range.first
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    },
                                    onDrag = { change, dragAmount ->
                                        val activeId = draggingBlockId ?: return@detectDragGesturesAfterLongPress
                                        val range = dragOriginRange ?: return@detectDragGesturesAfterLongPress
                                        change.consume()
                                        dragPointerY = change.position.y
                                        dragAccumDeltaY += dragAmount.y

                                        // Авто-прокрутка возле верхнего / нижнего края
                                        val vh = listState.layoutInfo.viewportEndOffset.toFloat()
                                        val edge = with(density) { 64.dp.toPx() }
                                        autoScrollAmount = when {
                                            dragPointerY < edge -> -12f
                                            dragPointerY > vh - edge -> 12f
                                            else -> 0f
                                        }

                                        val currentList = blocksRef
                                        val isDraggingHat = BrickCatalog.byId(
                                            currentList.firstOrNull { it.id == activeId }?.typeId.orEmpty()
                                        )?.shape == BrickShape.HAT

                                        val visible = listState.layoutInfo.visibleItemsInfo
                                        if (visible.isNotEmpty()) {
                                            val curLayout = layoutRef
                                            var rawVisibleInsert = visible.last().index + 1
                                            for (info in visible) {
                                                val mid = info.offset + info.size * 0.5f
                                                if (dragPointerY < mid) {
                                                    rawVisibleInsert = info.index
                                                    break
                                                }
                                            }
                                            val rawBlockInsert = when {
                                                rawVisibleInsert >= curLayout.size -> currentList.size
                                                rawVisibleInsert <= 0 -> curLayout.firstOrNull()?.index ?: 0
                                                else -> curLayout[rawVisibleInsert].index
                                            }
                                            val clamped = rawBlockInsert.coerceIn(0, currentList.size)
                                            // Не позволяем вставлять группу внутрь самой себя
                                            val safeInsert = if (clamped in (range.first + 1)..range.last) {
                                                range.first
                                            } else if (isDraggingHat && clamped in 1 until currentList.size &&
                                                BrickCatalog.byId(currentList[clamped].typeId)?.shape != BrickShape.HAT
                                            ) {
                                                // Для шапки притягиваемся к ближайшей границе стеков событий
                                                var scan = clamped
                                                while (scan < currentList.size &&
                                                    BrickCatalog.byId(currentList[scan].typeId)?.shape != BrickShape.HAT
                                                ) scan++
                                                scan
                                            } else {
                                                clamped
                                            }
                                            if (safeInsert != dropInsertIndex) {
                                                dropInsertIndex = safeInsert
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        }
                                    },
                                    onDragEnd = {
                                        val activeId = draggingBlockId
                                        val range = dragOriginRange
                                        val targetInsert = dropInsertIndex
                                        draggingGroupIds = emptySet()
                                        draggingBlockId = null
                                        dragOriginRange = null
                                        dragPointerY = 0f
                                        dragGrabOffsetY = 0f
                                        dragAccumDeltaY = 0f
                                        dropInsertIndex = -1
                                        autoScrollAmount = 0f

                                        if (activeId != null && range != null && targetInsert >= 0) {
                                            val currentList = blocksRef
                                            if (range.first in currentList.indices &&
                                                range.last in currentList.indices &&
                                                range.first <= range.last &&
                                                targetInsert !in range.first..(range.last + 1)
                                            ) {
                                                val group = currentList.subList(range.first, range.last + 1).toList()
                                                val updated = currentList.toMutableList()
                                                repeat(group.size) { updated.removeAt(range.first) }
                                                val adjustedInsert = if (targetInsert > range.last) {
                                                    targetInsert - group.size
                                                } else {
                                                    targetInsert
                                                }.coerceIn(0, updated.size)
                                                updated.addAll(adjustedInsert, group)
                                                persist(updated)
                                            }
                                        }
                                    },
                                    onDragCancel = {
                                        draggingGroupIds = emptySet()
                                        draggingBlockId = null
                                        dragOriginRange = null
                                        dragPointerY = 0f
                                        dragGrabOffsetY = 0f
                                        dragAccumDeltaY = 0f
                                        dropInsertIndex = -1
                                        autoScrollAmount = 0f
                                    }
                                )
                            },
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 100.dp)
                    ) {
                        itemsIndexed(
                            items = visibleLayoutBlocks,
                            key = { _, item -> item.block.id }
                        ) { visibleIdx, item ->
                            val isDeadStructural = BrickCatalog.isStructural(item.def.typeId)
                            val collapseEndIdx = when (item.def.shape) {
                                BrickShape.CAP_START -> BrickCatalog.findMatchingEndIndex(blocks, item.index)
                                BrickShape.HAT -> BrickCatalog.branchRange(blocks, item.index).last.takeIf { it > item.index }
                                else -> null
                            }
                            val canCollapse = collapseEndIdx != null
                            val isCollapsed = canCollapse && collapsedBlockIds.contains(item.block.id)
                            val hiddenCount = if (isCollapsed && collapseEndIdx != null && collapseEndIdx > item.index) {
                                val range = if (item.def.shape == BrickShape.HAT) {
                                    (item.index + 1)..collapseEndIdx
                                } else {
                                    (item.index + 1) until collapseEndIdx
                                }
                                range.count { !BrickCatalog.isStructural(blocks[it].typeId) }
                            } else 0
                            val isDragging = item.block.id == draggingBlockId
                            val inGroup = draggingGroupIds.contains(item.block.id)
                            val origin = dragOriginRange
                            val showInsertBefore = draggingBlockId != null &&
                                origin != null &&
                                dropInsertIndex == item.index &&
                                dropInsertIndex !in origin.first..(origin.last + 1)
                            val showInsertAfter = draggingBlockId != null &&
                                origin != null &&
                                visibleIdx == visibleLayoutBlocks.lastIndex &&
                                dropInsertIndex == blocks.size &&
                                origin.last != blocks.lastIndex
                            val topGap = if (item.def.shape == BrickShape.HAT && item.index > 0) 22.dp else 0.dp
                            val bottomOverlapPx = if (!item.isStackEnd) snapOverlapPx else 0
                            val indentDp = (item.indentLevel * 18).dp

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = topGap)
                                    .zIndex(if (isDragging || inGroup) 1000f else (layoutBlocks.size - item.index).toFloat())
                                    .layout { measurable, constraints ->
                                        val placeable = measurable.measure(constraints)
                                        val h = (placeable.height - bottomOverlapPx).coerceAtLeast(0)
                                        layout(placeable.width, h) {
                                            placeable.placeRelative(0, 0)
                                        }
                                    }
                                    .graphicsLayer {
                                        if (isDragging || inGroup) {
                                            val headInfo = listState.layoutInfo.visibleItemsInfo
                                                .firstOrNull { it.key == draggingBlockId }
                                            translationY = if (headInfo != null) {
                                                (dragPointerY - dragGrabOffsetY) - headInfo.offset
                                            } else {
                                                dragAccumDeltaY
                                            }
                                            if (isDragging) {
                                                scaleX = 1.03f
                                                scaleY = 1.03f
                                                alpha = 0.94f
                                            } else {
                                                alpha = 0.88f
                                            }
                                        }
                                    }
                                    .drawBehind {
                                        if (item.indentLevel > 0 && !isDragging && !inGroup) {
                                            val railColor = if (item.block.frozen) {
                                                Color(0xFF5D6166).copy(alpha = 0.7f)
                                            } else {
                                                Color(BrickCategory.CONTROL.colorHex).copy(alpha = 0.75f)
                                            }
                                            val railWidth = 6.dp.toPx()
                                            for (lvl in 0 until item.indentLevel) {
                                                val x = lvl * indentStepPx + 2.dp.toPx()
                                                drawRect(
                                                    color = railColor,
                                                    topLeft = Offset(x, 0f),
                                                    size = androidx.compose.ui.geometry.Size(
                                                        railWidth,
                                                        size.height
                                                    )
                                                )
                                            }
                                        }
                                        if (showInsertBefore) {
                                            val lineH = 4.dp.toPx()
                                            drawRoundRect(
                                                color = Color(0xFFE4E6DE),
                                                topLeft = Offset(0f, -lineH * 0.5f),
                                                size = androidx.compose.ui.geometry.Size(size.width, lineH),
                                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(lineH, lineH)
                                            )
                                        }
                                        if (showInsertAfter) {
                                            val lineH = 4.dp.toPx()
                                            drawRoundRect(
                                                color = Color(0xFFE4E6DE),
                                                topLeft = Offset(0f, size.height - bottomOverlapPx - lineH),
                                                size = androidx.compose.ui.geometry.Size(size.width, lineH),
                                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(lineH, lineH)
                                            )
                                        }
                                    }
                                    .padding(start = indentDp)
                                    .let { base ->
                                        // Полностью убираем клики, ripple и hover-эффекты у мёртвых структурных блоков
                                        if (isDeadStructural) {
                                            base
                                        } else {
                                            base.clickable {
                                                if (draggingBlockId == null) {
                                                    menuBlock = item.block
                                                }
                                            }
                                        }
                                    }
                                    .testTag("script_brick_${item.index}")
                            ) {
                                PocketBrickView(
                                    def = item.def,
                                    params = item.block.params,
                                    isEn = isEn,
                                    isDragging = isDragging,
                                    isFrozen = item.block.frozen,
                                    showDragHandle = !isDeadStructural,
                                    isCollapsed = isCollapsed,
                                    hiddenCount = hiddenCount,
                                    showCollapseArrow = canCollapse,
                                    onParamClick = if (isDeadStructural) null else { paramDef ->
                                        if (draggingBlockId == null) {
                                            if (paramDef.type.usesMiniPicker()) {
                                                pickerTarget = item.block to paramDef
                                            } else {
                                                formulaTarget = item.block to paramDef
                                            }
                                        }
                                    }
                                )
                                if (canCollapse) {
                                    val arrowTopPad = if (item.def.shape == BrickShape.HAT) 8.dp else 0.dp
                                    val arrowBottomPad = if (item.def.shape == BrickShape.HAT) 0.dp else 2.dp
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.CenterEnd)
                                            .padding(end = 18.dp, top = arrowTopPad, bottom = arrowBottomPad)
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                if (draggingBlockId == null) {
                                                    collapsedBlockIds = if (isCollapsed) {
                                                        collapsedBlockIds - item.block.id
                                                    } else {
                                                        collapsedBlockIds + item.block.id
                                                    }
                                                }
                                            }
                                            .semantics {
                                                contentDescription = if (isCollapsed) {
                                                    if (isEn) "Expand branch" else "Развернуть ветку"
                                                } else {
                                                    if (isEn) "Collapse branch" else "Свернуть ветку"
                                                }
                                            }
                                            .testTag("script_brick_collapse_${item.index}")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val looksContent: @Composable (Modifier) -> Unit = { modifier ->
        ObjectLooksTab(
            looks = looks,
            objectDir = objectDir,
            isLandscape = isLandscape,
            refreshTick = looksRefreshTick,
            onReorder = { reordered ->
                looks = reordered
                val dir = objectDir ?: return@ObjectLooksTab
                scope.launch {
                    withContext(Dispatchers.IO) { ObjectLookStorage.saveOrder(dir, reordered) }
                    looksRefreshTick++
                }
            },
            onRename = { look, newName ->
                val dir = objectDir ?: return@ObjectLooksTab
                scope.launch {
                    looks = withContext(Dispatchers.IO) { ObjectLookStorage.rename(dir, look.id, newName) }
                    looksRefreshTick++
                }
            },
            onDelete = { look ->
                val dir = objectDir ?: return@ObjectLooksTab
                scope.launch {
                    looks = withContext(Dispatchers.IO) { ObjectLookStorage.delete(dir, look.id) }
                    looksRefreshTick++
                    Toast.makeText(context, LanguageManager.get("item_deleted"), Toast.LENGTH_SHORT).show()
                }
            },
            modifier = modifier,
            is3d = is3d,
            modelNamesById = remember(sceneModelAssets) { sceneModelAssets.associate { it.id to it.name } }
        )
    }

    // ---------- Разметка ----------
    if (isLandscape) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(bgColor)
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            header()
            tabBar()
            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (activeTab == "looks") {
                    looksContent(Modifier.weight(1f).fillMaxHeight())
                } else {
                    canvasArea(Modifier.weight(1f).fillMaxHeight())
                }
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(end = 24.dp, start = 12.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    plusButton()
                    if (onOpenSceneEditor != null) {
                        Spacer(modifier = Modifier.height(14.dp))
                        EyeCanvasButton(
                            onClick = {
                                objectDir?.let { ScriptStorage.save(it, blocks) }
                                onOpenSceneEditor()
                            },
                            contentDescription = LanguageManager.get("scene_editor_title"),
                            testTag = "scripts_eye_button"
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    playButton()
                }
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(bgColor)
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            header()
            tabBar()
            if (activeTab == "looks" && !isStandaloneScript) {
                looksContent(Modifier.weight(1f).fillMaxWidth())
            } else {
                canvasArea(Modifier.weight(1f).fillMaxWidth())
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 20.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                plusButton()
                if (onOpenSceneEditor != null) {
                    Spacer(modifier = Modifier.width(16.dp))
                    EyeCanvasButton(
                        onClick = {
                            objectDir?.let { ScriptStorage.save(it, blocks) }
                            onOpenSceneEditor()
                        },
                        contentDescription = LanguageManager.get("scene_editor_title"),
                        testTag = "scripts_eye_button"
                    )
                }
                Spacer(modifier = Modifier.width(16.dp))
                playButton()
            }
        }
    }
}
