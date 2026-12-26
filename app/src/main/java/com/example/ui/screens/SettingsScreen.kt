package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.GameSettings
import com.example.data.GraphicsQuality
import com.example.ui.theme.BlueTeam
import com.example.ui.theme.RedTeam
import com.example.ui.theme.SteelMuted
import com.example.ui.theme.SteelPanel
import com.example.ui.theme.SteelPanelBorder
import com.example.ui.theme.SteelSurface
import com.example.ui.theme.SteelText
import com.example.ui.theme.SteelVoid
import com.example.ui.theme.TacticalBrass
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    settings: GameSettings,
    onBack: () -> Unit,
    onSfxChanged: (Boolean) -> Unit,
    onMusicChanged: (Boolean) -> Unit,
    onQualityChanged: (GraphicsQuality) -> Unit,
    onSensitivityChanged: (Float) -> Unit,
    onResetData: () -> Unit
) {
    BackHandler(onBack = onBack)
    var showResetDialog by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SteelVoid)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .widthIn(max = 560.dp)
                .align(Alignment.TopCenter)
        ) {
            // Top bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SteelSurface)
                    .padding(horizontal = 8.dp, vertical = 10.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("settings_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = TacticalBrass
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = SteelText
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Audio section
                SectionHeader(stringResource(R.string.settings_audio_section))
                SettingsCard {
                    ToggleRow(
                        icon = Icons.Filled.GraphicEq,
                        title = stringResource(R.string.settings_sfx),
                        subtitle = stringResource(R.string.settings_sfx_desc),
                        checked = settings.sfxEnabled,
                        onCheckedChange = onSfxChanged,
                        testTag = "settings_sfx_switch"
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(SteelPanelBorder)
                    )
                    ToggleRow(
                        icon = Icons.Filled.MusicNote,
                        title = stringResource(R.string.settings_music),
                        subtitle = stringResource(R.string.settings_music_desc),
                        checked = settings.musicEnabled,
                        onCheckedChange = onMusicChanged,
                        testTag = "settings_music_switch"
                    )
                }

                // Graphics section
                SectionHeader(stringResource(R.string.settings_graphics_section))
                SettingsCard {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Speed, contentDescription = null, tint = TacticalBrass)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = stringResource(R.string.settings_quality),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = SteelText
                                )
                                Text(
                                    text = stringResource(R.string.settings_quality_desc),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SteelMuted
                                )
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            val options = listOf(
                                GraphicsQuality.LOW to stringResource(R.string.quality_low),
                                GraphicsQuality.MEDIUM to stringResource(R.string.quality_medium),
                                GraphicsQuality.HIGH to stringResource(R.string.quality_high)
                            )
                            options.forEach { (q, label) ->
                                val selected = settings.graphicsQuality == q
                                Surface(
                                    shape = CutCornerShape(8.dp),
                                    color = if (selected) BlueTeam else SteelSurface,
                                    border = BorderStroke(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = if (selected) TacticalBrass else SteelPanelBorder
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("quality_${q.name.lowercase()}")
                                        .clickable { onQualityChanged(q) }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) Color.White else SteelMuted
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        val detailText = when (settings.graphicsQuality) {
                            GraphicsQuality.LOW -> stringResource(R.string.quality_low_detail)
                            GraphicsQuality.MEDIUM -> stringResource(R.string.quality_medium_detail)
                            GraphicsQuality.HIGH -> stringResource(R.string.quality_high_detail)
                        }
                        Text(
                            text = detailText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = SteelMuted,
                            modifier = Modifier.testTag("quality_active_detail")
                        )
                    }
                }

                // Controls section
                SectionHeader(stringResource(R.string.settings_controls_section))
                SettingsCard {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Tune, contentDescription = null, tint = TacticalBrass)
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = stringResource(R.string.settings_sensitivity),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = SteelText
                                )
                            }
                            Text(
                                text = "${(settings.controlSensitivity * 100).roundToInt()}%",
                                style = MaterialTheme.typography.titleMedium,
                                color = TacticalBrass
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.settings_sensitivity_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = SteelMuted
                        )
                        Spacer(Modifier.height(8.dp))
                        Slider(
                            value = settings.controlSensitivity,
                            onValueChange = onSensitivityChanged,
                            valueRange = 0.5f..1.8f,
                            colors = SliderDefaults.colors(
                                thumbColor = TacticalBrass,
                                activeTrackColor = BlueTeam,
                                inactiveTrackColor = SteelPanelBorder
                            ),
                            modifier = Modifier.testTag("settings_sensitivity_slider")
                        )
                    }
                }

                // Data management
                SectionHeader(stringResource(R.string.settings_data_section))
                SettingsCard {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = stringResource(R.string.settings_reset_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = SteelMuted
                        )
                        Spacer(Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = { showResetDialog = true },
                            shape = CutCornerShape(10.dp),
                            border = BorderStroke(1.5.dp, RedTeam),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = RedTeam),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("settings_reset_button")
                        ) {
                            Icon(Icons.Filled.DeleteForever, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.settings_reset_data),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            containerColor = SteelPanel,
            titleContentColor = SteelText,
            textContentColor = SteelMuted,
            title = {
                Text(
                    text = stringResource(R.string.reset_dialog_title),
                    style = MaterialTheme.typography.headlineMedium
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.reset_dialog_body),
                    style = MaterialTheme.typography.bodyLarge
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetDialog = false
                        onResetData()
                    },
                    modifier = Modifier.testTag("reset_confirm_button")
                ) {
                    Text(stringResource(R.string.btn_confirm), color = RedTeam)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showResetDialog = false },
                    modifier = Modifier.testTag("reset_cancel_button")
                ) {
                    Text(stringResource(R.string.btn_cancel), color = SteelText)
                }
            }
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        color = TacticalBrass,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp)
    )
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Surface(
        shape = CutCornerShape(12.dp),
        color = SteelPanel,
        border = BorderStroke(1.dp, SteelPanelBorder),
        modifier = Modifier.fillMaxWidth(),
        content = content
    )
}

@Composable
private fun ToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Icon(icon, contentDescription = null, tint = TacticalBrass)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium, color = SteelText)
            Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = SteelMuted)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = SteelVoid,
                checkedTrackColor = TacticalBrass,
                uncheckedThumbColor = SteelMuted,
                uncheckedTrackColor = SteelSurface
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}
