package com.most.youblock

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.most.youblock.common.R

/** Формирует векторный контур блока в стиле Pocket Code (паз сверху, выступ снизу, арка для шапки). */
private fun buildBrickPath(
    width: Float,
    height: Float,
    shape: BrickShape,
    radius: Float,
    tabDepth: Float,
    tabStartX: Float,
    tabWidth: Float,
    tabSlant: Float,
    hatBumpHeight: Float,
    bottomTabOffsetX: Float
): Path {
    val topY = if (shape == BrickShape.HAT) hatBumpHeight else 0f
    val bottomY = height - tabDepth
    val safeRadius = radius.coerceAtMost((bottomY - topY) * 0.42f).coerceAtLeast(2f)

    val topNotchX = tabStartX.coerceIn(safeRadius + 6f, (width - tabWidth - safeRadius - 6f).coerceAtLeast(safeRadius + 6f))
    val botTabX = (tabStartX + bottomTabOffsetX).coerceIn(
        safeRadius + 6f,
        (width - tabWidth - safeRadius - 6f).coerceAtLeast(safeRadius + 6f)
    )

    return Path().apply {
        if (shape == BrickShape.HAT) {
            val archEnd = (width * 0.56f).coerceIn(safeRadius + 40f, (width - safeRadius * 2f).coerceAtLeast(safeRadius + 40f))
            moveTo(0f, topY + safeRadius)
            cubicTo(
                0f, topY - hatBumpHeight * 0.9f,
                archEnd * 0.72f, topY - hatBumpHeight * 1.15f,
                archEnd, topY
            )
            lineTo(width - safeRadius, topY)
            quadraticTo(width, topY, width, topY + safeRadius)
        } else {
            // Верхний левый угол
            moveTo(0f, topY + safeRadius)
            quadraticTo(0f, topY, safeRadius, topY)
            // Верхний паз (выемка под выступ предыдущего блока)
            lineTo(topNotchX, topY)
            lineTo(topNotchX + tabSlant, topY + tabDepth)
            lineTo(topNotchX + tabWidth - tabSlant, topY + tabDepth)
            lineTo(topNotchX + tabWidth, topY)
            // Верхний правый угол
            lineTo(width - safeRadius, topY)
            quadraticTo(width, topY, width, topY + safeRadius)
        }

        // Правая грань -> нижний правый угол
        lineTo(width, bottomY - safeRadius)
        quadraticTo(width, bottomY, width - safeRadius, bottomY)

        // Нижний выступ-замок (у всех, включая конец цикла/условия, чтобы можно было продолжить стек)
        lineTo(botTabX + tabWidth, bottomY)
        lineTo(botTabX + tabWidth - tabSlant, bottomY + tabDepth)
        lineTo(botTabX + tabSlant, bottomY + tabDepth)
        lineTo(botTabX, bottomY)

        // Нижний левый угол
        lineTo(safeRadius, bottomY)
        quadraticTo(0f, bottomY, 0f, bottomY - safeRadius)
        close()
    }
}

