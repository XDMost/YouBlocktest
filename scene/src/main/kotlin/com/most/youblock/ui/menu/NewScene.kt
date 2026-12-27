package com.most.youblock

import com.most.youblock.common.R
import android.content.res.Configuration
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import com.most.youblock.common.LanguageManager
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.rememberAsyncImagePainter
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewSceneDialog(
    onDismiss: () -> Unit,
    onCreate: (SceneData, Uri?, String) -> Unit,
    isNameTaken: (String) -> Boolean = { false },
    autofillEnabled: Boolean = true,
    suggestedName: String = ""
) {
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    val titleFont = FontFamily(Font(R.font.russo_one, FontWeight.Normal))
    val buttonFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))
    
    val bgColor = Color(0xFF2C2C2C)
    val cardBg = Color(0xFF383838)
    val textPrimary = Color(0xFFE4E6DE)
    val textSecondary = Color(0xFF8E928D)
    val inputText = Color(0xFFE4E6DE)
    val accentGreen = Color(0xFF2E7D32)
    val borderColor = Color(0xFF4A4A4A)

    var sceneName by remember { mutableStateOf(if (autofillEnabled) suggestedName else "") }
    var sceneNote by remember { mutableStateOf("") }
    var is3D by remember { mutableStateOf(false) }
    val betaContext = LocalContext.current
    val betaPrefs = remember { betaContext.getSharedPreferences("youblock_prefs", android.content.Context.MODE_PRIVATE) }
    var showBeta by remember { mutableStateOf(false) }
    var betaDontShow by remember { mutableStateOf(false) }
    val onPick3d = {
        is3D = true
        if (!betaPrefs.getBoolean("beta3d_hidden", false)) showBeta = true
    }
    if (showBeta) {
        BetaNoticeDialog(
            dontShow = betaDontShow,
            onDontShowChange = { betaDontShow = it },
            onClose = {
                if (betaDontShow) betaPrefs.edit().putBoolean("beta3d_hidden", true).apply()
                showBeta = false
            }
        )
    }
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val nameTaken = sceneName.trim().isNotEmpty() && isNameTaken(sceneName.trim())
    val shownError: String? = errorMessage ?: if (nameTaken) LanguageManager.get("name_taken") else null

    val imagePickerLauncher = rememberLauncherForActivityResult(contract = ActivityResultContracts.GetContent()) { uri: Uri? -> if (uri != null) selectedImageUri = uri }

    Dialog(onDismissRequest = onDismiss) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth(if (isLandscape) 0.85f else 0.95f)
                .widthIn(max = 600.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(bgColor)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(LanguageManager.get("new_scene_title"), color = textPrimary, fontSize = 22.sp, fontFamily = titleFont, modifier = Modifier.padding(bottom = 16.dp))

                if (isLandscape) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        ImagePickerBlock(selectedImageUri, cardBg, borderColor, painterResource(id = R.drawable.defscene)) { imagePickerLauncher.launch("image/*") }
                        Spacer(modifier = Modifier.width(16.dp))
                        SceneInputFieldsBlock(sceneName, sceneNote, textSecondary, inputText, accentGreen, borderColor, buttonFont,
                            onNameChange = { sceneName = it; errorMessage = null },
                            onNoteChange = { sceneNote = it }
                        )
                    }
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        ImagePickerBlock(selectedImageUri, cardBg, borderColor, painterResource(id = R.drawable.defscene)) { imagePickerLauncher.launch("image/*") }
                        Spacer(modifier = Modifier.height(16.dp))
                        SceneInputFieldsBlock(sceneName, sceneNote, textSecondary, inputText, accentGreen, borderColor, buttonFont,
                            onNameChange = { sceneName = it; errorMessage = null },
                            onNoteChange = { sceneNote = it }
                        )
                    }
                }

                if (shownError != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(shownError!!, color = Color.Red, fontSize = 14.sp, fontFamily = buttonFont)
                }

                Spacer(modifier = Modifier.height(20.dp))

                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Row(
                        modifier = Modifier.weight(1f).clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { is3D = false },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CustomCheckBox(checked = !is3D, onCheckedChange = { is3D = false })
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(LanguageManager.get("mode_2d"), color = textPrimary, fontSize = 14.sp, fontFamily = buttonFont)
                    }
                    
                    Row(
                        modifier = Modifier.weight(1f).clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onPick3d() },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CustomCheckBox(checked = is3D, onCheckedChange = { onPick3d() })
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(LanguageManager.get("mode_3d"), color = textSecondary, fontSize = 14.sp, fontFamily = buttonFont)
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        modifier = Modifier.weight(1f).height(50.dp).clip(RoundedCornerShape(12.dp)).background(cardBg).border(1.dp, borderColor, RoundedCornerShape(12.dp))
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                if (sceneName.isNotBlank() && !nameTaken) {
                                    val newScene = SceneData(id = UUID.randomUUID().toString(), name = sceneName, note = sceneNote, iconUri = null)
                                    onCreate(newScene, selectedImageUri, if (is3D) "3d" else "2d")
                                } else {
                                    if (sceneName.isBlank()) errorMessage = "Enter scene name"
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(LanguageManager.get("create"), color = textPrimary, fontSize = 18.sp, fontFamily = buttonFont)
                    }

                    Box(
                        modifier = Modifier.weight(1f).height(50.dp).clip(RoundedCornerShape(12.dp)).background(cardBg).border(1.dp, borderColor, RoundedCornerShape(12.dp))
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(LanguageManager.get("cancel"), color = textPrimary, fontSize = 18.sp, fontFamily = buttonFont)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SceneInputFieldsBlock(
    sceneName: String, sceneNote: String, textSecondary: Color, inputText: Color, accentGreen: Color, borderColor: Color, buttonFont: FontFamily,
    onNameChange: (String) -> Unit, onNoteChange: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = sceneName,
            onValueChange = onNameChange,
            label = { Text(LanguageManager.get("scene_name_label"), fontFamily = buttonFont, color = textSecondary) },
            placeholder = { Text("Main Scene", color = textSecondary.copy(alpha = 0.5f)) },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = inputText, unfocusedTextColor = inputText,
                cursorColor = accentGreen, focusedBorderColor = accentGreen, unfocusedBorderColor = borderColor
            ),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = sceneNote,
            onValueChange = onNoteChange,
            label = { Text(LanguageManager.get("scene_note_label"), fontFamily = buttonFont, color = textSecondary) },
            placeholder = { Text(LanguageManager.get("scene_note_placeholder"), color = textSecondary.copy(alpha = 0.5f)) },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = inputText, unfocusedTextColor = inputText,
                cursorColor = accentGreen, focusedBorderColor = accentGreen, unfocusedBorderColor = borderColor
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}
@Composable
private fun BetaNoticeDialog(
    dontShow: Boolean,
    onDontShowChange: (Boolean) -> Unit,
    onClose: () -> Unit
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onClose,
        title = { Text(LanguageManager.get("beta_3d_title")) },
        text = {
            Column {
                Text(LanguageManager.get("beta_3d_text"))
                Spacer(modifier = Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Checkbox(checked = dontShow, onCheckedChange = onDontShowChange)
                    Text(LanguageManager.get("beta_dont_show"))
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = onClose) {
                Text(LanguageManager.get("ok"))
            }
        }
    )
}
