package com.most.youblock

import com.most.youblock.common.R
import android.content.Context
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import java.io.File

private val SceneIconShape = RoundedCornerShape(8.dp)

@Composable
fun SceneMenu(
    projectName: String,
    scenes: List<SceneData>,
    isLoading: Boolean,
    onBack: () -> Unit,
    onCreateNewScene: () -> Unit,
    onOpenScene: (SceneData) -> Unit,
    onSceneAction: (SceneData, ItemAction) -> Unit
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    val titleFont = FontFamily(Font(R.font.russo_one, FontWeight.Normal))
    val buttonFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))

    val bgColor = Color(0xFF2C2C2C)
    val textPrimary = Color(0xFFE4E6DE)
    val textSecondary = Color(0xFF8E928D)
    val cardBg = Color(0xFF383838)
    val borderColor = Color(0xFF4A4A4A)

    BackHandler { onBack() }

    Box(modifier = Modifier.fillMaxSize().background(bgColor)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 36.dp, start = 16.dp, end = 16.dp).align(Alignment.TopStart),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(40.dp).clip(CircleShape).background(cardBg).border(1.dp, borderColor, CircleShape)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onBack() },
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(20.dp)) {
                    val strokeWidth = 2.dp.toPx()
                    val cap = StrokeCap.Round
                    drawLine(color = textPrimary, start = Offset(size.width, size.height / 2), end = Offset(size.width * 0.1f, size.height / 2), strokeWidth = strokeWidth, cap = cap)
                    drawLine(color = textPrimary, start = Offset(size.width * 0.1f, size.height / 2), end = Offset(size.width * 0.4f, size.height * 0.1f), strokeWidth = strokeWidth, cap = cap)
                    drawLine(color = textPrimary, start = Offset(size.width * 0.1f, size.height / 2), end = Offset(size.width * 0.4f, size.height * 0.9f), strokeWidth = strokeWidth, cap = cap)
                }
            }
            Text(text = projectName, color = textPrimary, fontSize = 24.sp, fontFamily = titleFont, textAlign = TextAlign.Start, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 16.dp).weight(1f))
            Canvas(modifier = Modifier.size(40.dp)) {
                val dotRadius = 2.dp.toPx()
                val spacing = 6.dp.toPx()
                val centerX = size.width / 2
                val centerY = size.height / 2
                drawCircle(color = textPrimary, radius = dotRadius, center = Offset(centerX, centerY - spacing))
                drawCircle(color = textPrimary, radius = dotRadius, center = Offset(centerX, centerY))
                drawCircle(color = textPrimary, radius = dotRadius, center = Offset(centerX, centerY + spacing))
            }
        }

        when {
            isLoading -> { Text(text = LanguageManager.get("loading"), color = textSecondary, fontSize = 16.sp, fontFamily = buttonFont, modifier = Modifier.align(Alignment.Center)) }
            scenes.isEmpty() -> { Text(text = LanguageManager.get("no_scenes"), color = textSecondary, fontSize = 16.sp, fontFamily = buttonFont, textAlign = TextAlign.Center, modifier = Modifier.align(Alignment.Center).padding(horizontal = 32.dp)) }
            else -> {
                if (isLandscape) {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 110.dp),
                        modifier = Modifier.fillMaxSize().padding(top = 100.dp),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 120.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        items(scenes, key = { it.id }) { scene ->
                            SceneGridCard(scene, context, onOpenScene, onSceneAction)
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(top = 100.dp),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 120.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        itemsIndexed(items = scenes, key = { _, scene -> scene.id }) { index, scene ->
                            val isFirst = index == 0
                            val isLast = index == scenes.size - 1
                            val shape = when {
                                isFirst && isLast -> RoundedCornerShape(16.dp)
                                isFirst -> RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
                                isLast -> RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp)
                                else -> RoundedCornerShape(0.dp)
                            }
                            val iconExists = remember(scene.iconUri) { scene.iconUri?.let { File(it).exists() } == true }

                            Row(
                                modifier = Modifier.fillMaxWidth().clip(shape).background(cardBg).border(1.dp, borderColor, shape)
                                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onOpenScene(scene) }
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (iconExists) {
                                    Image(painter = rememberAsyncImagePainter(model = ImageRequest.Builder(context).data(File(scene.iconUri!!)).crossfade(true).build()), contentDescription = "Icon", modifier = Modifier.size(48.dp).clip(SceneIconShape), contentScale = ContentScale.Crop)
                                } else {
                                    Image(painter = painterResource(id = R.drawable.defscene), contentDescription = "Default Icon", modifier = Modifier.size(48.dp).clip(SceneIconShape), contentScale = ContentScale.Crop)
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(scene.name, color = textPrimary, fontSize = 16.sp, fontFamily = titleFont)
                                    Text(text = if (scene.note.isBlank()) LanguageManager.get("note_empty") else scene.note, color = textSecondary, fontSize = 12.sp, fontFamily = buttonFont, maxLines = 1)
                                }

                                ItemActionsButton { action -> onSceneAction(scene, action) }
                            }
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier.align(Alignment.BottomEnd).padding(horizontal = 24.dp, vertical = 32.dp).size(64.dp).clip(RoundedCornerShape(16.dp)).background(cardBg).border(1.dp, borderColor, RoundedCornerShape(16.dp))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onCreateNewScene() },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(28.dp)) {
                val stroke = 3.dp.toPx()
                val cap = StrokeCap.Round
                drawLine(color = textPrimary, start = Offset(size.width / 2, 0f), end = Offset(size.width / 2, size.height), strokeWidth = stroke, cap = cap)
                drawLine(color = textPrimary, start = Offset(0f, size.height / 2), end = Offset(size.width, size.height / 2), strokeWidth = stroke, cap = cap)
            }
        }
    }
}

@Composable
fun SceneGridCard(
    scene: SceneData,
    context: Context,
    onOpen: (SceneData) -> Unit,
    onAction: (SceneData, ItemAction) -> Unit
) {
    val iconExists = remember(scene.iconUri) { scene.iconUri?.let { File(it).exists() } == true }
    val titleFont = FontFamily(Font(R.font.russo_one, FontWeight.Normal))
    val buttonFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))

    Box(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onOpen(scene) },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(Color(0xFF383838)).border(1.dp, Color(0xFF4A4A4A), RoundedCornerShape(16.dp))) {
                if (iconExists) {
                    Image(painter = rememberAsyncImagePainter(model = ImageRequest.Builder(context).data(File(scene.iconUri!!)).crossfade(true).build()), contentDescription = "Icon", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                } else {
                    Image(painter = painterResource(id = R.drawable.defscene), contentDescription = "Default Icon", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(scene.name, color = Color(0xFFE4E6DE), fontSize = 12.sp, fontFamily = titleFont, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(text = if (scene.note.isBlank()) LanguageManager.get("note_empty") else scene.note, color = Color(0xFF8E928D), fontSize = 10.sp, fontFamily = buttonFont, maxLines = 1, textAlign = TextAlign.Center)
        }

        ItemActionsButton(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
                .clip(CircleShape)
                .background(Color(0xCC383838))
        ) { action -> onAction(scene, action) }
    }
}