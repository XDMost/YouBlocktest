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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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

private val IconShape = RoundedCornerShape(8.dp)

@Composable
fun ProjectsMenu(
    projects: List<ProjectData>,
    onBack: () -> Unit,
    onCreateNewProject: () -> Unit,
    onOpenProject: (ProjectData) -> Unit,
    onItemAction: (ProjectData, ItemAction) -> Unit,
    onImportProject: () -> Unit = {}
) {
    var topMenuExpanded by remember { mutableStateOf(false) }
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
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(cardBg)
                    .border(1.dp, borderColor, CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onBack() },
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

            Text(
                LanguageManager.get("my_projects"),
                color = textPrimary,
                fontSize = 24.sp,
                fontFamily = titleFont,
                textAlign = TextAlign.Start,
                modifier = Modifier.padding(start = 16.dp).weight(1f)
            )

            Box {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { topMenuExpanded = true },
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(24.dp)) {
                        val dotRadius = 2.dp.toPx()
                        val spacing = 6.dp.toPx()
                        val centerX = size.width / 2
                        val centerY = size.height / 2
                        drawCircle(color = textPrimary, radius = dotRadius, center = Offset(centerX, centerY - spacing))
                        drawCircle(color = textPrimary, radius = dotRadius, center = Offset(centerX, centerY))
                        drawCircle(color = textPrimary, radius = dotRadius, center = Offset(centerX, centerY + spacing))
                    }
                }

                DropdownMenu(
                    expanded = topMenuExpanded,
                    onDismissRequest = { topMenuExpanded = false },
                    containerColor = cardBg,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = LanguageManager.get("import_project"),
                                fontSize = 16.sp,
                                fontFamily = buttonFont,
                                color = textPrimary
                            )
                        },
                        onClick = {
                            topMenuExpanded = false
                            onImportProject()
                        }
                    )
                }
            }
        }

        if (projects.isEmpty()) {
            Text(
                text = LanguageManager.get("no_projects"),
                color = textSecondary,
                fontSize = 16.sp,
                fontFamily = buttonFont,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 32.dp)
            )
        } else {
            if (isLandscape) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 110.dp),
                    modifier = Modifier.fillMaxSize().padding(top = 100.dp),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 120.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    items(projects, key = { it.id }) { project ->
                        ProjectGridCard(project, context, onOpenProject, onItemAction)
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(top = 100.dp),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 120.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    itemsIndexed(items = projects, key = { _, project -> project.id }) { index, project ->
                        val isFirst = index == 0
                        val isLast = index == projects.size - 1

                        val shape = when {
                            isFirst && isLast -> RoundedCornerShape(16.dp)
                            isFirst -> RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
                            isLast -> RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp)
                            else -> RoundedCornerShape(0.dp)
                        }

                        val iconExists = remember(project.iconUri) {
                            project.iconUri?.let { File(it).exists() } == true
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .clip(shape)
                                .background(cardBg)
                                .border(1.dp, borderColor, shape)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { onOpenProject(project) }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (iconExists) {
                                val iconFile = remember(project.iconUri) { File(project.iconUri!!) }
                                val cacheKey = remember(project.iconUri, iconFile.lastModified()) {
                                    "${iconFile.absolutePath}_${iconFile.lastModified()}"
                                }
                                Image(
                                    painter = rememberAsyncImagePainter(
                                        model = ImageRequest.Builder(context)
                                            .data(iconFile)
                                            .memoryCacheKey(cacheKey)
                                            .diskCacheKey(cacheKey)
                                            .crossfade(true)
                                            .build()
                                    ),
                                    contentDescription = "Icon",
                                    modifier = Modifier.size(48.dp).clip(IconShape),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Image(
                                    painter = painterResource(id = R.drawable.deficon),
                                    contentDescription = "Default Icon",
                                    modifier = Modifier.size(48.dp).clip(IconShape),
                                    contentScale = ContentScale.Crop
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(project.name, color = textPrimary, fontSize = 16.sp, fontFamily = titleFont)
                                Text(
                                    if (project.isVertical) LanguageManager.get("vertical") else LanguageManager.get("horizontal"),
                                    color = textSecondary, fontSize = 12.sp, fontFamily = buttonFont
                                )
                            }

                            ItemActionsButton { action -> onItemAction(project, action) }
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(horizontal = 24.dp, vertical = 32.dp)
                .size(64.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(cardBg)
                .border(1.dp, borderColor, RoundedCornerShape(16.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onCreateNewProject() },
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
fun ProjectGridCard(
    project: ProjectData,
    context: Context,
    onOpen: (ProjectData) -> Unit,
    onItemAction: (ProjectData, ItemAction) -> Unit
) {
    val iconExists = remember(project.iconUri) { project.iconUri?.let { File(it).exists() } == true }
    val titleFont = FontFamily(Font(R.font.russo_one, FontWeight.Normal))
    val buttonFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))

    Box(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onOpen(project) },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier.fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF383838))
                    .border(1.dp, Color(0xFF4A4A4A), RoundedCornerShape(16.dp))
            ) {
                if (iconExists) {
                    val iconFile = remember(project.iconUri) { File(project.iconUri!!) }
                    val cacheKey = remember(project.iconUri, iconFile.lastModified()) {
                        "${iconFile.absolutePath}_${iconFile.lastModified()}"
                    }
                    Image(
                        painter = rememberAsyncImagePainter(
                            model = ImageRequest.Builder(context)
                                .data(iconFile)
                                .memoryCacheKey(cacheKey)
                                .diskCacheKey(cacheKey)
                                .crossfade(true)
                                .build()
                        ),
                        contentDescription = "Icon",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Image(
                        painter = painterResource(id = R.drawable.deficon),
                        contentDescription = "Default Icon",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(project.name, color = Color(0xFFE4E6DE), fontSize = 12.sp, fontFamily = titleFont, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (project.isVertical) LanguageManager.get("vertical") else LanguageManager.get("horizontal"),
                color = Color(0xFF8E928D), fontSize = 10.sp, fontFamily = buttonFont, textAlign = TextAlign.Center, maxLines = 1
            )
        }

        ItemActionsButton(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
                .clip(CircleShape)
                .background(Color(0xCC383838))
        ) { action -> onItemAction(project, action) }
    }
}