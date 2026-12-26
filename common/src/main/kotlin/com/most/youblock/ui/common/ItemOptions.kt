package com.most.youblock

import com.most.youblock.common.R
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

private val PackageRegex = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$")

@Composable
private fun OptionsDialog(
    title: String,
    canSave: Boolean,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val textPrimary = Color(0xFFE4E6DE)
    val textSecondary = Color(0xFF8E928D)
    val cardBg = Color(0xFF383838)
    val titleFont = FontFamily(Font(R.font.russo_one, FontWeight.Normal))
    val buttonFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = cardBg,
        title = { Text(title, color = textPrimary, fontFamily = titleFont) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                content()
            }
        },
        confirmButton = {
            TextButton(onClick = onSave, enabled = canSave) {
                Text(
                    LanguageManager.get("save"),
                    color = if (canSave) textPrimary else textSecondary,
                    fontFamily = buttonFont
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(LanguageManager.get("cancel"), color = textSecondary, fontFamily = buttonFont)
            }
        }
    )
}

@Composable
private fun OptionLabel(text: String) {
    Text(
        text,
        color = Color(0xFF8E928D),
        fontSize = 12.sp,
        fontFamily = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))
    )
}

@Composable
private fun OptionField(
    value: String,
    onValueChange: (String) -> Unit,
    singleLine: Boolean = true,
    minLines: Int = 1,
    isError: Boolean = false
) {
    val textPrimary = Color(0xFFE4E6DE)
    val borderColor = Color(0xFF4A4A4A)

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = singleLine,
        minLines = minLines,
        isError = isError,
        modifier = Modifier.fillMaxWidth(),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = textPrimary,
            unfocusedTextColor = textPrimary,
            focusedBorderColor = textPrimary,
            unfocusedBorderColor = borderColor,
            cursorColor = textPrimary
        )
    )
}

@Composable
private fun OptionChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val textPrimary = Color(0xFFE4E6DE)
    val cardBg = Color(0xFF383838)
    val borderColor = Color(0xFF4A4A4A)
    val buttonFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) textPrimary else cardBg)
            .border(1.dp, if (selected) textPrimary else borderColor, RoundedCornerShape(12.dp))
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = when {
                selected -> Color(0xFF2C2C2C)
                enabled -> textPrimary
                else -> Color(0xFF5A5D5A)
            },
            fontSize = 14.sp,
            fontFamily = buttonFont
        )
    }
}

