package com.most.youblock

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.most.youblock.common.R

private val DialogBg = Color(0xFF2C2C2C)
private val DialogCard = Color(0xFF383838)
private val DialogBorder = Color(0xFF4A4A4A)
private val DialogTextPrimary = Color(0xFFE4E6DE)
private val DialogTextSecondary = Color(0xFF8E928D)
private val DialogDanger = Color(0xFFE07A7A)

/** Полноэкранный выбор категории блоков Pocket Code (открывается по кнопке «+»). */
@Composable
fun BrickCategoryDialog(
    isEn: Boolean,
    is3d: Boolean = false,
    isGlobal: Boolean = false,
    onPickCategory: (BrickCategory) -> Unit,
    onDismiss: () -> Unit
) {
    val titleFont = FontFamily(Font(R.font.russo_one, FontWeight.Normal))
    val bodyFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(DialogBg)
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(DialogCard)
                        .border(1.dp, DialogBorder, CircleShape)
                        .clickable { onDismiss() }
                        .testTag("brick_categories_close"),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(18.dp)) {
                        val stroke = 2.dp.toPx()
                        val cap = StrokeCap.Round
                        drawLine(DialogTextPrimary, Offset(size.width, size.height / 2), Offset(size.width * 0.1f, size.height / 2), stroke, cap)
                        drawLine(DialogTextPrimary, Offset(size.width * 0.1f, size.height / 2), Offset(size.width * 0.4f, size.height * 0.12f), stroke, cap)
                        drawLine(DialogTextPrimary, Offset(size.width * 0.1f, size.height / 2), Offset(size.width * 0.4f, size.height * 0.88f), stroke, cap)
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = LanguageManager.get("scripts_categories_title"),
                    color = DialogTextPrimary,
                    fontSize = 22.sp,
                    fontFamily = titleFont,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                for (cat in BrickCategory.entries) {
                    val accent = Color(cat.colorHex)
                    val count = BrickCatalog.countByCategory(cat, is3d, isGlobal)
                    val catDesc = if (cat == BrickCategory.MOTION && is3d) {
                        if (isEn) "3D position X/Y/Z, glide, rotation" else "Позиция X/Y/Z, скольжение и поворот"
                    } else {
                        cat.desc(isEn)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 74.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(DialogCard)
                            .border(1.dp, DialogBorder, RoundedCornerShape(16.dp))
                            .clickable { onPickCategory(cat) }
                            .testTag("brick_category_${cat.id}")
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .background(accent)
                                .border(1.dp, Color(cat.borderHex), RoundedCornerShape(13.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            CategorySymbolIcon(
                                category = cat,
                                color = Color.White,
                                modifier = Modifier.size(26.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = cat.title(isEn),
                                color = DialogTextPrimary,
                                fontSize = 18.sp,
                                fontFamily = titleFont,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = catDesc,
                                color = DialogTextSecondary,
                                fontSize = 13.sp,
                                fontFamily = bodyFont,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(DialogBg)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = count.toString(),
                                color = DialogTextPrimary,
                                fontSize = 13.sp,
                                fontFamily = bodyFont
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

/** Полноэкранный выбор конкретного блока внутри выбранной категории Pocket Code. */
@Composable
fun BrickPickerDialog(
    category: BrickCategory,
    isEn: Boolean,
    is3d: Boolean = false,
    isGlobal: Boolean = false,
    onPickBrick: (BrickTypeDef) -> Unit,
    onBackToCategories: () -> Unit,
    onDismiss: () -> Unit
) {
    val titleFont = FontFamily(Font(R.font.russo_one, FontWeight.Normal))
    val bodyFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))
    val bricks = remember(category, is3d, isGlobal) { BrickCatalog.byCategory(category, is3d, isGlobal) }
    val subcategories = remember(category) {
        BrickSubcategory.entries.filter { it.category == category }
    }
    val showSubcategories = subcategories.isNotEmpty()
    var selectedSub by remember(category) { mutableStateOf<BrickSubcategory?>(null) }
    val filteredBricks = remember(bricks, selectedSub) {
        val sub = selectedSub
        if (sub == null) bricks else bricks.filter { it.subcategory == sub }
    }

    Dialog(
        onDismissRequest = onBackToCategories,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(DialogBg)
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(DialogCard)
                        .border(1.dp, DialogBorder, CircleShape)
                        .clickable { onBackToCategories() }
                        .testTag("brick_picker_back"),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(18.dp)) {
                        val stroke = 2.dp.toPx()
                        val cap = StrokeCap.Round
                        drawLine(DialogTextPrimary, Offset(size.width, size.height / 2), Offset(size.width * 0.1f, size.height / 2), stroke, cap)
                        drawLine(DialogTextPrimary, Offset(size.width * 0.1f, size.height / 2), Offset(size.width * 0.4f, size.height * 0.12f), stroke, cap)
                        drawLine(DialogTextPrimary, Offset(size.width * 0.1f, size.height / 2), Offset(size.width * 0.4f, size.height * 0.88f), stroke, cap)
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(Color(category.colorHex))
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = category.title(isEn),
                    color = DialogTextPrimary,
                    fontSize = 22.sp,
                    fontFamily = titleFont,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("brick_picker_close")
                ) {
                    Text(
                        text = LanguageManager.get("close"),
                        color = DialogTextSecondary,
                        fontFamily = bodyFont
                    )
                }
            }

            if (showSubcategories) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val allLabel = if (isEn) "All" else "Все"
                    SubcategoryChip(
                        label = allLabel,
                        accent = Color(category.colorHex),
                        selected = selectedSub == null,
                        bodyFont = bodyFont,
                        onClick = { selectedSub = null },
                        modifier = Modifier.testTag("brick_sub_all")
                    )
                    for (sub in subcategories) {
                        SubcategoryChip(
                            label = sub.title(isEn),
                            accent = Color(sub.colorHex),
                            selected = selectedSub == sub,
                            bodyFont = bodyFont,
                            onClick = { selectedSub = sub },
                            modifier = Modifier.testTag("brick_sub_${sub.id}")
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (showSubcategories && selectedSub == null) {
                    for (sub in subcategories) {
                        val group = bricks.filter { it.subcategory == sub }
                        if (group.isEmpty()) continue
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(Color(sub.colorHex))
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = sub.title(isEn),
                                color = DialogTextPrimary,
                                fontSize = 15.sp,
                                fontFamily = titleFont
                            )
                        }
                        for (def in group) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .clickable { onPickBrick(def) }
                                    .testTag("brick_pick_${def.typeId}")
                            ) {
                                PocketBrickView(
                                    def = def,
                                    params = def.defaultParams(),
                                    isEn = isEn,
                                    compact = false
                                )
                            }
                        }
                    }
                } else {
                    for (def in filteredBricks) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .clickable { onPickBrick(def) }
                                .testTag("brick_pick_${def.typeId}")
                        ) {
                            PocketBrickView(
                                def = def,
                                params = def.defaultParams(),
                                isEn = isEn,
                                compact = false
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun SubcategoryChip(
    label: String,
    accent: Color,
    selected: Boolean,
    bodyFont: FontFamily,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) accent else DialogCard)
            .border(1.dp, if (selected) accent else DialogBorder, RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else DialogTextPrimary,
            fontSize = 13.sp,
            fontFamily = bodyFont,
            maxLines = 1
        )
    }
}

/** Меню действий при нажатии на блок: заморозка, формулы/параметры, копирование, удаление. */
@Composable
fun BrickActionMenuDialog(
    block: ScriptBlock,
    def: BrickTypeDef,
    isEn: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    allowFreeze: Boolean = true,
    allowDuplicate: Boolean = true,
    allowDelete: Boolean = true,
    structuralHint: String? = null,
    elseToggleLabel: String? = null,
    onToggleElse: (() -> Unit)? = null,
    onEditVarStyle: (() -> Unit)? = null,
    styleActionLabel: String? = null,
    onToggleFreeze: () -> Unit,
    onEditParams: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDismiss: () -> Unit
) {
    val titleFont = FontFamily(Font(R.font.russo_one, FontWeight.Normal))
    val bodyFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(20.dp),
            color = DialogBg,
            border = androidx.compose.foundation.BorderStroke(1.dp, DialogBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Превью выбранного блока
                PocketBrickView(
                    def = def,
                    params = block.params,
                    isEn = isEn,
                    compact = true,
                    isFrozen = block.frozen
                )

                if (!structuralHint.isNullOrBlank()) {
                    Text(
                        text = structuralHint,
                        color = DialogTextSecondary,
                        fontSize = 13.sp,
                        fontFamily = bodyFont
                    )
                }

                // Основные действия: Формулы/параметры, Иначе (для Если), Заморозить, Копировать, Удалить
                if (def.params.isNotEmpty()) {
                    MenuActionRow(
                        label = LanguageManager.get("scripts_edit_formula"),
                        accent = Color(BrickCategory.MOTION.colorHex),
                        onClick = onEditParams,
                        modifier = Modifier.testTag("brick_menu_edit")
                    ) {
                        Text("f(x)", color = Color.White, fontSize = 11.sp, fontFamily = titleFont)
                    }
                }

                if (onEditVarStyle != null) {
                    MenuActionRow(
                        label = styleActionLabel ?: if (isEn) "Variable style" else "Стиль переменной",
                        accent = Color(BrickCategory.DATA.colorHex),
                        onClick = onEditVarStyle,
                        modifier = Modifier.testTag("brick_menu_var_style")
                    ) {
                        Text("tT", color = Color.White, fontSize = 13.sp, fontFamily = titleFont)
                    }
                }

                if (elseToggleLabel != null && onToggleElse != null) {
                    MenuActionRow(
                        label = elseToggleLabel,
                        accent = Color(BrickCategory.CONTROL.colorHex),
                        onClick = onToggleElse,
                        modifier = Modifier.testTag("brick_menu_toggle_else")
                    ) {
                        Text("⇄", color = Color.White, fontSize = 15.sp, fontFamily = titleFont)
                    }
                }

                if (allowFreeze) {
                    MenuActionRow(
                        label = LanguageManager.get(if (block.frozen) "scripts_unfreeze" else "scripts_freeze"),
                        accent = Color(0xFF5D6166),
                        onClick = onToggleFreeze,
                        modifier = Modifier.testTag("brick_menu_freeze")
                    ) {
                        SnowflakeIcon(color = Color.White, modifier = Modifier.size(16.dp))
                    }
                }

                if (allowDuplicate) {
                    MenuActionRow(
                        label = LanguageManager.get("action_copy"),
                        accent = Color(BrickCategory.LOOKS.colorHex),
                        onClick = onDuplicate,
                        modifier = Modifier.testTag("brick_menu_copy")
                    ) {
                        Text("+", color = Color.White, fontSize = 18.sp, fontFamily = titleFont)
                    }
                }

                if (allowDelete) {
                    MenuActionRow(
                        label = LanguageManager.get("action_delete"),
                        accent = Color(0xFFB54848),
                        danger = true,
                        onClick = onDelete,
                        modifier = Modifier.testTag("brick_menu_delete")
                    ) {
                        Canvas(modifier = Modifier.size(14.dp)) {
                            val s = 2.dp.toPx()
                            drawLine(Color.White, Offset(2f, 2f), Offset(size.width - 2f, size.height - 2f), s, StrokeCap.Round)
                            drawLine(Color.White, Offset(size.width - 2f, 2f), Offset(2f, size.height - 2f), s, StrokeCap.Round)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SmallActionButton(
                        label = LanguageManager.get("scripts_move_up"),
                        enabled = canMoveUp,
                        onClick = onMoveUp,
                        modifier = Modifier.weight(1f).testTag("brick_menu_up")
                    )
                    SmallActionButton(
                        label = LanguageManager.get("scripts_move_down"),
                        enabled = canMoveDown,
                        onClick = onMoveDown,
                        modifier = Modifier.weight(1f).testTag("brick_menu_down")
                    )
                }

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End).testTag("brick_menu_close")
                ) {
                    Text(LanguageManager.get("close"), color = DialogTextSecondary, fontFamily = bodyFont)
                }
            }
        }
    }
}