/** Отрисовка одного блока-пазла в стиле Pocket Code. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PocketBrickView(
    def: BrickTypeDef,
    params: Map<String, String>,
    isEn: Boolean,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    isDragging: Boolean = false,
    isFrozen: Boolean = false,
    showDragHandle: Boolean = false,
    isCollapsed: Boolean = false,
    hiddenCount: Int = 0,
    showCollapseArrow: Boolean = false,
    onParamClick: ((BrickParamDef) -> Unit)? = null
) {
    val bodyFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))
    val isDeadStructural = def.shape == BrickShape.CAP_END || def.shape == BrickShape.MID_BRANCH
    val effectiveDragging = isDragging && !isDeadStructural
    val effectiveDragHandle = showDragHandle && !isDeadStructural
    val effectiveParamClick = if (isDeadStructural) null else onParamClick
    val baseColor = when {
        isFrozen -> Color(0xFF5D6166)
        isDeadStructural -> Color(def.category.colorHex).copy(alpha = 0.86f)
        else -> Color(def.category.colorHex)
    }
    val borderColor = when {
        effectiveDragging -> Color(0xFFE4E6DE)
        isFrozen -> Color(0xFF45494E)
        isDeadStructural -> Color(def.category.borderHex).copy(alpha = 0.8f)
        else -> Color(def.category.borderHex)
    }
    val textColor = when {
        isFrozen -> Color(0xFFD0D4DA)
        isDeadStructural -> Color.White.copy(alpha = 0.86f)
        else -> Color.White
    }
    val topHighlight = Color.White.copy(alpha = if (effectiveDragging) 0.24f else if (isFrozen) 0.08f else 0.14f)

    val cornerDp: Dp = if (compact) 7.dp else 9.dp
    val tabDepthDp: Dp = if (compact) 5.dp else 6.dp
    val hatHeightDp: Dp = if (def.shape == BrickShape.HAT) (if (compact) 11.dp else 14.dp) else 0.dp
    val topPaddingDp: Dp = if (def.shape == BrickShape.HAT) (hatHeightDp + if (compact) 7.dp else 9.dp) else (if (compact) 11.dp else 13.dp)
    val bottomPaddingDp: Dp = tabDepthDp + if (compact) 7.dp else 9.dp
    val bottomTabShiftDp: Dp = when (def.shape) {
        BrickShape.CAP_START, BrickShape.MID_BRANCH -> 16.dp
        else -> 0.dp
    }

    val segments = def.segments(isEn)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                if (size.width < 2f || size.height < 2f) return@drawBehind
                val radiusPx = cornerDp.toPx()
                val tabDepthPx = tabDepthDp.toPx()
                val tabStartPx = (if (compact) 20.dp else 24.dp).toPx()
                val tabWidthPx = (if (compact) 26.dp else 32.dp).toPx()
                val tabSlantPx = (if (compact) 4.dp else 5.dp).toPx()
                val hatPx = hatHeightDp.toPx()
                val shiftPx = bottomTabShiftDp.toPx()

                val path = buildBrickPath(
                    width = size.width,
                    height = size.height,
                    shape = def.shape,
                    radius = radiusPx,
                    tabDepth = tabDepthPx,
                    tabStartX = tabStartPx,
                    tabWidth = tabWidthPx,
                    tabSlant = tabSlantPx,
                    hatBumpHeight = hatPx,
                    bottomTabOffsetX = shiftPx
                )

                drawPath(path = path, color = baseColor)
                if (!isDeadStructural) {
                    // Лёгкая объёмная заливка (сверху чуть светлее, как в Pocket Code)
                    val gradient = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (effectiveDragging) 0.16f else 0.08f),
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.14f)
                        )
                    )
                    drawPath(path = path, brush = gradient)
                } else {
                    drawPath(path = path, color = Color.Black.copy(alpha = 0.08f))
                }
                drawPath(
                    path = path,
                    color = borderColor,
                    style = Stroke(
                        width = if (effectiveDragging) 2.2.dp.toPx() else 1.25.dp.toPx(),
                        join = StrokeJoin.Round
                    )
                )

                // Декоративный блик только у интерактивных блоков (у конца цикла/условия бликов нет)
                if (!isDeadStructural) {
                    val shineY = (if (def.shape == BrickShape.HAT) hatPx else 0f) + 1.5.dp.toPx()
                    drawLine(
                        color = topHighlight,
                        start = Offset(radiusPx, shineY),
                        end = Offset((size.width - radiusPx).coerceAtLeast(radiusPx), shineY),
                        strokeWidth = 1.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
            .padding(
                start = if (compact) 12.dp else 14.dp,
                end = if (compact) 10.dp else 12.dp,
                top = topPaddingDp,
                bottom = bottomPaddingDp
            )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!compact) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .background(Color.Black.copy(alpha = if (isFrozen) 0.24f else 0.18f), RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (isFrozen) {
                        SnowflakeIcon(
                            color = Color(0xFFB7C4D1),
                            modifier = Modifier.size(13.dp)
                        )
                    } else {
                        CategorySymbolIcon(
                            category = def.category,
                            color = Color.White.copy(alpha = 0.94f),
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
            }

            FlowRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                for (seg in segments) {
                    when (seg) {
                        is BrickSegment.Label -> {
                            Text(
                                text = seg.text.trim(),
                                color = textColor,
                                fontSize = if (compact) 13.sp else 14.sp,
                                fontFamily = bodyFont,
                                lineHeight = if (compact) 16.sp else 18.sp
                            )
                        }
                        is BrickSegment.Param -> {
                            val paramDef = def.paramDef(seg.key)
                            val value = params[seg.key]?.ifBlank { paramDef?.defaultValue ?: "" }
                                ?: paramDef?.defaultValue.orEmpty()
                            Box(
                                modifier = Modifier
                                    .background(
                                        color = if (isFrozen) Color.Black.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.28f),
                                        shape = RoundedCornerShape(6.dp)
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (isFrozen) Color.White.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.35f),
                                        shape = RoundedCornerShape(6.dp)
                                    )
                                    .let { base ->
                                        if (effectiveParamClick != null && paramDef != null) {
                                            base.clickable { effectiveParamClick(paramDef) }
                                        } else {
                                            base
                                        }
                                    }
                                    .padding(horizontal = if (compact) 6.dp else 8.dp, vertical = 2.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = value.ifBlank { "…" },
                                    color = if (isFrozen) Color(0xFFCDD2D8) else Color(0xFFFFF8E8),
                                    fontSize = if (compact) 12.sp else 13.sp,
                                    fontFamily = bodyFont,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            if (showCollapseArrow && !compact) {
                Spacer(modifier = Modifier.width(6.dp))
                if (isCollapsed && hiddenCount > 0) {
                    Box(
                        modifier = Modifier
                            .background(Color.Black.copy(alpha = 0.28f), RoundedCornerShape(8.dp))
                            .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 6.dp, vertical = 1.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = hiddenCount.toString(),
                            color = Color.White.copy(alpha = 0.92f),
                            fontSize = 11.sp,
                            fontFamily = bodyFont
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                }
                Box(
                    modifier = Modifier.size(width = 24.dp, height = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(12.dp)) {
                        val p = if (isCollapsed) {
                            Path().apply {
                                moveTo(size.width * 0.3f, size.height * 0.14f)
                                lineTo(size.width * 0.78f, size.height * 0.5f)
                                lineTo(size.width * 0.3f, size.height * 0.86f)
                            }
                        } else {
                            Path().apply {
                                moveTo(size.width * 0.14f, size.height * 0.3f)
                                lineTo(size.width * 0.5f, size.height * 0.78f)
                                lineTo(size.width * 0.86f, size.height * 0.3f)
                            }
                        }
                        drawPath(
                            path = p,
                            color = Color.White.copy(alpha = 0.9f),
                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }
                }
            }

            if (effectiveDragHandle && !compact) {
                Spacer(modifier = Modifier.width(6.dp))
                Canvas(modifier = Modifier.size(width = 12.dp, height = 16.dp)) {
                    val c = Color.White.copy(alpha = 0.55f)
                    val dotR = 1.5.dp.toPx()
                    val cols = listOf(size.width * 0.25f, size.width * 0.75f)
                    val rows = listOf(size.height * 0.2f, size.height * 0.5f, size.height * 0.8f)
                    for (ry in rows) {
                        for (cx in cols) {
                            drawCircle(color = c, radius = dotR, center = Offset(cx, ry))
                        }
                    }
                }
            }
        }
    }
}

/** Компактные векторные значки для 6 категорий блоков Pocket Code. */
@Composable
fun CategorySymbolIcon(
    category: BrickCategory,
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = (minOf(w, h) * 0.13f).coerceAtLeast(1.6f)
        when (category) {
            BrickCategory.EVENT -> {
                // Молния (запуск/событие)
                val bolt = Path().apply {
                    moveTo(w * 0.58f, h * 0.08f)
                    lineTo(w * 0.20f, h * 0.54f)
                    lineTo(w * 0.48f, h * 0.54f)
                    lineTo(w * 0.40f, h * 0.92f)
                    lineTo(w * 0.80f, h * 0.44f)
                    lineTo(w * 0.52f, h * 0.44f)
                    close()
                }
                drawPath(bolt, color)
            }
            BrickCategory.CONTROL -> {
                // Круглая стрелка цикла
                drawArc(
                    color = color,
                    startAngle = 20f,
                    sweepAngle = 290f,
                    useCenter = false,
                    topLeft = Offset(w * 0.14f, h * 0.14f),
                    size = Size(w * 0.72f, h * 0.72f),
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
                val tip = Path().apply {
                    moveTo(w * 0.58f, h * 0.06f)
                    lineTo(w * 0.84f, h * 0.26f)
                    lineTo(w * 0.56f, h * 0.34f)
                    close()
                }
                drawPath(tip, color)
            }
            BrickCategory.MOTION -> {
                // Стрелка вправо (движение)
                drawLine(color, Offset(w * 0.14f, h * 0.5f), Offset(w * 0.82f, h * 0.5f), stroke, StrokeCap.Round)
                drawLine(color, Offset(w * 0.54f, h * 0.22f), Offset(w * 0.84f, h * 0.5f), stroke, StrokeCap.Round)
                drawLine(color, Offset(w * 0.54f, h * 0.78f), Offset(w * 0.84f, h * 0.5f), stroke, StrokeCap.Round)
            }
            BrickCategory.LOOKS -> {
                // Глаз (образ / видимость)
                val eye = Path().apply {
                    moveTo(w * 0.08f, h * 0.5f)
                    quadraticTo(w * 0.5f, h * 0.10f, w * 0.92f, h * 0.5f)
                    quadraticTo(w * 0.5f, h * 0.90f, w * 0.08f, h * 0.5f)
                    close()
                }
                drawPath(eye, color, style = Stroke(width = stroke, join = StrokeJoin.Round))
                drawCircle(color = color, radius = minOf(w, h) * 0.16f, center = Offset(w * 0.5f, h * 0.5f))
            }
            BrickCategory.SOUND -> {
                // Динамик со звуковой дугой
                val speaker = Path().apply {
                    moveTo(w * 0.14f, h * 0.38f)
                    lineTo(w * 0.34f, h * 0.38f)
                    lineTo(w * 0.56f, h * 0.18f)
                    lineTo(w * 0.56f, h * 0.82f)
                    lineTo(w * 0.34f, h * 0.62f)
                    lineTo(w * 0.14f, h * 0.62f)
                    close()
                }
                drawPath(speaker, color)
                drawArc(
                    color = color,
                    startAngle = -45f,
                    sweepAngle = 90f,
                    useCenter = false,
                    topLeft = Offset(w * 0.42f, h * 0.24f),
                    size = Size(w * 0.46f, h * 0.52f),
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
            BrickCategory.DATA -> {
                // Контейнер переменной
                drawRoundRect(
                    color = color,
                    topLeft = Offset(w * 0.14f, h * 0.20f),
                    size = Size(w * 0.72f, h * 0.60f),
                    cornerRadius = CornerRadius(w * 0.18f, w * 0.18f),
                    style = Stroke(width = stroke)
                )
                drawLine(color, Offset(w * 0.30f, h * 0.43f), Offset(w * 0.70f, h * 0.43f), stroke, StrokeCap.Round)
                drawLine(color, Offset(w * 0.30f, h * 0.61f), Offset(w * 0.56f, h * 0.61f), stroke, StrokeCap.Round)
            }
            BrickCategory.THREE_D -> {
                // Изометрический куб (3D и камера)
                val cube = Path().apply {
                    moveTo(w * 0.50f, h * 0.10f)
                    lineTo(w * 0.86f, h * 0.30f)
                    lineTo(w * 0.86f, h * 0.70f)
                    lineTo(w * 0.50f, h * 0.90f)
                    lineTo(w * 0.14f, h * 0.70f)
                    lineTo(w * 0.14f, h * 0.30f)
                    close()
                }
                drawPath(cube, color, style = Stroke(width = stroke, join = StrokeJoin.Round))
                drawLine(color, Offset(w * 0.14f, h * 0.30f), Offset(w * 0.50f, h * 0.50f), stroke, StrokeCap.Round)
                drawLine(color, Offset(w * 0.86f, h * 0.30f), Offset(w * 0.50f, h * 0.50f), stroke, StrokeCap.Round)
                drawLine(color, Offset(w * 0.50f, h * 0.50f), Offset(w * 0.50f, h * 0.90f), stroke, StrokeCap.Round)
            }
            BrickCategory.TEXT_FIELDS -> {
                // Поле ввода с текстовым курсором
                drawRoundRect(
                    color = color,
                    topLeft = Offset(w * 0.10f, h * 0.25f),
                    size = Size(w * 0.80f, h * 0.50f),
                    cornerRadius = CornerRadius(w * 0.14f, w * 0.14f),
                    style = Stroke(width = stroke)
                )
                drawLine(color, Offset(w * 0.32f, h * 0.36f), Offset(w * 0.32f, h * 0.64f), stroke, StrokeCap.Round)
                drawLine(color, Offset(w * 0.48f, h * 0.50f), Offset(w * 0.74f, h * 0.50f), stroke, StrokeCap.Round)
            }
            BrickCategory.JOYSTICK -> {
                // Джойстик (круг + стик)
                drawCircle(
                    color = color,
                    radius = minOf(w, h) * 0.36f,
                    center = Offset(w * 0.5f, h * 0.5f),
                    style = Stroke(width = stroke)
                )
                drawCircle(
                    color = color,
                    radius = minOf(w, h) * 0.16f,
                    center = Offset(w * 0.56f, h * 0.44f)
                )
            }
            BrickCategory.VIDEO -> {
                // Прямоугольник плеера с треугольником Play
                drawRoundRect(
                    color = color,
                    topLeft = Offset(w * 0.12f, h * 0.22f),
                    size = Size(w * 0.76f, h * 0.56f),
                    cornerRadius = CornerRadius(w * 0.14f, w * 0.14f),
                    style = Stroke(width = stroke)
                )
                val tri = Path().apply {
                    moveTo(w * 0.42f, h * 0.36f)
                    lineTo(w * 0.68f, h * 0.50f)
                    lineTo(w * 0.42f, h * 0.64f)
                    close()
                }
                drawPath(tri, color)
            }
            BrickCategory.PHYSICS -> {
                // Мяч с дугой траектории / падения
                drawCircle(
                    color = color,
                    radius = minOf(w, h) * 0.18f,
                    center = Offset(w * 0.50f, h * 0.32f)
                )
                drawLine(color, Offset(w * 0.50f, h * 0.54f), Offset(w * 0.50f, h * 0.80f), stroke, StrokeCap.Round)
                drawLine(color, Offset(w * 0.34f, h * 0.66f), Offset(w * 0.50f, h * 0.84f), stroke, StrokeCap.Round)
                drawLine(color, Offset(w * 0.66f, h * 0.66f), Offset(w * 0.50f, h * 0.84f), stroke, StrokeCap.Round)
            }
            BrickCategory.LIGHT -> {
                // Лампочка с лучами света
                drawCircle(
                    color = color,
                    radius = minOf(w, h) * 0.22f,
                    center = Offset(w * 0.50f, h * 0.42f),
                    style = Stroke(width = stroke)
                )
                drawLine(color, Offset(w * 0.38f, h * 0.72f), Offset(w * 0.62f, h * 0.72f), stroke, StrokeCap.Round)
                drawLine(color, Offset(w * 0.42f, h * 0.84f), Offset(w * 0.58f, h * 0.84f), stroke, StrokeCap.Round)
                drawLine(color, Offset(w * 0.50f, h * 0.08f), Offset(w * 0.50f, h * 0.15f), stroke, StrokeCap.Round)
                drawLine(color, Offset(w * 0.14f, h * 0.42f), Offset(w * 0.22f, h * 0.42f), stroke, StrokeCap.Round)
                drawLine(color, Offset(w * 0.78f, h * 0.42f), Offset(w * 0.86f, h * 0.42f), stroke, StrokeCap.Round)
                drawLine(color, Offset(w * 0.23f, h * 0.17f), Offset(w * 0.30f, h * 0.24f), stroke, StrokeCap.Round)
                drawLine(color, Offset(w * 0.77f, h * 0.17f), Offset(w * 0.70f, h * 0.24f), stroke, StrokeCap.Round)
            }
        }
    }
}

/** Иконка снежинки для замороженного (выключенного) блока. */
@Composable
fun SnowflakeIcon(
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val r = minOf(size.width, size.height) * 0.44f
        val s = (minOf(size.width, size.height) * 0.11f).coerceAtLeast(1.4f)
        val diag = r * 0.707f
        drawLine(color, Offset(cx, cy - r), Offset(cx, cy + r), s, StrokeCap.Round)
        drawLine(color, Offset(cx - r, cy), Offset(cx + r, cy), s, StrokeCap.Round)
        drawLine(color, Offset(cx - diag, cy - diag), Offset(cx + diag, cy + diag), s, StrokeCap.Round)
        drawLine(color, Offset(cx + diag, cy - diag), Offset(cx - diag, cy + diag), s, StrokeCap.Round)
    }
}
