package com.most.youblock

import com.most.youblock.common.R
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class ItemAction(val labelKey: String) {
    COPY("action_copy"),
    RENAME("action_rename"),
    DELETE("action_delete"),
    OPTIONS("action_options"),
    TEXTURE("action_texture"),
    PICK_SPRITE("action_pick_sprite"),
    REMOVE_TEXTURE("action_remove_texture")
}

@Composable
fun ItemActionsButton(
    modifier: Modifier = Modifier,
    showOptions: Boolean = true,
    extraAction: ItemAction? = null,
    onAction: (ItemAction) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    val textPrimary = Color(0xFFE4E6DE)
    val cardBg = Color(0xFF383838)
    val danger = Color(0xFFE07A7A)
    val buttonFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))

    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { expanded = true },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(24.dp)) {
                val dotRadius = 2.dp.toPx()
                val spacing = 6.dp.toPx()
                val centerX = size.width / 2
                val centerY = size.height / 2
                drawCircle(color = textPrimary, radius = dotRadius, center = Offset(centerX - spacing, centerY))
                drawCircle(color = textPrimary, radius = dotRadius, center = Offset(centerX, centerY))
                drawCircle(color = textPrimary, radius = dotRadius, center = Offset(centerX + spacing, centerY))
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = cardBg,
            shape = RoundedCornerShape(12.dp)
        ) {
            ItemAction.values().filter { isVisible(it, showOptions, extraAction) }.forEach { action ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = LanguageManager.get(action.labelKey),
                            fontSize = 16.sp,
                            fontFamily = buttonFont,
                            color = if (action == ItemAction.DELETE) danger else textPrimary
                        )
                    },
                    onClick = {
                        expanded = false
                        onAction(action)
                    }
                )
            }
        }
    }
}

@Composable
fun RenameItemDialog(
    currentName: String,
    isTaken: (String) -> Boolean = { false },
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf(currentName) }
    val trimmed = text.trim()
    val taken = trimmed.isNotEmpty() && isTaken(trimmed)

    val textPrimary = Color(0xFFE4E6DE)
    val textSecondary = Color(0xFF8E928D)
    val danger = Color(0xFFE07A7A)
    val cardBg = Color(0xFF383838)
    val borderColor = Color(0xFF4A4A4A)
    val titleFont = FontFamily(Font(R.font.russo_one, FontWeight.Normal))
    val buttonFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))
    val canConfirm = trimmed.isNotEmpty() && !taken

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = cardBg,
        title = {
            Text(LanguageManager.get("rename_title"), color = textPrimary, fontFamily = titleFont)
        },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                isError = taken,
                supportingText = {
                    if (taken) Text(LanguageManager.get("name_taken"), color = danger, fontFamily = buttonFont)
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = textPrimary,
                    unfocusedTextColor = textPrimary,
                    focusedBorderColor = textPrimary,
                    unfocusedBorderColor = borderColor,
                    cursorColor = textPrimary
                )
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(trimmed) }, enabled = canConfirm) {
                Text(
                    LanguageManager.get("save"),
                    color = if (canConfirm) textPrimary else textSecondary,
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
fun DeleteItemDialog(
    name: String,
    warning: String? = null,
    confirmEnabled: Boolean = true,
    extraText: String? = null,
    onExtra: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val textPrimary = Color(0xFFE4E6DE)
    val textSecondary = Color(0xFF8E928D)
    val danger = Color(0xFFE07A7A)
    val cardBg = Color(0xFF383838)
    val titleFont = FontFamily(Font(R.font.russo_one, FontWeight.Normal))
    val buttonFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = cardBg,
        title = {
            Text(LanguageManager.get("delete_title"), color = textPrimary, fontFamily = titleFont)
        },
        text = {
            Column {
                Text(
                    "\"$name\". ${LanguageManager.get("delete_message")}",
                    color = textSecondary,
                    fontFamily = buttonFont
                )
                if (warning != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(warning, color = danger, fontSize = 14.sp, fontFamily = buttonFont)
                }
                if (extraText != null && onExtra != null) {
                    TextButton(onClick = onExtra) {
                        Text(extraText, color = textPrimary, fontFamily = buttonFont)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = confirmEnabled) {
                Text(
                    LanguageManager.get("action_delete"),
                    color = if (confirmEnabled) danger else textSecondary,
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

/** Какие пункты показывать: «Опции» по флагу, дополнительное действие — только когда оно передано. */
private fun isVisible(action: ItemAction, showOptions: Boolean, extra: ItemAction?): Boolean = when (action) {
    ItemAction.OPTIONS -> showOptions
    ItemAction.TEXTURE, ItemAction.PICK_SPRITE, ItemAction.REMOVE_TEXTURE -> action == extra
    else -> true
}
