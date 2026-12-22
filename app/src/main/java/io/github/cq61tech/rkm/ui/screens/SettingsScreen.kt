package io.github.cq61tech.rkm.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.cq61tech.rkm.data.AppSettings
import io.github.cq61tech.rkm.data.RkmStrings
import io.github.cq61tech.rkm.data.ThemeMode
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    onUpdate: (AppSettings) -> Unit,
    strings: RkmStrings,
    bottomPadding: Dp
) {
    var query by remember { mutableStateOf("") }
    val q = query.trim().lowercase()
    val context = LocalContext.current

    fun matches(vararg keys: String): Boolean =
        q.isEmpty() || keys.any { it.lowercase().contains(q) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 16.dp,
            bottom = bottomPadding
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "header") {
            Text(
                text = strings.settingsTitle,
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.ExtraBold
            )
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                shape = CircleShape,
                singleLine = true,
                placeholder = { Text(strings.searchSettings) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = null)
                        }
                    }
                }
            )
        }

        if (matches(strings.languageTitle, "dil", "language", "english", "türkçe", "язык", "русский")) {
            item(key = "language") {
                SettingsCard(
                    title = strings.languageTitle,
                    modifier = Modifier.animateItem()
                ) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val langs = listOf(
                            "system" to strings.systemDefault,
                            "en" to "English",
                            "tr" to "Türkçe",
                            "ru" to "Русский"
                        )
                        langs.forEach { (code, label) ->
                            FilterChip(
                                selected = settings.language == code,
                                onClick = { onUpdate(settings.copy(language = code)) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
        }

        if (matches(strings.appearanceTitle, "monet", "amoled", "tema", "theme", "dark", "light", "siyah", "тема", "внешний")) {
            item(key = "appearance") {
                SettingsCard(
                    title = strings.appearanceTitle,
                    modifier = Modifier.animateItem()
                ) {
                    val modes = listOf(
                        ThemeMode.SYSTEM to strings.themeSystem,
                        ThemeMode.LIGHT to strings.themeLight,
                        ThemeMode.DARK to strings.themeDark
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        modes.forEachIndexed { idx, (mode, label) ->
                            SegmentedButton(
                                selected = settings.themeMode == mode,
                                onClick = { onUpdate(settings.copy(themeMode = mode)) },
                                shape = SegmentedButtonDefaults.itemShape(index = idx, count = modes.size),
                                label = { Text(label) }
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    SettingsSwitchRow(
                        title = strings.useMonet,
                        subtitle = strings.useMonetDesc,
                        checked = settings.useMonet,
                        onCheckedChange = { onUpdate(settings.copy(useMonet = it)) }
                    )
                    Spacer(Modifier.height(12.dp))
                    SettingsSwitchRow(
                        title = strings.pureBlack,
                        subtitle = null,
                        checked = settings.pureBlack,
                        onCheckedChange = { onUpdate(settings.copy(pureBlack = it)) }
                    )
                }
            }
        }

        if (matches(strings.bottomPanelTitle, "dock", "yüzen", "floating", "panel", "opaklık", "genişlik", "док", "панель")) {
            item(key = "dock") {
                SettingsCard(
                    title = strings.bottomPanelTitle,
                    modifier = Modifier.animateItem()
                ) {
                    SettingsSwitchRow(
                        title = strings.floatingDock,
                        subtitle = strings.floatingDockDesc,
                        checked = settings.floatingDock,
                        onCheckedChange = { onUpdate(settings.copy(floatingDock = it)) }
                    )

                    val sizeSpring = spring<IntSize>(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                    AnimatedVisibility(
                        visible = settings.floatingDock,
                        enter = expandVertically(sizeSpring) + fadeIn(),
                        exit = shrinkVertically(sizeSpring) + fadeOut()
                    ) {
                        Column {
                            Spacer(Modifier.height(14.dp))
                            DockSliderRow(
                                label = strings.width,
                                valueText = "${settings.dockWidthPercent}%",
                                value = settings.dockWidthPercent.toFloat(),
                                range = 60f..100f
                            ) { onUpdate(settings.copy(dockWidthPercent = it.roundToInt())) }

                            DockSliderRow(
                                label = strings.height,
                                valueText = "${settings.dockHeightDp} dp",
                                value = settings.dockHeightDp.toFloat(),
                                range = 56f..96f
                            ) { onUpdate(settings.copy(dockHeightDp = it.roundToInt())) }

                            DockSliderRow(
                                label = strings.opacity,
                                valueText = "${settings.dockOpacityPercent}%",
                                value = settings.dockOpacityPercent.toFloat(),
                                range = 40f..100f
                            ) { onUpdate(settings.copy(dockOpacityPercent = it.roundToInt())) }

                            DockSliderRow(
                                label = strings.fontSize,
                                valueText = "${settings.dockFontSizeSp} sp",
                                value = settings.dockFontSizeSp.toFloat(),
                                range = 10f..16f
                            ) { onUpdate(settings.copy(dockFontSizeSp = it.roundToInt())) }

                            DockSliderRow(
                                label = strings.bottomOffset,
                                valueText = "${settings.dockBottomOffsetDp} dp",
                                value = settings.dockBottomOffsetDp.toFloat(),
                                range = 0f..32f
                            ) { onUpdate(settings.copy(dockBottomOffsetDp = it.roundToInt())) }

                            Spacer(Modifier.height(10.dp))
                            SettingsSwitchRow(
                                title = strings.hideOnScroll,
                                subtitle = strings.hideOnScrollDesc,
                                checked = settings.dockHideOnScroll,
                                onCheckedChange = { onUpdate(settings.copy(dockHideOnScroll = it)) }
                            )
                            Spacer(Modifier.height(10.dp))
                            SettingsSwitchRow(
                                title = strings.showLabels,
                                subtitle = null,
                                checked = settings.dockShowLabels,
                                onCheckedChange = { onUpdate(settings.copy(dockShowLabels = it)) }
                            )
                        }
                    }
                }
            }
        }

        if (matches(strings.susfsBypassTitle, "susfs", "bypass", "kernel", "çekirdek", "uname", "spoof", "ядро")) {
            item(key = "susfs_bypass") {
                SettingsCard(
                    title = strings.susfsBypassTitle
                ) {
                    SettingsSwitchRow(
                        title = strings.susfsBypassTitle,
                        subtitle = strings.susfsBypassDesc,
                        checked = settings.susfsBypassKernelCheck,
                        onCheckedChange = { onUpdate(settings.copy(susfsBypassKernelCheck = it)) }
                    )
                }
            }
        }

        if (matches(strings.creditsTitle, "cq61tech", "github", "credits", "hakkında", "о приложении")) {
            item(key = "credits") {
                SettingsCard(
                    title = strings.creditsTitle,
                    modifier = Modifier.animateItem()
                ) {
                    Text(
                        text = strings.creditsBody,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = strings.creditsSub,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    TextButton(
                        onClick = {
                            context.startActivity(
                                Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("https://github.com/cq61tech/Rakuen-Kernel-Manager")
                                )
                            )
                        },
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Text(strings.githubRepo, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(Modifier.padding(20.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(14.dp))
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun DockSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Text(
            valueText,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold
        )
    }
    Slider(
        value = value,
        onValueChange = onValueChange,
        valueRange = range
    )
    Spacer(Modifier.height(6.dp))
}
