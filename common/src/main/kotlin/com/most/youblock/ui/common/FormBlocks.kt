package com.most.youblock

import android.content.res.Configuration
import android.net.Uri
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
import com.most.youblock.common.R
import java.util.UUID

@Composable
fun ImagePickerBlock(uri: Uri?, cardBg: Color, borderColor: Color, defaultPainter: androidx.compose.ui.graphics.painter.Painter, onClick: () -> Unit) {
    Box(
        modifier = Modifier.size(85.dp).clip(RoundedCornerShape(12.dp)).background(cardBg).border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        if (uri != null) {
            Image(painter = rememberAsyncImagePainter(uri), contentDescription = "Icon", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Image(painter = defaultPainter, contentDescription = "Default", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InputFieldsBlock(
    projectName: String, packageName: String, textSecondary: Color, inputText: Color, accentGreen: Color, borderColor: Color, buttonFont: FontFamily,
    onNameChange: (String) -> Unit, onPackageChange: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = projectName,
            onValueChange = onNameChange,
            label = { Text(LanguageManager.get("name_label"), fontFamily = buttonFont, color = textSecondary) },
            placeholder = { Text("My Project", color = textSecondary.copy(alpha = 0.5f)) },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = inputText, unfocusedTextColor = inputText,
                cursorColor = accentGreen, focusedBorderColor = accentGreen, unfocusedBorderColor = borderColor
            ),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = packageName,
            onValueChange = onPackageChange,
            label = { Text(LanguageManager.get("package_label"), fontFamily = buttonFont, color = textSecondary) },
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
fun CustomCheckBox(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val accentGreen = Color(0xFF2E7D32)
    Box(
        modifier = Modifier.size(24.dp).clip(RoundedCornerShape(6.dp)).border(2.dp, if (checked) accentGreen else Color.Gray, RoundedCornerShape(6.dp)).background(if (checked) accentGreen else Color.Transparent)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onCheckedChange(!checked) },
        contentAlignment = Alignment.Center
    ) {
        if (checked) Text("✓", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}