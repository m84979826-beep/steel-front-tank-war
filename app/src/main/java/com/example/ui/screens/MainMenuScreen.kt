package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.GameSettings
import com.example.game.GameDifficulty
import com.example.ui.components.TacticalButton
import com.example.ui.theme.BlueTeam
import com.example.ui.theme.RedTeam
import com.example.ui.theme.SteelMuted
import com.example.ui.theme.SteelPanel
import com.example.ui.theme.SteelPanelBorder
import com.example.ui.theme.SteelSurface
import com.example.ui.theme.SteelText
import com.example.ui.theme.SteelVoid
import com.example.ui.theme.TacticalBrass

@Composable
fun MainMenuScreen(
    settings: GameSettings,
    selectedDifficulty: GameDifficulty,
    onDifficultySelected: (GameDifficulty) -> Unit,
    onStartGame: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAbout: () -> Unit,
    onContactDeveloper: () -> Unit
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_menu_hero)
    } else {
        null
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SteelVoid)
    ) {
        // Full-bleed generated military tank battle artwork
        AsyncImage(
            model = R.drawable.img_menu_hero,
            contentDescription = stringResource(R.string.cd_hero_art),
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        // Atmospheric obsidian gradient scrim preserving artwork drama on top while making UI crisp
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to SteelVoid.copy(alpha = 0.52f),
                        0.34f to SteelVoid.copy(alpha = 0.30f),
                        0.58f to SteelVoid.copy(alpha = 0.78f),
                        1.0f to SteelVoid.copy(alpha = 0.96f)
                    )
                )
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp)
                .widthIn(max = 520.dp)
                .align(Alignment.Center)
        ) {
            // Top tactical offline badge
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                    .background(SteelPanel.copy(alpha = 0.82f), CutCornerShape(8.dp))
                    .border(1.dp, TacticalBrass.copy(alpha = 0.5f), CutCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Shield,
                    contentDescription = null,
                    tint = TacticalBrass,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.menu_offline_badge),
                    style = MaterialTheme.typography.labelSmall,
                    color = TacticalBrass
                )
            }

            Spacer(Modifier.height(34.dp))

            // Military title lockup with blue & red faction accent bars
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(42.dp)
                            .height(4.dp)
                            .background(BlueTeam)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.game_subtitle),
                        style = MaterialTheme.typography.titleLarge,
                        color = TacticalBrass
                    )
                    Spacer(Modifier.width(10.dp))
                    Box(
                        modifier = Modifier
                            .width(42.dp)
                            .height(4.dp)
                            .background(RedTeam)
                    )
                }

                Spacer(Modifier.height(8.dp))

                Text(
                    text = stringResource(R.string.game_title),
                    style = MaterialTheme.typography.displayLarge,
                    color = SteelText,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(Modifier.weight(1f, fill = true))
            Spacer(Modifier.height(28.dp))

            // Compact command record bar (restores saved score reliably across relaunches)
            if (settings.bestScore > 0 || settings.lastScore > 0 || settings.bestWave > 1) {
                Surface(
                    shape = CutCornerShape(10.dp),
                    color = SteelPanel.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, SteelPanelBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 12.dp, horizontal = 12.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = stringResource(R.string.menu_best_score),
                                style = MaterialTheme.typography.labelSmall,
                                color = SteelMuted
                            )
                            Text(
                                text = settings.bestScore.toString(),
                                style = MaterialTheme.typography.headlineMedium,
                                color = TacticalBrass,
                                modifier = Modifier.testTag("menu_best_score_value")
                            )
                        }
                        if (settings.lastScore > 0) {
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(32.dp)
                                    .background(SteelPanelBorder)
                            )
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = stringResource(R.string.menu_last_score),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SteelMuted
                                )
                                Text(
                                    text = settings.lastScore.toString(),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = SteelText,
                                    modifier = Modifier.testTag("menu_last_score_value")
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(32.dp)
                                .background(SteelPanelBorder)
                        )
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = stringResource(R.string.menu_best_wave),
                                style = MaterialTheme.typography.labelSmall,
                                color = SteelMuted
                            )
                            Text(
                                text = settings.bestWave.toString(),
                                style = MaterialTheme.typography.headlineMedium,
                                color = BlueTeam
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }

            // Difficulty Selector (Easy, Medium, Hard, Very Hard) — mutually exclusive
            Surface(
                shape = CutCornerShape(10.dp),
                color = SteelPanel.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, SteelPanelBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.difficulty_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = TacticalBrass
                    )
                    val difficultyRows = listOf(
                        listOf(
                            GameDifficulty.EASY to stringResource(R.string.difficulty_easy),
                            GameDifficulty.MEDIUM to stringResource(R.string.difficulty_medium)
                        ),
                        listOf(
                            GameDifficulty.HARD to stringResource(R.string.difficulty_hard),
                            GameDifficulty.VERY_HARD to stringResource(R.string.difficulty_very_hard)
                        )
                    )
                    difficultyRows.forEach { rowItems ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            rowItems.forEach { (diff, label) ->
                                val selected = selectedDifficulty == diff
                                val meta = if (diff.respawnAdsRequired == 1) {
                                    stringResource(R.string.difficulty_meta_single, diff.enemyHp.toInt())
                                } else {
                                    stringResource(
                                        R.string.difficulty_meta,
                                        diff.enemyHp.toInt(),
                                        diff.respawnAdsRequired
                                    )
                                }
                                Surface(
                                    shape = CutCornerShape(8.dp),
                                    color = if (selected) BlueTeam else SteelSurface.copy(alpha = 0.92f),
                                    border = BorderStroke(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = if (selected) TacticalBrass else SteelPanelBorder
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                        .testTag("difficulty_${diff.name.lowercase()}")
                                        .clickable { onDifficultySelected(diff) }
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                        modifier = Modifier.padding(horizontal = 6.dp)
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) Color.White else SteelText,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = meta,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) Color(0xFFFFE082) else SteelMuted,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))

            // Primary 4 Menu Buttons
            TacticalButton(
                text = stringResource(R.string.btn_start_game),
                icon = Icons.Filled.PlayArrow,
                onClick = onStartGame,
                accentColor = TacticalBrass,
                isPrimary = true,
                tag = "menu_start_button"
            )
            Spacer(Modifier.height(12.dp))
            TacticalButton(
                text = stringResource(R.string.btn_settings),
                icon = Icons.Filled.Settings,
                onClick = onOpenSettings,
                accentColor = BlueTeam,
                tag = "menu_settings_button"
            )
            Spacer(Modifier.height(12.dp))
            TacticalButton(
                text = stringResource(R.string.btn_about),
                icon = Icons.Filled.Info,
                onClick = onOpenAbout,
                accentColor = SteelMuted,
                tag = "menu_about_button"
            )
            Spacer(Modifier.height(12.dp))
            TacticalButton(
                text = stringResource(R.string.btn_contact_developer),
                icon = Icons.AutoMirrored.Filled.OpenInNew,
                onClick = onContactDeveloper,
                accentColor = RedTeam,
                tag = "menu_contact_button"
            )

            Spacer(Modifier.height(12.dp))
        }
    }
}
