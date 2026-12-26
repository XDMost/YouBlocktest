package com.most.youblock

import com.most.youblock.common.R
import android.content.res.Configuration
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.drawscope.Stroke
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

private val ProjectCardShape = RoundedCornerShape(16.dp)

@Composable
fun MainMenu(
    projects: List<ProjectData>,
    isLoading: Boolean,
    onOpenProjects: () -> Unit,
    onCreateNewProject: () -> Unit,
    onOpenProject: (ProjectData) -> Unit,
    onOpenSettings: () -> Unit = {},
    onOpenPrivacyPolicy: () -> Unit = {}
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val screenWidth = configuration.screenWidthDp

    val titleFont = FontFamily(Font(R.font.russo_one, FontWeight.Normal))
    val buttonFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))
    
    val bgColor = Color(0xFF2C2C2C)
    val textPrimary = Color(0xFFE4E6DE)
    val textSecondary = Color(0xFF8E928D)
    val cardBg = Color(0xFF383838)
    val borderColor = Color(0xFF4A4A4A)
    val ringColor = Color(0xFF8E928D)

    if (isLandscape) {
        Row(modifier = Modifier.fillMaxSize().background(bgColor).padding(16.dp)) {
            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Canvas(modifier = Modifier.size(40.dp)) { 
                        val strokeWidth = size.width * 0.12f
                        val radius = size.width * 0.30f
                        drawCircle(color = ringColor, radius = radius, center = Offset(size.width * 0.35f, size.height * 0.38f), style = Stroke(width = strokeWidth))
                        drawCircle(color = ringColor, radius = radius, center = Offset(size.width * 0.65f, size.height * 0.62f), style = Stroke(width = strokeWidth))
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(LanguageManager.get("app_name"), color = textPrimary, fontSize = 34.sp, fontFamily = titleFont)
                }
                Text(LanguageManager.get("app_subtitle"), color = textSecondary, fontSize = 16.sp, fontFamily = titleFont, modifier = Modifier.padding(top = 4.dp))
                
                Spacer(modifier = Modifier.height(24.dp))

                if (isLoading) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(LanguageManager.get("loading"), color = textSecondary, fontFamily = buttonFont)
                    }
                } else {
                    val columnsCount = when {
                        screenWidth < 600 -> 2
                        screenWidth < 900 -> 3
                        else -> 4
                    }

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(columnsCount),
                        contentPadding = PaddingValues(bottom = 80.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        items(projects, key = { it.id }) { project ->
                            BoxWithConstraints {
                                val cardSize = if (maxWidth < 160.dp) maxWidth else 160.dp
                                Column(
                                    modifier = Modifier.width(cardSize).clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) { onOpenProject(project) },
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(
                                        modifier = Modifier.size(cardSize)
                                            .clip(ProjectCardShape)
                                            .background(Color(0xFF383838))
                                            .border(1.dp, Color(0xFF4A4A4A), ProjectCardShape)
                                    ) {
                                        val iconExists = remember(project.iconUri) { project.iconUri?.let { File(it).exists() } == true }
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
                                                contentDescription = "Default",
                                                modifier = Modifier.fillMaxSize(),
                                                contentScale = ContentScale.Crop
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        project.name, 
                                        color = Color(0xFFE4E6DE), 
                                        fontSize = 12.sp, 
                                        fontFamily = buttonFont, 
                                        textAlign = TextAlign.Center, 
                                        maxLines = 1, 
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        
                        item {
                            BoxWithConstraints {
                                val cardSize = if (maxWidth < 160.dp) maxWidth else 160.dp
                                Box(
                                    modifier = Modifier.size(cardSize)
                                        .clip(ProjectCardShape)
                                        .background(cardBg)
                                        .border(1.dp, borderColor, ProjectCardShape)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null
                                        ) { onCreateNewProject() },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Canvas(modifier = Modifier.size(32.dp)) {
                                        val stroke = 3.dp.toPx()
                                        val cap = StrokeCap.Round
                                        drawLine(
                                            color = textSecondary,
                                            start = Offset(size.width / 2, 0f),
                                            end = Offset(size.width / 2, size.height),
                                            strokeWidth = stroke,
                                            cap = cap
                                        )
                                        drawLine(
                                            color = textSecondary,
                                            start = Offset(0f, size.height / 2),
                                            end = Offset(size.width, size.height / 2),
                                            strokeWidth = stroke,
                                            cap = cap
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.width(280.dp).fillMaxHeight().padding(start = 24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.End 
            ) {
                Text(
                    text = LanguageManager.get("my_projects"),
                    color = textPrimary,
                    fontSize = 18.sp, 
                    fontFamily = titleFont,
                    maxLines = 1, 
                    modifier = Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onOpenProjects() }
                )
                Spacer(modifier = Modifier.height(24.dp))
                Text(
                    text = LanguageManager.get("settings"),
                    color = textPrimary,
                    fontSize = 18.sp,
                    fontFamily = titleFont,
                    maxLines = 1,
                    modifier = Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onOpenSettings() }
                )
                Spacer(modifier = Modifier.height(24.dp))
                Text(
                    text = LanguageManager.get("telegram"),
                    color = textPrimary,
                    fontSize = 16.sp,
                    fontFamily = titleFont,
                    maxLines = 1, 
                    modifier = Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { Toast.makeText(context, "Telegram", Toast.LENGTH_SHORT).show() }
                )
                Spacer(modifier = Modifier.height(24.dp))
                Text(
                    text = LanguageManager.get("privacy_policy_menu"),
                    color = textPrimary,
                    fontSize = 16.sp,
                    fontFamily = titleFont,
                    maxLines = 2,
                    textAlign = TextAlign.End,
                    modifier = Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onOpenPrivacyPolicy() }
                )
            }
        }
    } else {
        Column(modifier = Modifier.fillMaxSize().background(bgColor).padding(vertical = 16.dp)) {
            Spacer(modifier = Modifier.height(24.dp))
            
            Row(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Canvas(modifier = Modifier.size(40.dp)) { 
                    val strokeWidth = size.width * 0.12f
                    val radius = size.width * 0.30f
                    drawCircle(color = ringColor, radius = radius, center = Offset(size.width * 0.35f, size.height * 0.38f), style = Stroke(width = strokeWidth))
                    drawCircle(color = ringColor, radius = radius, center = Offset(size.width * 0.65f, size.height * 0.62f), style = Stroke(width = strokeWidth))
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(LanguageManager.get("app_name"), color = textPrimary, fontSize = 34.sp, fontFamily = titleFont)
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(LanguageManager.get("app_subtitle"), color = textSecondary, fontSize = 16.sp, fontFamily = titleFont, modifier = Modifier.padding(horizontal = 16.dp))

            Spacer(modifier = Modifier.height(24.dp))

            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (isLoading) {
                    item {
                        Box(modifier = Modifier.size(120.dp), contentAlignment = Alignment.Center) {
                            Text(LanguageManager.get("loading"), color = textSecondary, fontSize = 12.sp, fontFamily = buttonFont)
                        }
                    }
                } else {
                    items(projects.take(5), key = { it.id }) { project ->
                        ProjectCarouselItem(project, context, onOpenProject)
                    }
                }

                item {
                    Column(modifier = Modifier.width(120.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier.size(120.dp)
                                .clip(ProjectCardShape)
                                .background(cardBg)
                                .border(1.dp, borderColor, ProjectCardShape)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { onCreateNewProject() },
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(modifier = Modifier.size(60.dp)) {
                                val stroke = 4.dp.toPx()
                                val cap = StrokeCap.Round
                                drawLine(
                                    color = textSecondary,
                                    start = Offset(size.width / 2, 0f),
                                    end = Offset(size.width / 2, size.height),
                                    strokeWidth = stroke,
                                    cap = cap
                                )
                                drawLine(
                                    color = textSecondary,
                                    start = Offset(0f, size.height / 2),
                                    end = Offset(size.width, size.height / 2),
                                    strokeWidth = stroke,
                                    cap = cap
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(LanguageManager.get("create_project"), color = textSecondary, fontSize = 12.sp, fontFamily = buttonFont, textAlign = TextAlign.Center, maxLines = 1)
                    }
                }
            }
            
            Spacer(modifier = Modifier.height(32.dp))
            
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Text(
                    LanguageManager.get("my_projects"), color = textPrimary, fontSize = 22.sp,
                    fontFamily = titleFont,
                    modifier = Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onOpenProjects() }
                )
                Text(
                    LanguageManager.get("settings"), color = textPrimary, fontSize = 22.sp,
                    fontFamily = titleFont,
                    modifier = Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onOpenSettings() }
                )
                Text(
                    LanguageManager.get("telegram"), color = textPrimary, fontSize = 22.sp,
                    fontFamily = titleFont,
                    modifier = Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { Toast.makeText(context, "Telegram", Toast.LENGTH_SHORT).show() }
                )
                Text(
                    LanguageManager.get("privacy_policy_menu"), color = textPrimary, fontSize = 22.sp,
                    fontFamily = titleFont,
                    modifier = Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onOpenPrivacyPolicy() }
                )
            }
        }
    }
}

@Composable
fun ProjectCarouselItem(project: ProjectData, context: android.content.Context, onOpen: (ProjectData) -> Unit) {
    val iconExists = remember(project.iconUri) { project.iconUri?.let { File(it).exists() } == true }
    val buttonFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))
    
    Column(
        modifier = Modifier.width(120.dp).clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null
        ) { onOpen(project) },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.size(120.dp).clip(ProjectCardShape).background(Color(0xFF383838)).border(1.dp, Color(0xFF4A4A4A), ProjectCardShape)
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
                    contentDescription = "Default",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(project.name, color = Color(0xFFE4E6DE), fontSize = 12.sp, fontFamily = buttonFont, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}