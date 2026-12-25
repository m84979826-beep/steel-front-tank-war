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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ads.RewardedAdUiState
import com.example.game.GameEngine
import com.example.game.GameSurfaceView
import com.example.game.HudSnapshot
import com.example.game.MatchPhase
import com.example.ui.components.MultiTouchFireButton
import com.example.ui.components.MultiTouchHoldButton
import com.example.ui.components.TacticalButton
import com.example.ui.components.VerticalJoystick
import com.example.ui.theme.BlueTeam
import com.example.ui.theme.OliveSuccess
import com.example.ui.theme.RedTeam
import com.example.ui.theme.SteelMuted
import com.example.ui.theme.SteelPanel
import com.example.ui.theme.SteelPanelBorder
import com.example.ui.theme.SteelText
import com.example.ui.theme.SteelVoid
import com.example.ui.theme.TacticalBrass

@Composable
fun GameplayScreen(
    engine: GameEngine,
    adUiState: RewardedAdUiState,
    onWatchAdRespawn: () -> Unit,
    onResetAdState: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onMainMenu: () -> Unit
) {
    val hud by engine.hudState.collectAsStateWithLifecycle()

    LaunchedEffect(hud.phase) {
        if (hud.phase == MatchPhase.PLAYER_DESTROYED) {
            onResetAdState()
        }
    }

    // Independent multi-touch input state forwarded directly to the simulation engine
    var rotateLeft by remember { mutableStateOf(false) }
    var rotateRight by remember { mutableStateOf(false) }
    var firing by remember { mutableStateOf(false) }
    var moveAxis by remember { mutableStateOf(0f) }

    fun pushInput() {
        engine.playerInput = engine.playerInput.copy(
            moveAxis = moveAxis,
            rotateLeft = rotateLeft,
            rotateRight = rotateRight,
            firing = firing
        )
    }

    // Hardware back button opens Pause menu or returns to Menu when paused/ended
    BackHandler {
        when (hud.phase) {
            MatchPhase.PLAYING -> onPause()
            MatchPhase.PAUSED -> onResume()
            MatchPhase.PLAYER_DESTROYED -> onMainMenu()
            else -> onMainMenu()
        }
    }

    // Keep references tidy when leaving gameplay
    DisposableEffect(Unit) {
        onDispose {
            engine.playerInput = engine.playerInput.copy(
                moveAxis = 0f,
                rotateLeft = false,
                rotateRight = false,
                firing = false
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SteelVoid)
    ) {
        // Dedicated native 2D Canvas SurfaceView running the scrolling battlefield
        AndroidView(
            factory = { ctx -> GameSurfaceView(ctx, engine) },
            modifier = Modifier.fillMaxSize()
        )

        // Screen-fixed landscape HUD & Multi-touch controls
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            // Top Tactical HUD Strip
            TopHudBar(
                hud = hud,
                onPauseClick = onPause,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            )

            // Transient Wave Banner
            if (hud.waveBannerAlpha > 0.02f && hud.phase == MatchPhase.PLAYING) {
                Surface(
                    shape = CutCornerShape(10.dp),
                    color = SteelVoid.copy(alpha = 0.82f * hud.waveBannerAlpha),
                    border = BorderStroke(1.5.dp, TacticalBrass.copy(alpha = hud.waveBannerAlpha)),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(bottom = 110.dp)
                        .alpha(hud.waveBannerAlpha)
                ) {
                    Text(
                        text = hud.waveBannerText,
                        style = MaterialTheme.typography.displayMedium,
                        color = TacticalBrass,
                        modifier = Modifier.padding(horizontal = 28.dp, vertical = 8.dp)
                    )
                }
            }

            // Gameplay Controls (only interactive while actively playing)
            if (hud.phase == MatchPhase.PLAYING) {
                // LEFT SIDE CONTROLS: Rotate Left, Rotate Right, and separate FIRE button
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 18.dp, bottom = 18.dp)
                ) {
                    MultiTouchHoldButton(
                        icon = Icons.AutoMirrored.Filled.RotateLeft,
                        label = stringResource(R.string.hud_left),
                        contentDesc = stringResource(R.string.cd_rotate_left),
                        onPressedChanged = {
                            rotateLeft = it
                            pushInput()
                        },
                        size = 68.dp,
                        accentColor = BlueTeam,
                        testTag = "btn_rotate_left"
                    )
                    MultiTouchHoldButton(
                        icon = Icons.AutoMirrored.Filled.RotateRight,
                        label = stringResource(R.string.hud_right),
                        contentDesc = stringResource(R.string.cd_rotate_right),
                        onPressedChanged = {
                            rotateRight = it
                            pushInput()
                        },
                        size = 68.dp,
                        accentColor = BlueTeam,
                        testTag = "btn_rotate_right"
                    )
                    Spacer(Modifier.width(4.dp))
                    MultiTouchFireButton(
                        reloadProgress = hud.reloadProgress,
                        label = stringResource(R.string.hud_fire),
                        contentDesc = stringResource(R.string.cd_fire),
                        onFiringChanged = {
                            firing = it
                            pushInput()
                        },
                        size = 86.dp,
                        testTag = "btn_fire"
                    )
                }

                // RIGHT SIDE CONTROL: Circular vertical movement joystick
                VerticalJoystick(
                    contentDesc = stringResource(R.string.cd_joystick),
                    onAxisChanged = {
                        moveAxis = it
                        pushInput()
                    },
                    outerSize = 138.dp,
                    testTag = "movement_joystick",
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 22.dp, bottom = 14.dp)
                )
            }
        }

        // Pause Overlay
        if (hud.phase == MatchPhase.PAUSED) {
            MatchOverlayDialog(
                title = stringResource(R.string.pause_title),
                subtitle = "${stringResource(R.string.hud_wave)} ${hud.wave}  •  ${stringResource(R.string.hud_score)} ${hud.score}",
                accentColor = TacticalBrass
            ) {
                TacticalButton(
                    text = stringResource(R.string.btn_resume),
                    icon = Icons.Filled.PlayArrow,
                    onClick = onResume,
                    accentColor = TacticalBrass,
                    isPrimary = true,
                    tag = "pause_resume_button"
                )
                Spacer(Modifier.height(10.dp))
                TacticalButton(
                    text = stringResource(R.string.btn_restart),
                    icon = Icons.Filled.Replay,
                    onClick = onRestart,
                    accentColor = BlueTeam,
                    tag = "pause_restart_button"
                )
                Spacer(Modifier.height(10.dp))
                TacticalButton(
                    text = stringResource(R.string.btn_main_menu),
                    icon = Icons.Filled.Home,
                    onClick = onMainMenu,
                    accentColor = RedTeam,
                    tag = "pause_menu_button"
                )
            }
        }

        // Rewarded Respawn Overlay when player tank is destroyed
        if (hud.phase == MatchPhase.PLAYER_DESTROYED) {
            MatchOverlayDialog(
                title = stringResource(R.string.respawn_title),
                subtitle = stringResource(R.string.respawn_subtitle),
                accentColor = RedTeam
            ) {
                when (adUiState) {
                    RewardedAdUiState.Loading, RewardedAdUiState.Showing -> {
                        CircularProgressIndicator(
                            color = TacticalBrass,
                            strokeWidth = 3.dp,
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("respawn_ad_loading")
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.ad_loading_message),
                            style = MaterialTheme.typography.bodyMedium,
                            color = SteelMuted
                        )
                        Spacer(Modifier.height(14.dp))
                    }

                    is RewardedAdUiState.Error -> {
                        Text(
                            text = adUiState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = RedTeam,
                            modifier = Modifier.padding(bottom = 12.dp)
                        )
                        TacticalButton(
                            text = stringResource(R.string.btn_retry_ad),
                            icon = Icons.Filled.PlayArrow,
                            onClick = onWatchAdRespawn,
                            accentColor = TacticalBrass,
                            isPrimary = true,
                            tag = "respawn_retry_ad_button"
                        )
                        Spacer(Modifier.height(10.dp))
                    }

                    RewardedAdUiState.Idle -> {
                        TacticalButton(
                            text = stringResource(R.string.btn_watch_ad_respawn),
                            icon = Icons.Filled.PlayArrow,
                            onClick = onWatchAdRespawn,
                            accentColor = TacticalBrass,
                            isPrimary = true,
                            tag = "respawn_watch_ad_button"
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                }

                TacticalButton(
                    text = stringResource(R.string.btn_restart),
                    icon = Icons.Filled.Replay,
                    onClick = onRestart,
                    accentColor = BlueTeam,
                    tag = "respawn_restart_button"
                )
                Spacer(Modifier.height(10.dp))
                TacticalButton(
                    text = stringResource(R.string.btn_main_menu),
                    icon = Icons.Filled.Home,
                    onClick = onMainMenu,
                    accentColor = SteelMuted,
                    tag = "respawn_menu_button"
                )
            }
        }

        // Victory / Defeat Overlay
        if (hud.phase == MatchPhase.VICTORY || hud.phase == MatchPhase.DEFEAT) {
            val isVictory = hud.phase == MatchPhase.VICTORY
            val accent = if (isVictory) TacticalBrass else RedTeam
            MatchOverlayDialog(
                title = stringResource(if (isVictory) R.string.victory_title else R.string.defeat_title),
                subtitle = stringResource(if (isVictory) R.string.victory_subtitle else R.string.defeat_subtitle),
                accentColor = accent
            ) {
                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SteelVoid.copy(alpha = 0.7f), CutCornerShape(8.dp))
                        .padding(vertical = 10.dp, horizontal = 12.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = stringResource(R.string.final_score),
                            style = MaterialTheme.typography.labelSmall,
                            color = SteelMuted
                        )
                        Text(
                            text = hud.score.toString(),
                            style = MaterialTheme.typography.headlineMedium,
                            color = TacticalBrass
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = stringResource(R.string.wave_reached),
                            style = MaterialTheme.typography.labelSmall,
                            color = SteelMuted
                        )
                        Text(
                            text = hud.wave.toString(),
                            style = MaterialTheme.typography.headlineMedium,
                            color = BlueTeam
                        )
                    }
                }
                if (hud.isNewRecord) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.new_record),
                        style = MaterialTheme.typography.labelMedium,
                        color = OliveSuccess
                    )
                }
                Spacer(Modifier.height(14.dp))
                TacticalButton(
                    text = stringResource(R.string.btn_play_again),
                    icon = Icons.Filled.Replay,
                    onClick = onRestart,
                    accentColor = TacticalBrass,
                    isPrimary = true,
                    tag = "result_play_again_button"
                )
                Spacer(Modifier.height(10.dp))
                TacticalButton(
                    text = stringResource(R.string.btn_main_menu),
                    icon = Icons.Filled.Home,
                    onClick = onMainMenu,
                    accentColor = SteelMuted,
                    tag = "result_menu_button"
                )
            }
        }
    }
}

