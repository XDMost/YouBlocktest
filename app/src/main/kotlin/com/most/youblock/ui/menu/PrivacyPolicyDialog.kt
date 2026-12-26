package com.most.youblock

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.most.youblock.common.R

@Composable
fun PrivacyPolicyDialog(
    onDismiss: () -> Unit
) {
    val titleFont = remember { FontFamily(Font(R.font.russo_one, FontWeight.Normal)) }
    val bodyFont = remember { FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal)) }

    val bgColor = Color(0xFF2C2C2C)
    val cardBg = Color(0xFF383838)
    val borderColor = Color(0xFF4A4A4A)
    val textPrimary = Color(0xFFE4E6DE)
    val textBody = Color(0xFFC8CBC3)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 20.dp, vertical = 24.dp)
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .heightIn(max = 640.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(bgColor)
                .border(1.dp, borderColor, RoundedCornerShape(24.dp))
                .padding(24.dp)
        ) {
            Text(
                text = LanguageManager.get("privacy_policy"),
                color = textPrimary,
                fontSize = 20.sp,
                fontFamily = titleFont
            )

            Spacer(modifier = Modifier.height(16.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                listOf("privacy_p1", "privacy_p2", "privacy_p3", "privacy_p4").forEach { key ->
                    Text(
                        text = LanguageManager.get(key),
                        color = textBody,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontFamily = bodyFont
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(cardBg)
                    .border(1.dp, borderColor, RoundedCornerShape(12.dp))
                    .testTag("privacy_close_button")
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = LanguageManager.get("close"),
                    color = textPrimary,
                    fontSize = 16.sp,
                    fontFamily = bodyFont
                )
            }
        }
    }
}
