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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.rememberAsyncImagePainter
import java.util.UUID

private fun transliterate(input: String): String {
    val map = mapOf(
        'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d", 'е' to "e", 'ё' to "yo", 'ж' to "zh", 'з' to "z", 'и' to "i", 'й' to "y", 'к' to "k", 'л' to "l", 'м' to "m", 'н' to "n", 'о' to "o", 'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t", 'у' to "u", 'ф' to "f", 'х' to "kh", 'ц' to "ts", 'ч' to "ch", 'ш' to "sh", 'щ' to "shch", 'ъ' to "", 'ы' to "y", 'ь' to "", 'э' to "e", 'ю' to "yu", 'я' to "ya"
    )
    val result = StringBuilder()
    for (char in input.lowercase()) {
        when {
            char in map -> result.append(map[char])
            char in 'a'..'z' -> result.append(char)
            char in '0'..'9' -> result.append(char)
        }
    }
    return result.toString()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewProjectDialog(
    onDismiss: () -> Unit,
    onCreate: (ProjectData, Uri?) -> Unit,
    isNameTaken: (String) -> Boolean = { false },
    autofillEnabled: Boolean = true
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

    var projectName by remember { mutableStateOf("") }
    var packageName by remember { mutableStateOf(if (autofillEnabled) "com.example.myapp" else "") }
    var isPackageManuallyEdited by remember { mutableStateOf(!autofillEnabled) }
    var isVertical by remember { mutableStateOf(true) }
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val nameTaken = projectName.trim().isNotEmpty() && isNameTaken(projectName.trim())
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
                Text(LanguageManager.get("new_project_title"), color = textPrimary, fontSize = 22.sp, fontFamily = titleFont, modifier = Modifier.padding(bottom = 16.dp))

                if (isLandscape) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        ImagePickerBlock(selectedImageUri, cardBg, borderColor, painterResource(id = R.drawable.deficon)) { imagePickerLauncher.launch("image/*") }
                        Spacer(modifier = Modifier.width(16.dp))
                        InputFieldsBlock(projectName, packageName, textSecondary, textPrimary, accentGreen, borderColor, buttonFont,
                            onNameChange = { newName ->
                                projectName = newName
                                errorMessage = null
                                if (autofillEnabled && !isPackageManuallyEdited) {
                                    val translit = transliterate(newName)
                                    packageName = if (translit.isEmpty()) "com.example.myapp" else "com.example.$translit"
                                }
                            },
                            onPackageChange = { input ->
                                isPackageManuallyEdited = true
                                packageName = input.filter { (it.isLetterOrDigit() && it.code < 128) || it == '.' }
                                errorMessage = null
                            }
                        )
                    }
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        ImagePickerBlock(selectedImageUri, cardBg, borderColor, painterResource(id = R.drawable.deficon)) { imagePickerLauncher.launch("image/*") }
                        Spacer(modifier = Modifier.height(16.dp))
                        InputFieldsBlock(projectName, packageName, textSecondary, textPrimary, accentGreen, borderColor, buttonFont,
                            onNameChange = { newName ->
                                projectName = newName
                                errorMessage = null
                                if (autofillEnabled && !isPackageManuallyEdited) {
                                    val translit = transliterate(newName)
                                    packageName = if (translit.isEmpty()) "com.example.myapp" else "com.example.$translit"
                                }
                            },
                            onPackageChange = { input ->
                                isPackageManuallyEdited = true
                                packageName = input.filter { (it.isLetterOrDigit() && it.code < 128) || it == '.' }
                                errorMessage = null
                            }
                        )
                    }
                }

                if (shownError != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(shownError!!, color = Color.Red, fontSize = 14.sp, fontFamily = buttonFont)
                }

                Spacer(modifier = Modifier.height(20.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        modifier = Modifier.weight(1f).clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { isVertical = true },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CustomCheckBox(checked = isVertical, onCheckedChange = { isVertical = true })
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(LanguageManager.get("portrait"), color = textPrimary, fontSize = 14.sp, fontFamily = buttonFont)
                    }
                    Row(
                        modifier = Modifier.weight(1f).clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { isVertical = false },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CustomCheckBox(checked = !isVertical, onCheckedChange = { isVertical = false })
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(LanguageManager.get("landscape"), color = textPrimary, fontSize = 14.sp, fontFamily = buttonFont)
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        modifier = Modifier.weight(1f).height(50.dp).clip(RoundedCornerShape(12.dp)).background(cardBg).border(1.dp, borderColor, RoundedCornerShape(12.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                if (projectName.isNotBlank() && !nameTaken) {
                                    if (packageName.isBlank() || packageName.endsWith(".") || packageName.startsWith(".") || packageName.contains("..")) {
                                        errorMessage = "Invalid package format"
                                    } else {
                                        val newProject = ProjectData(id = UUID.randomUUID().toString(), name = projectName, pocketName = packageName, isVertical = isVertical, iconUri = null)
                                        onCreate(newProject, selectedImageUri)
                                    }
                                } else {
                                    if (projectName.isBlank()) errorMessage = "Enter name"
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(LanguageManager.get("create"), color = textPrimary, fontSize = 18.sp, fontFamily = buttonFont)
                    }

                    Box(
                        modifier = Modifier.weight(1f).height(50.dp).clip(RoundedCornerShape(12.dp)).background(cardBg).border(1.dp, borderColor, RoundedCornerShape(12.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { onDismiss() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(LanguageManager.get("cancel"), color = textPrimary, fontSize = 18.sp, fontFamily = buttonFont)
                    }
                }
            }
        }
    }
}
