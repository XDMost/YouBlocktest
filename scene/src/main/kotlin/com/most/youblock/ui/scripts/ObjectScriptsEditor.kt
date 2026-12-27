package com.most.youblock

import android.content.res.Configuration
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
    var pendingDeleteId by remember { mutableStateOf<String?>(null) }

    var showAddLookChoice by remember { mutableStateOf(false) }
    var showSpriteLookPicker by remember { mutableStateOf(false) }
    var showModelLookPicker by remember { mutableStateOf(false) }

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

    // Состояние drag-and-drop перетаскивания блоков (долгое нажатие, без зоны удаления внизу)
    val listState = rememberLazyListState()
    var draggingBlockId by remember { mutableStateOf<String?>(null) }
    var dragPointerY by remember { mutableFloatStateOf(0f) }
    var dragGrabOffsetY by remember { mutableFloatStateOf(0f) }
    var draggingGroupIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var autoScrollAmount by remember { mutableFloatStateOf(0f) }
    var scrollTick by remember { mutableIntStateOf(0) }

    val blocksRef by rememberUpdatedState(blocks)
    val layoutBlocks = remember(blocks, isStandaloneScript) {
        BrickCatalog.computeLayout(blocks, isGlobal = isStandaloneScript)
    }
    val layoutRef by rememberUpdatedState(layoutBlocks)
    val varsFromBlocks = remember(blocks) {
        blocks.mapNotNull { b ->
            when (b.typeId) {
                "set_var", "change_var", "show_var", "hide_var",
                "set_var_pos", "set_var_size", "set_var_font", "set_var_text" ->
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
        val loadedSounds = if (sceneDir != null) {
            withContext(Dispatchers.IO) { SceneAssetManager.load(sceneDir, SceneAssetManager.TYPE_SOUNDS).map { it.name } }
        } else emptyList()
        val loadedFonts = if (sceneDir != null) {
            withContext(Dispatchers.IO) { SceneAssetManager.load(sceneDir, SceneAssetManager.TYPE_FONTS).map { it.name } }
        } else emptyList()
        val loadedSprites = if (sceneDir != null) {
            withContext(Dispatchers.IO) { SceneAssetManager.load(sceneDir, SceneAssetManager.TYPE_SPRITES) }
        } else emptyList()
        val loadedModelAssets = if (sceneDir != null) {
            withContext(Dispatchers.IO) { SceneAssetManager.load(sceneDir, SceneAssetManager.TYPE_MODELS) }
        } else emptyList()
        val loadedVideos = if (sceneDir != null) {
            withContext(Dispatchers.IO) { SceneAssetManager.load(sceneDir, SceneAssetManager.TYPE_VIDEO).map { it.name } }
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
        if (scrollTick > 0 && blocks.isNotEmpty()) {
            listState.animateScrollToItem(blocks.lastIndex)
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
            formulaTarget != null -> formulaTarget = null
            pickerTarget != null -> pickerTarget = null
            editingBlock != null -> editingBlock = null
            menuBlock != null -> menuBlock = null
            showSpriteLookPicker -> showSpriteLookPicker = false
            showModelLookPicker -> showModelLookPicker = false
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
            BrickActionMenuDialog(
                block = blocks[index],
                def = def,
                isEn = isEn,
                canMoveUp = index > 0,
                canMoveDown = index < blocks.lastIndex,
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
                    if (AppSettings.isConfirmDeleteEnabled(context)) {
                        pendingDeleteId = id
                    } else {
                        persist(BrickCatalog.removeWithStructure(blocks, id))
                        Toast.makeText(context, LanguageManager.get("item_deleted"), Toast.LENGTH_SHORT).show()
                    }
                },
                onMoveUp = {
                    if (index > 0) {
                        val updated = blocks.toMutableList()
                        val item = updated.removeAt(index)
                        updated.add(index - 1, item)
                        persist(updated)
                    }
                },
                onMoveDown = {
                    if (index < blocks.lastIndex) {
                        val updated = blocks.toMutableList()
                        val item = updated.removeAt(index)
                        updated.add(index + 1, item)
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

    formulaTarget?.let { (targetBlock, paramDef) ->
        val index = blocks.indexOfFirst { it.id == targetBlock.id }
        if (index >= 0) {
            val currentBlock = blocks[index]
            FormulaEditorDialog(
                title = paramDef.label(isEn),
                initialValue = currentBlock.valueOf(paramDef.key),
                isEn = isEn,
                variables = availableVariables,
                choices = paramDef.choices(isEn),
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
        AlertDialog(
            onDismissRequest = { pendingDeleteId = null },
            containerColor = cardBg,
            title = { Text(LanguageManager.get("delete_title"), color = textPrimary, fontFamily = titleFont) },
            text = { Text(LanguageManager.get("delete_message"), color = textSecondary, fontFamily = bodyFont) },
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
                        if (is3d) showModelLookPicker = true else showAddLookChoice = true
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
                                        draggingBlockId = item.block.id
                                        val startIdx = blocksRef.indexOfFirst { it.id == item.block.id }
                                        draggingGroupIds = if (startIdx >= 0) {
                                            blocksRef.subList(startIdx, blockGroupEnd(blocksRef, startIdx) + 1)
                                                .map { it.id }.toSet()
                                        } else {
                                            emptySet()
                                        }
                                        dragPointerY = startOffset.y
                                        dragGrabOffsetY = (startOffset.y - hit.offset).coerceIn(0f, hit.size.toFloat())
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    },
                                    onDrag = { change, dragAmount ->
                                        val activeId = draggingBlockId ?: return@detectDragGesturesAfterLongPress
                                        change.consume()
                                        dragPointerY = change.position.y

                                        // Авто-прокрутка возле верхнего / нижнего края
                                        val vh = listState.layoutInfo.viewportEndOffset.toFloat()
                                        val edge = with(density) { 64.dp.toPx() }
                                        autoScrollAmount = when {
                                            dragPointerY < edge -> -12f
                                            dragPointerY > vh - edge -> 12f
                                            else -> 0f
                                        }

                                        val currentList = blocksRef
                                        val curIndex = currentList.indexOfFirst { it.id == activeId }
                                        if (curIndex == -1) return@detectDragGesturesAfterLongPress
                                        val gEnd = blockGroupEnd(currentList, curIndex)
                                        val groupSize = gEnd - curIndex + 1

                                        val visible = listState.layoutInfo.visibleItemsInfo
                                        val targetIndex = when {
                                            dragAmount.y < 0f -> visible
                                                .filter { it.index < curIndex }
                                                .firstOrNull { dragPointerY < it.offset + it.size * 0.5f }
                                                ?.index
                                            dragAmount.y > 0f -> visible
                                                .filter { it.index > gEnd }
                                                .lastOrNull { dragPointerY > it.offset + it.size * 0.5f }
                                                ?.index
                                            else -> null
                                        }

                                        if (targetIndex != null && targetIndex != curIndex) {
                                            val insertAt = if (targetIndex > curIndex) targetIndex - groupSize + 1 else targetIndex
                                            val group = currentList.subList(curIndex, gEnd + 1).toList()
                                            val updated = currentList.toMutableList()
                                            repeat(groupSize) { updated.removeAt(curIndex) }
                                            updated.addAll(insertAt.coerceIn(0, updated.size), group)
                                            blocks = updated
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    },
                                    onDragEnd = {
                                        draggingGroupIds = emptySet()
                                        if (draggingBlockId != null) {
                                            persist(blocksRef)
                                        }
                                        draggingBlockId = null
                                        dragPointerY = 0f
                                        dragGrabOffsetY = 0f
                                        autoScrollAmount = 0f
                                    },
                                    onDragCancel = {
                                        draggingGroupIds = emptySet()
                                        draggingBlockId = null
                                        dragPointerY = 0f
                                        dragGrabOffsetY = 0f
                                        autoScrollAmount = 0f
                                    }
                                )
                            },
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 100.dp)
                    ) {
                        itemsIndexed(
                            items = layoutBlocks,
                            key = { _, item -> item.block.id }
                        ) { _, item ->
                            val isDragging = item.block.id == draggingBlockId
                            val inGroup = draggingGroupIds.contains(item.block.id)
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
                                            // Все блоки группы сдвигаются на одно и то же смещение, сохраняя взаимное расположение
                                            val headInfo = listState.layoutInfo.visibleItemsInfo
                                                .firstOrNull { it.key == draggingBlockId }
                                            if (headInfo != null) {
                                                translationY = (dragPointerY - dragGrabOffsetY) - headInfo.offset
                                            }
                                            if (isDragging) {
                                                scaleX = 1.03f
                                                scaleY = 1.03f
                                            }
                                        }
                                    }
                                    .drawBehind {
                                        if (item.indentLevel > 0 && !isDragging) {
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
                                    }
                                    .padding(start = indentDp)
                                    .clickable {
                                        if (draggingBlockId == null) {
                                            menuBlock = item.block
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
                                    showDragHandle = true,
                                    onParamClick = { paramDef ->
                                        if (draggingBlockId == null) {
                                            if (paramDef.type.usesMiniPicker()) {
                                                pickerTarget = item.block to paramDef
                                            } else {
                                                formulaTarget = item.block to paramDef
                                            }
                                        }
                                    }
                                )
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
            onSetFirst = { look ->
                val dir = objectDir ?: return@ObjectLooksTab
                scope.launch {
                    looks = withContext(Dispatchers.IO) { ObjectLookStorage.moveToFirst(dir, look.id) }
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

/**
 * Последний индекс блока вместе с его содержимым:
 * шапка — до следующей шапки; блок с концом («Повторить», «Если» и т.п.) — до своего «Конец» с учётом вложенности.
 */
private fun blockGroupEnd(list: List<ScriptBlock>, startIdx: Int): Int {
    if (startIdx !in list.indices) return startIdx
    val def = BrickCatalog.byId(list[startIdx].typeId) ?: return startIdx
    if (def.shape == BrickShape.HAT) {
        for (j in startIdx + 1 until list.size) {
            val d = BrickCatalog.byId(list[j].typeId)
            if (d != null && d.shape == BrickShape.HAT) return j - 1
        }
        return list.lastIndex
    }
    val closeId = def.autoCloseTypeId ?: return startIdx
    var depth = 0
    for (j in startIdx + 1 until list.size) {
        val tid = list[j].typeId
        if (tid == closeId) {
            if (depth == 0) return j
            depth--
        } else if (tid != "else_branch" && BrickCatalog.byId(tid)?.autoCloseTypeId == closeId) {
            depth++
        }
    }
    return list.lastIndex
}