@Composable
private fun TopHudBar(
    hud: HudSnapshot,
    onPauseClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        // Blue Base HP
        BaseHealthChip(
            label = stringResource(R.string.hud_blue_base),
            hp = hud.blueBaseHp,
            maxHp = hud.blueBaseMaxHp,
            color = BlueTeam,
            modifier = Modifier.weight(1f)
        )

        // Center Score, Wave, Player HP pill
        Surface(
            shape = CutCornerShape(10.dp),
            color = SteelVoid.copy(alpha = 0.78f),
            border = BorderStroke(1.dp, TacticalBrass.copy(alpha = 0.7f))
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                HudStatColumn(stringResource(R.string.hud_wave), hud.wave.toString(), TacticalBrass)
                HudStatColumn(stringResource(R.string.hud_score), hud.score.toString(), SteelText)
                HudStatColumn(
                    stringResource(R.string.hud_hp),
                    "${hud.playerHp.toInt().coerceAtLeast(0)}/${hud.playerMaxHp.toInt()}",
                    if (hud.playerHp / hud.playerMaxHp > 0.35f) OliveSuccess else RedTeam
                )
            }
        }

        // Red Base HP
        BaseHealthChip(
            label = stringResource(R.string.hud_red_base),
            hp = hud.redBaseHp,
            maxHp = hud.redBaseMaxHp,
            color = RedTeam,
            modifier = Modifier.weight(1f)
        )

        // Pause Button (full 48dp touch target)
        Surface(
            shape = CutCornerShape(10.dp),
            color = SteelVoid.copy(alpha = 0.80f),
            border = BorderStroke(1.dp, SteelPanelBorder),
            modifier = Modifier.size(48.dp)
        ) {
            IconButton(
                onClick = onPauseClick,
                modifier = Modifier.testTag("hud_pause_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Pause,
                    contentDescription = stringResource(R.string.cd_pause),
                    tint = TacticalBrass,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

@Composable
private fun BaseHealthChip(
    label: String,
    hp: Float,
    maxHp: Float,
    color: Color,
    modifier: Modifier = Modifier
) {
    val ratio = (hp / maxHp).coerceIn(0f, 1f)
    Surface(
        shape = CutCornerShape(8.dp),
        color = SteelVoid.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.65f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(text = label, style = MaterialTheme.typography.labelSmall, color = color)
                Text(
                    text = "${(ratio * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = SteelText
                )
            }
            Spacer(Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.White.copy(alpha = 0.14f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(ratio)
                        .fillMaxHeight()
                        .background(color)
                )
            }
        }
    }
}

@Composable
private fun HudStatColumn(label: String, value: String, valueColor: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = SteelMuted)
        Text(text = value, style = MaterialTheme.typography.labelLarge, color = valueColor)
    }
}

@Composable
private fun MatchOverlayDialog(
    title: String,
    subtitle: String,
    accentColor: Color,
    content: @Composable () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(SteelVoid.copy(alpha = 0.74f))
            .padding(20.dp)
    ) {
        Surface(
            shape = CutCornerShape(16.dp),
            color = SteelPanel.copy(alpha = 0.96f),
            border = BorderStroke(2.dp, accentColor),
            modifier = Modifier.widthIn(min = 280.dp, max = 380.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.displayMedium,
                    color = accentColor
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = SteelMuted
                )
                Spacer(Modifier.height(16.dp))
                content()
            }
        }
    }
}
