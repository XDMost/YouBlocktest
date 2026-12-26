package com.most.youblock

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.most.youblock.common.R

/** Краткая сводка по глобальному файлу скрипта. */
data class ObjectScriptSummary(
    val asset: SceneAsset,
    val brickCount: Int,
    val lookCount: Int = 0,
    val triggers: List<String> = emptyList(),
    val isStandalone: Boolean = true
)

/** Вкладка «Скрипты»: только глобальные файлы скриптов без привязки к объекту. */
@Composable
fun SceneScriptsTab(
    standaloneScripts: List<ObjectScriptSummary>,
    onSelectScriptFile: (SceneAsset) -> Unit,
    onScriptFileAction: (SceneAsset, ItemAction) -> Unit,
    modifier: Modifier = Modifier
) {
    val titleFont = remember { FontFamily(Font(R.font.russo_one, FontWeight.Normal)) }
    val bodyFont = remember { FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal)) }

    val cardBg = Color(0xFF383838)
    val borderColor = Color(0xFF4A4A4A)
    val textPrimary = Color(0xFFE4E6DE)
    val textSecondary = Color(0xFF9EA39E)
    val eventAccent = Color(BrickCategory.EVENT.colorHex)
    val scriptAccent = Color(BrickCategory.CONTROL.colorHex)

    if (standaloneScripts.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(scriptAccent.copy(alpha = 0.14f))
                        .border(1.dp, scriptAccent.copy(alpha = 0.4f), RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(34.dp)) {
                        val w = size.width
                        val h = size.height
                        drawRoundRect(
                            color = scriptAccent,
                            topLeft = Offset(w * 0.14f, h * 0.08f),
                            size = Size(w * 0.72f, h * 0.84f),
                            cornerRadius = CornerRadius(5.dp.toPx()),
                            style = Stroke(width = 2.4.dp.toPx())
                        )
                        drawLine(scriptAccent, Offset(w * 0.28f, h * 0.34f), Offset(w * 0.72f, h * 0.34f), 2.4.dp.toPx(), StrokeCap.Round)
                        drawLine(scriptAccent, Offset(w * 0.28f, h * 0.54f), Offset(w * 0.64f, h * 0.54f), 2.4.dp.toPx(), StrokeCap.Round)
                        drawLine(scriptAccent, Offset(w * 0.28f, h * 0.74f), Offset(w * 0.54f, h * 0.74f), 2.4.dp.toPx(), StrokeCap.Round)
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = LanguageManager.get("scripts_files_empty"),
                    color = textSecondary,
                    fontSize = 15.sp,
                    fontFamily = bodyFont,
                    textAlign = TextAlign.Center
                )
            }
        }
    } else {
        LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "header_files") {
                Text(
                    text = LanguageManager.get("scripts_global_hint"),
                    color = textSecondary,
                    fontSize = 12.sp,
                    fontFamily = bodyFont,
                    modifier = Modifier.padding(bottom = 2.dp)
                )
            }

            items(standaloneScripts, key = { it.asset.id }) { item ->
                val asset = item.asset
                val hasScripts = item.brickCount > 0
                val accent = if (hasScripts) scriptAccent else borderColor

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 74.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(cardBg)
                        .border(1.dp, if (hasScripts) accent.copy(alpha = 0.6f) else borderColor, RoundedCornerShape(14.dp))
                        .clickable { onSelectScriptFile(asset) }
                        .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp)
                        .semantics { contentDescription = asset.name }
                        .testTag("scene_script_file_${asset.id}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(scriptAccent.copy(alpha = 0.16f))
                            .border(1.dp, scriptAccent.copy(alpha = 0.45f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.size(26.dp)) {
                            val w = size.width
                            val h = size.height
                            drawRoundRect(
                                color = scriptAccent,
                                topLeft = Offset(w * 0.14f, h * 0.08f),
                                size = Size(w * 0.72f, h * 0.84f),
                                cornerRadius = CornerRadius(4.dp.toPx()),
                                style = Stroke(width = 2.dp.toPx())
                            )
                            drawLine(scriptAccent, Offset(w * 0.28f, h * 0.34f), Offset(w * 0.72f, h * 0.34f), 2.2.dp.toPx(), StrokeCap.Round)
                            drawLine(scriptAccent, Offset(w * 0.28f, h * 0.54f), Offset(w * 0.64f, h * 0.54f), 2.2.dp.toPx(), StrokeCap.Round)
                            drawLine(scriptAccent, Offset(w * 0.28f, h * 0.74f), Offset(w * 0.54f, h * 0.74f), 2.2.dp.toPx(), StrokeCap.Round)
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = asset.name,
                            color = textPrimary,
                            fontSize = 16.sp,
                            fontFamily = titleFont,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        val countLabel = if (hasScripts) {
                            "${LanguageManager.get("scripts_bricks_count")}: ${item.brickCount}"
                        } else {
                            LanguageManager.get("scripts_no_bricks")
                        }
                        Text(
                            text = countLabel,
                            color = if (hasScripts) scriptAccent else textSecondary,
                            fontSize = 12.sp,
                            fontFamily = bodyFont,
                            maxLines = 1
                        )
                        if (item.triggers.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(5.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(item.triggers) { badge ->
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(eventAccent.copy(alpha = 0.2f))
                                            .border(1.dp, eventAccent.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                                            .padding(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = badge,
                                            color = Color(0xFFFFD6B0),
                                            fontSize = 10.sp,
                                            fontFamily = bodyFont,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    ItemActionsButton(showOptions = false) { action ->
                        onScriptFileAction(asset, action)
                    }
                }
            }
        }
    }
}
