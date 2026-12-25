package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.ui.theme.BlueTeam
import com.example.ui.theme.OliveSuccess
import com.example.ui.theme.RedTeam
import com.example.ui.theme.SteelMuted
import com.example.ui.theme.SteelPanel
import com.example.ui.theme.SteelPanelBorder
import com.example.ui.theme.SteelSurface
import com.example.ui.theme.SteelText
import com.example.ui.theme.SteelVoid
import com.example.ui.theme.TacticalBrass

@Composable
fun AboutScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)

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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SteelSurface)
                    .padding(horizontal = 8.dp, vertical = 10.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("about_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = TacticalBrass
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.about_title),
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
                // Title banner card
                Surface(
                    shape = CutCornerShape(14.dp),
                    color = SteelPanel,
                    border = BorderStroke(1.5.dp, TacticalBrass.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(vertical = 26.dp, horizontal = 18.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.width(28.dp).height(4.dp).background(BlueTeam))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.game_subtitle),
                                style = MaterialTheme.typography.titleMedium,
                                color = TacticalBrass
                            )
                            Spacer(Modifier.width(8.dp))
                            Box(Modifier.width(28.dp).height(4.dp).background(RedTeam))
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.game_title),
                            style = MaterialTheme.typography.displayMedium,
                            color = SteelText
                        )
                    }
                }

                // Meta details
                Surface(
                    shape = CutCornerShape(12.dp),
                    color = SteelPanel,
                    border = BorderStroke(1.dp, SteelPanelBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        InfoRow(
                            label = stringResource(R.string.about_version_label),
                            value = BuildConfig.VERSION_NAME
                        )
                        Box(Modifier.fillMaxWidth().height(1.dp).background(SteelPanelBorder))
                        InfoRow(
                            label = stringResource(R.string.about_developer_label),
                            value = stringResource(R.string.about_developer_value)
                        )
                    }
                }

                // Description
                Surface(
                    shape = CutCornerShape(12.dp),
                    color = SteelPanel,
                    border = BorderStroke(1.dp, SteelPanelBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.about_desc_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = TacticalBrass
                        )
                        Text(
                            text = stringResource(R.string.about_description),
                            style = MaterialTheme.typography.bodyLarge,
                            color = SteelText
                        )
                    }
                }

                // Offline & privacy pledge
                Surface(
                    shape = CutCornerShape(12.dp),
                    color = SteelPanel,
                    border = BorderStroke(1.dp, OliveSuccess.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Security,
                            contentDescription = null,
                            tint = OliveSuccess,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = stringResource(R.string.about_privacy_label),
                                style = MaterialTheme.typography.labelMedium,
                                color = OliveSuccess
                            )
                            Text(
                                text = stringResource(R.string.about_privacy_body),
                                style = MaterialTheme.typography.bodyMedium,
                                color = SteelMuted
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = TacticalBrass)
        Text(text = value, style = MaterialTheme.typography.bodyLarge, color = SteelText)
    }
}
