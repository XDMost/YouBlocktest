package com.most.youblock

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.most.youblock.common.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsMenu(
    onBack: () -> Unit,
    onLanguageChanged: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val titleFont = remember { FontFamily(Font(R.font.russo_one, FontWeight.Normal)) }
    val bodyFont = remember { FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal)) }

    val bgColor = Color(0xFF2C2C2C)
    val cardBg = Color(0xFF383838)
    val borderColor = Color(0xFF4A4A4A)
    val textPrimary = Color(0xFFE4E6DE)
    val textSecondary = Color(0xFF8E928D)
    val accentWhite = Color(0xFFE4E6DE)
    val errorColor = Color(0xFFE57373)

    var selectedLang by remember { mutableStateOf(AppSettings.getLanguage(context)) }
    var confirmDelete by remember { mutableStateOf(AppSettings.isConfirmDeleteEnabled(context)) }
    var autofillParams by remember { mutableStateOf(AppSettings.isAutofillEnabled(context)) }

    var signingFileName by remember {
        mutableStateOf(
            if (AppSettings.getSigningKeyFile(context) != null) AppSettings.getSigningKeyName(context) else ""
        )
    }
    var signingAlias by remember { mutableStateOf(AppSettings.getSigningKeyAlias(context)) }
    var signingStorePass by remember { mutableStateOf(AppSettings.getSigningStorePassword(context)) }
    var signingKeyPass by remember { mutableStateOf(AppSettings.getSigningKeyPassword(context)) }
    var showPasswords by remember { mutableStateOf(false) }
    var signingStatus by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    val signingPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val res = withContext(Dispatchers.IO) { AppSettings.saveSigningKeyFile(context, uri) }
                res.fold(
                    onSuccess = { name ->
                        signingFileName = name
                        signingStatus = null
                    },
                    onFailure = { e ->
                        signingStatus = false to (e.message ?: LanguageManager.get("settings_signing_invalid"))
                    }
                )
            }
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = textPrimary,
        unfocusedTextColor = textPrimary,
        cursorColor = accentWhite,
        focusedBorderColor = accentWhite,
        unfocusedBorderColor = borderColor,
        focusedContainerColor = bgColor,
        unfocusedContainerColor = bgColor
    )

    BackHandler { onBack() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Шапка экрана настроек
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp)
                .padding(top = 8.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(cardBg)
                    .border(1.dp, borderColor, CircleShape)
                    .testTag("settings_back_button")
                    .semantics { contentDescription = "Back" }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onBack() },
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(20.dp)) {
                    val strokeWidth = 2.dp.toPx()
                    val cap = StrokeCap.Round
                    drawLine(
                        color = textPrimary,
                        start = Offset(size.width, size.height / 2),
                        end = Offset(size.width * 0.1f, size.height / 2),
                        strokeWidth = strokeWidth,
                        cap = cap
                    )
                    drawLine(
                        color = textPrimary,
                        start = Offset(size.width * 0.1f, size.height / 2),
                        end = Offset(size.width * 0.4f, size.height * 0.1f),
                        strokeWidth = strokeWidth,
                        cap = cap
                    )
                    drawLine(
                        color = textPrimary,
                        start = Offset(size.width * 0.1f, size.height / 2),
                        end = Offset(size.width * 0.4f, size.height * 0.9f),
                        strokeWidth = strokeWidth,
                        cap = cap
                    )
                }
            }

            Spacer(modifier = Modifier.width(16.dp))

            Text(
                text = LanguageManager.get("settings_title"),
                color = textPrimary,
                fontSize = 24.sp,
                fontFamily = titleFont,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .widthIn(max = 680.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Язык приложения
            SettingsCard(cardBg = cardBg, borderColor = borderColor) {
                Text(
                    text = LanguageManager.get("settings_language"),
                    color = textPrimary,
                    fontSize = 16.sp,
                    fontFamily = bodyFont
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    LanguageChip(
                        label = LanguageManager.get("lang_ru"),
                        selected = selectedLang == AppSettings.LANG_RU,
                        bgColor = bgColor,
                        borderColor = borderColor,
                        accentWhite = accentWhite,
                        textSecondary = textSecondary,
                        fontFamily = bodyFont,
                        testTag = "lang_ru_button",
                        modifier = Modifier.weight(1f)
                    ) {
                        if (selectedLang != AppSettings.LANG_RU) {
                            selectedLang = AppSettings.LANG_RU
                            AppSettings.setLanguage(context, AppSettings.LANG_RU)
                            onLanguageChanged(AppSettings.LANG_RU)
                        }
                    }
                    LanguageChip(
                        label = LanguageManager.get("lang_en"),
                        selected = selectedLang == AppSettings.LANG_EN,
                        bgColor = bgColor,
                        borderColor = borderColor,
                        accentWhite = accentWhite,
                        textSecondary = textSecondary,
                        fontFamily = bodyFont,
                        testTag = "lang_en_button",
                        modifier = Modifier.weight(1f)
                    ) {
                        if (selectedLang != AppSettings.LANG_EN) {
                            selectedLang = AppSettings.LANG_EN
                            AppSettings.setLanguage(context, AppSettings.LANG_EN)
                            onLanguageChanged(AppSettings.LANG_EN)
                        }
                    }
                }
            }

            // 2. Подтверждать удаление
            SettingsToggleCard(
                title = LanguageManager.get("settings_confirm_delete"),
                subtitle = LanguageManager.get("settings_confirm_delete_desc"),
                checked = confirmDelete,
                bgColor = bgColor,
                cardBg = cardBg,
                borderColor = borderColor,
                textPrimary = textPrimary,
                textSecondary = textSecondary,
                accentWhite = accentWhite,
                fontFamily = bodyFont,
                testTag = "confirm_delete_switch",
                onCheckedChange = { enabled ->
                    confirmDelete = enabled
                    AppSettings.setConfirmDeleteEnabled(context, enabled)
                }
            )

            // 3. Автозаполнение параметров
            SettingsToggleCard(
                title = LanguageManager.get("settings_autofill"),
                subtitle = LanguageManager.get("settings_autofill_desc"),
                checked = autofillParams,
                bgColor = bgColor,
                cardBg = cardBg,
                borderColor = borderColor,
                textPrimary = textPrimary,
                textSecondary = textSecondary,
                accentWhite = accentWhite,
                fontFamily = bodyFont,
                testTag = "autofill_params_switch",
                onCheckedChange = { enabled ->
                    autofillParams = enabled
                    AppSettings.setAutofillEnabled(context, enabled)
                }
            )

            // 4. Ключ разработчика (файл подписи для экспорта APK)
            SettingsCard(cardBg = cardBg, borderColor = borderColor) {
                Text(
                    text = LanguageManager.get("settings_developer_key"),
                    color = textPrimary,
                    fontSize = 16.sp,
                    fontFamily = bodyFont
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (signingFileName.isNotEmpty()) signingFileName else LanguageManager.get("settings_signing_empty"),
                    color = if (signingFileName.isNotEmpty()) textPrimary else textSecondary,
                    fontSize = 13.sp,
                    fontFamily = bodyFont,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = LanguageManager.get("settings_signing_desc"),
                    color = textSecondary,
                    fontSize = 11.sp,
                    fontFamily = bodyFont
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(bgColor)
                            .border(1.dp, accentWhite, RoundedCornerShape(12.dp))
                            .testTag("pick_signing_file_button")
                            .clickable { signingPickerLauncher.launch(arrayOf("*/*")) }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = LanguageManager.get(
                                if (signingFileName.isNotEmpty()) "settings_signing_replace" else "settings_signing_pick"
                            ),
                            color = textPrimary,
                            fontSize = 13.sp,
                            fontFamily = bodyFont,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (signingFileName.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(bgColor)
                                .border(1.dp, borderColor, RoundedCornerShape(12.dp))
                                .testTag("clear_signing_file_button")
                                .clickable {
                                    AppSettings.clearSigningKey(context)
                                    signingFileName = ""
                                    signingAlias = ""
                                    signingStorePass = ""
                                    signingKeyPass = ""
                                    showPasswords = false
                                    signingStatus = null
                                }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = LanguageManager.get("settings_clear"),
                                color = textSecondary,
                                fontSize = 13.sp,
                                fontFamily = bodyFont
                            )
                        }
                    }
                }

                if (signingFileName.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = signingAlias,
                        onValueChange = { value ->
                            signingAlias = value
                            signingStatus = null
                            AppSettings.setSigningCredentials(context, signingAlias, signingStorePass, signingKeyPass)
                        },
                        label = {
                            Text(
                                LanguageManager.get("settings_signing_alias"),
                                color = textSecondary,
                                fontSize = 12.sp,
                                fontFamily = bodyFont
                            )
                        },
                        singleLine = true,
                        colors = fieldColors,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("signing_alias_input")
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = signingStorePass,
                        onValueChange = { value ->
                            signingStorePass = value
                            signingStatus = null
                            AppSettings.setSigningCredentials(context, signingAlias, signingStorePass, signingKeyPass)
                        },
                        label = {
                            Text(
                                LanguageManager.get("settings_signing_store_pass"),
                                color = textSecondary,
                                fontSize = 12.sp,
                                fontFamily = bodyFont
                            )
                        },
                        singleLine = true,
                        visualTransformation = if (showPasswords) VisualTransformation.None else PasswordVisualTransformation(),
                        colors = fieldColors,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("signing_store_pass_input")
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = signingKeyPass,
                        onValueChange = { value ->
                            signingKeyPass = value
                            signingStatus = null
                            AppSettings.setSigningCredentials(context, signingAlias, signingStorePass, signingKeyPass)
                        },
                        label = {
                            Text(
                                LanguageManager.get("settings_signing_key_pass"),
                                color = textSecondary,
                                fontSize = 12.sp,
                                fontFamily = bodyFont
                            )
                        },
                        singleLine = true,
                        visualTransformation = if (showPasswords) VisualTransformation.None else PasswordVisualTransformation(),
                        colors = fieldColors,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("signing_key_pass_input")
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = { showPasswords = !showPasswords },
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("toggle_signing_pass_visibility")
                        ) {
                            Text(
                                text = LanguageManager.get(if (showPasswords) "settings_hide" else "settings_show"),
                                color = textSecondary,
                                fontSize = 12.sp,
                                fontFamily = bodyFont
                            )
                        }

                        Box(
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(accentWhite)
                                .testTag("verify_signing_file_button")
                                .clickable {
                                    AppSettings.setSigningCredentials(context, signingAlias, signingStorePass, signingKeyPass)
                                    scope.launch {
                                        val check = withContext(Dispatchers.IO) {
                                            AppSettings.loadCustomSigningIdentity(context)
                                        }
                                        check.fold(
                                            onSuccess = {
                                                val msg = LanguageManager.get("settings_signing_valid")
                                                signingStatus = true to msg
                                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                            },
                                            onFailure = { e ->
                                                signingStatus = false to (e.message ?: LanguageManager.get("settings_signing_invalid"))
                                            }
                                        )
                                    }
                                }
                                .padding(horizontal = 18.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = LanguageManager.get("settings_signing_verify"),
                                color = bgColor,
                                fontSize = 13.sp,
                                fontFamily = bodyFont
                            )
                        }
                    }
                }

                signingStatus?.let { (ok, msg) ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = msg,
                        color = if (ok) textPrimary else errorColor,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontFamily = bodyFont
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SettingsCard(
    cardBg: Color,
    borderColor: Color,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .border(1.dp, borderColor, RoundedCornerShape(16.dp))
            .padding(16.dp),
        content = content
    )
}