@Composable
fun ProjectOptionsDialog(
    project: ProjectData,
    isNameTaken: (String) -> Boolean = { false },
    onDismiss: () -> Unit,
    onSave: (name: String, pocketName: String, isVertical: Boolean, newIconUri: Uri?, removeIcon: Boolean) -> Unit,
    onExportYb: ((name: String, pocketName: String, isVertical: Boolean, newIconUri: Uri?, removeIcon: Boolean) -> Unit)? = null,
    onExportApk: ((name: String, pocketName: String, isVertical: Boolean, newIconUri: Uri?, removeIcon: Boolean) -> Unit)? = null
) {
    var name by remember { mutableStateOf(project.name) }
    val nameTaken = name.trim().isNotEmpty() && isNameTaken(name.trim())
    var pocket by remember { mutableStateOf(project.pocketName) }
    var vertical by remember { mutableStateOf(project.isVertical) }
    var pickedIconUri by remember { mutableStateOf<Uri?>(null) }
    var removeIcon by remember { mutableStateOf(false) }

    val existingIconFile = remember(project.iconUri) {
        project.iconUri?.let { path -> File(path).takeIf { it.exists() && it.length() > 0L } }
    }
    val previewUri: Uri? = when {
        pickedIconUri != null -> pickedIconUri
        removeIcon -> null
        existingIconFile != null -> Uri.fromFile(existingIconFile)
        else -> null
    }
    val hasIcon = previewUri != null

    val iconPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedIconUri = uri
            removeIcon = false
        }
    }

    val pocketValid = PackageRegex.matches(pocket.trim())
    val canSave = name.isNotBlank() && !nameTaken && pocketValid
    val danger = Color(0xFFE07A7A)
    val cardBg = Color(0xFF383838)
    val borderColor = Color(0xFF4A4A4A)
    val buttonFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))

    OptionsDialog(
        title = LanguageManager.get("options_title"),
        canSave = canSave,
        onDismiss = onDismiss,
        onSave = { onSave(name.trim(), pocket.trim(), vertical, pickedIconUri, removeIcon) }
    ) {
        OptionLabel(LanguageManager.get("icon_label"))
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            ImagePickerBlock(
                uri = previewUri,
                cardBg = cardBg,
                borderColor = borderColor,
                defaultPainter = painterResource(id = R.drawable.deficon)
            ) {
                iconPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                OptionChip(
                    text = LanguageManager.get("pick_icon"),
                    selected = false,
                    onClick = {
                        iconPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                )
                if (hasIcon) {
                    OptionChip(
                        text = LanguageManager.get("action_remove_icon"),
                        selected = false,
                        onClick = {
                            pickedIconUri = null
                            removeIcon = true
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        OptionLabel(LanguageManager.get("name_label"))
        OptionField(value = name, onValueChange = { name = it }, isError = nameTaken)
        if (nameTaken) {
            Text(LanguageManager.get("name_taken"), color = Color(0xFFE07A7A), fontSize = 12.sp, fontFamily = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal)))
        }

        Spacer(modifier = Modifier.height(12.dp))

        OptionLabel(LanguageManager.get("package_label"))
        OptionField(
            value = pocket,
            onValueChange = { pocket = it },
            isError = pocket.isNotEmpty() && !pocketValid
        )
        if (pocket.isNotEmpty() && !pocketValid) {
            Text(
                LanguageManager.get("invalid_package"),
                color = danger,
                fontSize = 12.sp,
                fontFamily = buttonFont
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        OptionLabel(LanguageManager.get("orientation"))
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OptionChip(
                text = LanguageManager.get("vertical"),
                selected = vertical,
                onClick = { vertical = true },
                modifier = Modifier.weight(1f)
            )
            OptionChip(
                text = LanguageManager.get("horizontal"),
                selected = !vertical,
                onClick = { vertical = false },
                modifier = Modifier.weight(1f)
            )
        }

        if (onExportYb != null || onExportApk != null) {
            Spacer(modifier = Modifier.height(16.dp))
            OptionLabel(LanguageManager.get("export_label"))
            Spacer(modifier = Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onExportYb != null) {
                    OptionChip(
                        text = LanguageManager.get("export_yb"),
                        selected = false,
                        enabled = true,
                        onClick = {
                            val safeName = name.trim().ifEmpty { project.name }
                            val safePocket = pocket.trim().ifEmpty { project.pocketName }
                            onExportYb(safeName, safePocket, vertical, pickedIconUri, removeIcon)
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    )
                }
                if (onExportApk != null) {
                    OptionChip(
                        text = LanguageManager.get("export_apk"),
                        selected = false,
                        enabled = canSave,
                        onClick = {
                            onExportApk(name.trim(), pocket.trim(), vertical, pickedIconUri, removeIcon)
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun SceneOptionsDialog(
    scene: SceneData,
    isNameTaken: (String) -> Boolean = { false },
    onDismiss: () -> Unit,
    onSave: (name: String, note: String) -> Unit
) {
    var name by remember { mutableStateOf(scene.name) }
    val nameTaken = name.trim().isNotEmpty() && isNameTaken(name.trim())
    var note by remember { mutableStateOf(scene.note) }

    val textSecondary = Color(0xFF8E928D)
    val buttonFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))

    OptionsDialog(
        title = LanguageManager.get("options_title"),
        canSave = name.isNotBlank() && !nameTaken,
        onDismiss = onDismiss,
        onSave = { onSave(name.trim(), note.trim()) }
    ) {
        OptionLabel(LanguageManager.get("name_label"))
        OptionField(value = name, onValueChange = { name = it }, isError = nameTaken)
        if (nameTaken) {
            Text(LanguageManager.get("name_taken"), color = Color(0xFFE07A7A), fontSize = 12.sp, fontFamily = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal)))
        }

        Spacer(modifier = Modifier.height(12.dp))

        OptionLabel(LanguageManager.get("scene_note_label"))
        OptionField(
            value = note,
            onValueChange = { note = it },
            singleLine = false,
            minLines = 2
        )

        Spacer(modifier = Modifier.height(12.dp))

        OptionLabel(LanguageManager.get("opt_mode"))
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OptionChip(
                text = LanguageManager.get("mode_2d"),
                selected = true,
                onClick = { },
                modifier = Modifier.weight(1f)
            )
            OptionChip(
                text = LanguageManager.get("mode_3d"),
                selected = false,
                enabled = false,
                onClick = { },
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            LanguageManager.get("soon"),
            color = textSecondary,
            fontSize = 12.sp,
            fontFamily = buttonFont
        )
    }
}