@Composable
private fun MenuActionRow(
    label: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    danger: Boolean = false,
    iconContent: @Composable () -> Unit
) {
    val bodyFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(DialogCard)
            .border(1.dp, if (danger) DialogDanger.copy(alpha = 0.55f) else DialogBorder, RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(accent),
            contentAlignment = Alignment.Center
        ) {
            iconContent()
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            color = if (danger) DialogDanger else DialogTextPrimary,
            fontSize = 15.sp,
            fontFamily = bodyFont,
            modifier = Modifier.weight(1f)
        )
    }
}

/** Диалог редактирования параметров с мини-меню выбора (звуки, переменные, шрифты, образы, сцены) и редактором формул. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BrickEditDialog(
    block: ScriptBlock,
    def: BrickTypeDef,
    isEn: Boolean,
    pickerData: ScriptPickerData,
    onSave: (Map<String, String>) -> Unit,
    onDismiss: () -> Unit
) {
    val titleFont = FontFamily(Font(R.font.russo_one, FontWeight.Normal))
    val bodyFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))
    val draft = remember(block.id) {
        mutableStateMapOf<String, String>().apply {
            putAll(block.params)
            for (p in def.params) {
                if (!containsKey(p.key)) put(p.key, block.valueOf(p.key))
            }
        }
    }
    var formulaParam by remember { mutableStateOf<BrickParamDef?>(null) }
    var pickerParam by remember { mutableStateOf<BrickParamDef?>(null) }
    var showVarStyle by remember { mutableStateOf(false) }

    if (showVarStyle) {
        val isTextStyle = def.typeId == "show_text"
        VariableStyleDialog(
            isEn = isEn,
            initialSample = if (isTextStyle) {
                if (isEn) "Sample text" else "Пример текста"
            } else {
                draft["name"]?.takeIf { it.isNotBlank() } ?: "555"
            },
            initialSize = draft["size"]?.toIntOrNull() ?: 28,
            initialAlign = draft["align"] ?: "center",
            initialColorHex = draft["color"] ?: "#E4E6DE",
            initialOpacity = draft["alpha"]?.toIntOrNull() ?: 100,
            dialogTitle = if (isTextStyle) {
                if (isEn) "Text style" else "Стиль текста"
            } else {
                null
            },
            onConfirm = { sizePx, alignVal, colorHexVal, opacityPct ->
                draft["size"] = sizePx.toString()
                draft["align"] = alignVal
                draft["color"] = colorHexVal
                draft["alpha"] = opacityPct.toString()
                showVarStyle = false
            },
            onDismiss = { showVarStyle = false }
        )
    }

    pickerParam?.let { p ->
        ParamPickerDialog(
            paramDef = p,
            currentValue = draft[p.key].orEmpty(),
            isEn = isEn,
            pickerData = pickerData,
            onPick = { value ->
                draft[p.key] = value
                pickerParam = null
            },
            onOpenFormula = if (p.type != BrickParamType.CHOICE) {
                {
                    pickerParam = null
                    formulaParam = p
                }
            } else {
                null
            },
            onDismiss = { pickerParam = null }
        )
    }

    formulaParam?.let { p ->
        FormulaEditorDialog(
            title = p.label(isEn),
            initialValue = draft[p.key].orEmpty(),
            isEn = isEn,
            variables = pickerData.variables,
            choices = p.choices(isEn),
            previewBlock = block.copy(params = draft.toMap()),
            previewDef = def,
            previewParamKey = p.key,
            onConfirm = { value ->
                draft[p.key] = value
                formulaParam = null
            },
            onDismiss = { formulaParam = null }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DialogCard,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(if (block.frozen) Color(0xFF5D6166) else Color(def.category.colorHex))
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = def.category.title(isEn),
                    color = DialogTextPrimary,
                    fontSize = 18.sp,
                    fontFamily = titleFont
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PocketBrickView(
                    def = def,
                    params = draft,
                    isEn = isEn,
                    compact = true,
                    isFrozen = block.frozen,
                    onParamClick = { param ->
                        if (param.type.usesMiniPicker()) {
                            pickerParam = param
                        } else {
                            formulaParam = param
                        }
                    }
                )

                if (def.params.isNotEmpty()) {
                    for (param in def.params) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = param.label(isEn),
                                color = DialogTextSecondary,
                                fontSize = 13.sp,
                                fontFamily = bodyFont
                            )
                            if (param.type.usesMiniPicker()) {
                                val currentVal = draft[param.key].orEmpty()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(DialogBg)
                                        .border(1.dp, DialogBorder, RoundedCornerShape(10.dp))
                                        .clickable { pickerParam = param }
                                        .padding(horizontal = 14.dp, vertical = 12.dp)
                                        .testTag("brick_picker_row_${param.key}"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = currentVal.ifBlank { "—" },
                                        color = DialogTextPrimary,
                                        fontSize = 14.sp,
                                        fontFamily = bodyFont,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "▾",
                                        color = DialogTextSecondary,
                                        fontSize = 16.sp,
                                        fontFamily = bodyFont
                                    )
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = draft[param.key].orEmpty(),
                                        onValueChange = { draft[param.key] = it },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Text
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("brick_param_${param.key}"),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedTextColor = DialogTextPrimary,
                                            unfocusedTextColor = DialogTextPrimary,
                                            focusedBorderColor = DialogTextPrimary,
                                            unfocusedBorderColor = DialogBorder,
                                            cursorColor = DialogTextPrimary
                                        )
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(52.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(BrickCategory.MOTION.colorHex))
                                            .clickable { formulaParam = param }
                                            .testTag("brick_formula_btn_${param.key}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("f(x)", color = Color.White, fontSize = 13.sp, fontFamily = titleFont)
                                    }
                                }
                            }
                        }
                    }
                    if (def.typeId == "set_var_color" || def.typeId == "set_text_color") {
                        val swatches = listOf(
                            "#FFFFFF", "#141414", "#FF4A4A", "#38C76A",
                            "#3B82F6", "#FACC15", "#FB923C", "#C084FC",
                            "#F472B6", "#22D3EE", "#9CA3AF"
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            for (hex in swatches) {
                                val swatchColor = try {
                                    Color(android.graphics.Color.parseColor(hex))
                                } catch (_: Throwable) {
                                    Color.White
                                }
                                val selected = draft["color"]?.trim().equals(hex, ignoreCase = true)
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable { draft["color"] = hex }
                                        .testTag("brick_color_swatch_${hex.removePrefix("#")}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(swatchColor)
                                            .border(
                                                width = if (selected) 2.5.dp else 1.dp,
                                                color = if (selected) Color.White else DialogBorder,
                                                shape = CircleShape
                                            )
                                    )
                                }
                            }
                        }
                    }
                    if (def.typeId == "show_var" || def.typeId == "show_text") {
                        val isTextStyle = def.typeId == "show_text"
                        MenuActionRow(
                            label = if (isTextStyle) {
                                if (isEn) "Text style" else "Стиль текста"
                            } else {
                                if (isEn) "Variable style" else "Стиль переменной"
                            },
                            accent = Color(BrickCategory.DATA.colorHex),
                            onClick = { showVarStyle = true },
                            modifier = Modifier.testTag("brick_edit_var_style")
                        ) {
                            Text("tT", color = Color.White, fontSize = 13.sp, fontFamily = titleFont)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(draft.toMap()) },
                modifier = Modifier.testTag("brick_save")
            ) {
                Text(LanguageManager.get("save"), color = DialogTextPrimary, fontFamily = bodyFont)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("brick_cancel")
            ) {
                Text(LanguageManager.get("cancel"), color = DialogTextSecondary, fontFamily = bodyFont)
            }
        }
    )
}

@Composable
private fun SmallActionButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    danger: Boolean = false
) {
    val bodyFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))
    val textColor = when {
        !enabled -> DialogTextSecondary.copy(alpha = 0.45f)
        danger -> DialogDanger
        else -> DialogTextPrimary
    }
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(DialogBg)
            .border(1.dp, if (danger && enabled) DialogDanger.copy(alpha = 0.55f) else DialogBorder, RoundedCornerShape(10.dp))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 10.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 13.sp,
            fontFamily = bodyFont,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