@Composable
private fun SettingsToggleCard(
    title: String,
    subtitle: String,
    checked: Boolean,
    bgColor: Color,
    cardBg: Color,
    borderColor: Color,
    textPrimary: Color,
    textSecondary: Color,
    accentWhite: Color,
    fontFamily: FontFamily,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .border(1.dp, borderColor, RoundedCornerShape(16.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                color = textPrimary,
                fontSize = 16.sp,
                fontFamily = fontFamily
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                color = textSecondary,
                fontSize = 12.sp,
                fontFamily = fontFamily,
                lineHeight = 16.sp
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = bgColor,
                checkedTrackColor = accentWhite,
                checkedBorderColor = accentWhite,
                uncheckedThumbColor = textSecondary,
                uncheckedTrackColor = bgColor,
                uncheckedBorderColor = borderColor
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun LanguageChip(
    label: String,
    selected: Boolean,
    bgColor: Color,
    borderColor: Color,
    accentWhite: Color,
    textSecondary: Color,
    fontFamily: FontFamily,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bg = if (selected) accentWhite else bgColor
    val stroke = if (selected) accentWhite else borderColor
    val contentColor = if (selected) bgColor else textSecondary

    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(1.dp, stroke, RoundedCornerShape(12.dp))
            .testTag(testTag)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = contentColor,
            fontSize = 14.sp,
            fontFamily = fontFamily
        )
    }
}
