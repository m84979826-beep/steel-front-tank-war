package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.BlueTeam
import com.example.ui.theme.RedTeam
import com.example.ui.theme.SteelPanel
import com.example.ui.theme.SteelPanelBorder
import com.example.ui.theme.SteelText
import com.example.ui.theme.SteelVoid
import com.example.ui.theme.TacticalBrass
import kotlin.math.abs

/**
 * Chamfered military action button with strong tactile contrast and ripple feedback.
 */
@Composable
fun TacticalButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = TacticalBrass,
    isPrimary: Boolean = false,
    tag: String = ""
) {
    val shape = CutCornerShape(topStart = 12.dp, bottomEnd = 12.dp, topEnd = 4.dp, bottomStart = 4.dp)
    val bgBrush = if (isPrimary) {
        Brush.horizontalGradient(
            listOf(BlueTeam, Color(0xFF1F66C4))
        )
    } else {
        Brush.horizontalGradient(
            listOf(SteelPanel.copy(alpha = 0.94f), Color(0xFF161E27).copy(alpha = 0.94f))
        )
    }
    val borderColor = if (isPrimary) TacticalBrass else accentColor.copy(alpha = 0.65f)
    val contentColor = if (isPrimary) Color.White else SteelText

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(58.dp)
            .then(if (tag.isNotEmpty()) Modifier.testTag(tag) else Modifier)
            .clip(shape)
            .background(bgBrush)
            .border(BorderStroke(1.5.dp, borderColor), shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = accentColor),
                onClick = onClick
            )
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .size(4.dp, 28.dp)
                    .background(if (isPrimary) TacticalBrass else accentColor)
            )
            Spacer(Modifier.width(14.dp))
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isPrimary) TacticalBrass else accentColor,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(14.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor
            )
        }
    }
}

/**
 * Multi-touch friendly hold button used for left/right tank rotation.
 * Each control tracks its own pointer lifecycle independently so simultaneous
 * rotate + fire + joystick input works cleanly on Android touchscreens.
 */
@Composable
fun MultiTouchHoldButton(
    icon: ImageVector,
    label: String,
    contentDesc: String,
    onPressedChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 68.dp,
    accentColor: Color = BlueTeam,
    testTag: String = ""
) {
    var pressed by remember { mutableStateOf(false) }
    val currentCallback by rememberUpdatedState(onPressedChanged)

    Surface(
        shape = CutCornerShape(14.dp),
        color = if (pressed) accentColor.copy(alpha = 0.72f) else SteelVoid.copy(alpha = 0.62f),
        border = BorderStroke(
            width = if (pressed) 2.5.dp else 1.5.dp,
            color = if (pressed) TacticalBrass else accentColor.copy(alpha = 0.78f)
        ),
        modifier = modifier
            .size(size)
            .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier)
            .semantics { contentDescription = contentDesc }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    currentCallback(true)
                    try {
                        do {
                            val event = awaitPointerEvent()
                            val tracked = event.changes.firstOrNull { it.id == down.id }
                            if (tracked == null || !tracked.pressed) break
                            tracked.consume()
                        } while (true)
                    } finally {
                        pressed = false
                        currentCallback(false)
                    }
                }
            }
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxSize()
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(30.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (pressed) Color.White else SteelText.copy(alpha = 0.85f)
            )
        }
    }
}

/**
 * Large multi-touch FIRE trigger button with live circular cannon reload arc.
 */
@Composable
fun MultiTouchFireButton(
    reloadProgress: Float,
    label: String,
    contentDesc: String,
    onFiringChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 84.dp,
    testTag: String = "btn_fire"
) {
    var pressed by remember { mutableStateOf(false) }
    val currentCallback by rememberUpdatedState(onFiringChanged)
    val clampedReload = reloadProgress.coerceIn(0f, 1f)
    val isReady = clampedReload >= 0.99f

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .testTag(testTag)
            .semantics { contentDescription = contentDesc }
            .clip(CircleShape)
            .background(
                if (pressed) RedTeam.copy(alpha = 0.88f)
                else if (isReady) RedTeam.copy(alpha = 0.62f)
                else SteelVoid.copy(alpha = 0.72f)
            )
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    currentCallback(true)
                    try {
                        do {
                            val event = awaitPointerEvent()
                            val tracked = event.changes.firstOrNull { it.id == down.id }
                            if (tracked == null || !tracked.pressed) break
                            tracked.consume()
                        } while (true)
                    } finally {
                        pressed = false
                        currentCallback(false)
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(4.dp)) {
            drawCircle(
                color = Color.White.copy(alpha = 0.22f),
                style = Stroke(width = 4.dp.toPx())
            )
            drawArc(
                color = if (isReady) TacticalBrass else RedTeam.copy(alpha = 0.9f),
                startAngle = -90f,
                sweepAngle = clampedReload * 360f,
                useCenter = false,
                style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round),
                topLeft = Offset.Zero,
                size = Size(this.size.width, this.size.height)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = Color.White
        )
    }
}

/**
 * Multi-touch edge-triggered button for the player-exclusive special explosive weapon.
 * Fires exactly once per tap (never continuously drains ammo when held).
 */
@Composable
fun MultiTouchExplosiveButton(
    ammo: Int,
    maxAmmo: Int,
    ready: Boolean,
    label: String,
    contentDesc: String,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    testTag: String = "btn_fire_explosive"
) {
    var pressed by remember { mutableStateOf(false) }
    val currentCallback by rememberUpdatedState(onTap)
    val hasAmmo = ammo > 0
    val fillAlpha = when {
        pressed && hasAmmo -> 0.92f
        hasAmmo && ready -> 0.72f
        hasAmmo -> 0.48f
        else -> 0.42f
    }
    val borderColor = when {
        pressed && hasAmmo -> Color.White
        hasAmmo -> TacticalBrass
        else -> SteelPanelBorder
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .testTag(testTag)
            .semantics { contentDescription = contentDesc }
            .clip(CircleShape)
            .background(
                if (hasAmmo) Color(0xFFD84315).copy(alpha = fillAlpha)
                else SteelVoid.copy(alpha = 0.72f)
            )
            .border(BorderStroke(if (pressed) 2.5.dp else 2.dp, borderColor), CircleShape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    currentCallback()
                    try {
                        do {
                            val event = awaitPointerEvent()
                            val tracked = event.changes.firstOrNull { it.id == down.id }
                            if (tracked == null || !tracked.pressed) break
                            tracked.consume()
                        } while (true)
                    } finally {
                        pressed = false
                    }
                }
            }
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (hasAmmo) Color.White else SteelText.copy(alpha = 0.55f)
            )
            Text(
                text = "$ammo/$maxAmmo",
                style = MaterialTheme.typography.labelLarge,
                color = if (hasAmmo) Color(0xFFFFE082) else RedTeam
            )
        }
    }
}

/**
 * Circular vertical movement joystick for the right thumb:
 * - Drag up: move forward (+1f)
 * - Drag down: reverse (-1f)
 * - Release: snaps smoothly back to center (0f)
 */
@Composable
fun VerticalJoystick(
    contentDesc: String,
    onAxisChanged: (Float) -> Unit,
    modifier: Modifier = Modifier,
    outerSize: Dp = 136.dp,
    testTag: String = "movement_joystick"
) {
    var knobOffsetY by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    val currentCallback by rememberUpdatedState(onAxisChanged)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(outerSize)
            .testTag(testTag)
            .semantics { contentDescription = contentDesc }
            .pointerInput(Unit) {
                val maxTravelPx = (size.height * 0.34f).coerceAtLeast(1f)
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val centerY = size.height * 0.5f
                    isDragging = true
                    fun updateFromY(py: Float) {
                        val raw = (py - centerY).coerceIn(-maxTravelPx, maxTravelPx)
                        knobOffsetY = raw
                        // Drag up = negative dy -> positive forward throttle
                        val normalized = (-raw / maxTravelPx).coerceIn(-1f, 1f)
                        val deadzoned = if (abs(normalized) < 0.08f) 0f else normalized
                        currentCallback(deadzoned)
                    }
                    updateFromY(down.position.y)
                    try {
                        do {
                            val event = awaitPointerEvent()
                            val tracked = event.changes.firstOrNull { it.id == down.id }
                            if (tracked == null || !tracked.pressed) break
                            updateFromY(tracked.position.y)
                            tracked.consume()
                        } while (true)
                    } finally {
                        isDragging = false
                        knobOffsetY = 0f
                        currentCallback(0f)
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = size.minDimension * 0.5f
            val center = Offset(size.width * 0.5f, size.height * 0.5f)
            // Outer circular housing
            drawCircle(
                color = SteelVoid.copy(alpha = 0.62f),
                radius = radius
            )
            drawCircle(
                color = if (isDragging) TacticalBrass else BlueTeam.copy(alpha = 0.72f),
                radius = radius - 2.dp.toPx(),
                style = Stroke(width = 2.dp.toPx())
            )
            // Vertical track guide
            drawLine(
                color = Color.White.copy(alpha = 0.22f),
                start = Offset(center.x, center.y - radius * 0.62f),
                end = Offset(center.x, center.y + radius * 0.62f),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round
            )
            // Center neutral tick
            drawLine(
                color = TacticalBrass.copy(alpha = 0.55f),
                start = Offset(center.x - 14.dp.toPx(), center.y),
                end = Offset(center.x + 14.dp.toPx(), center.y),
                strokeWidth = 2.dp.toPx()
            )
            // Movable control knob
            val knobY = center.y + knobOffsetY
            val knobRadius = radius * 0.36f
            drawCircle(
                color = if (isDragging) BlueTeam.copy(alpha = 0.92f) else SteelPanel.copy(alpha = 0.92f),
                radius = knobRadius,
                center = Offset(center.x, knobY)
            )
            drawCircle(
                color = if (isDragging) TacticalBrass else Color.White.copy(alpha = 0.72f),
                radius = knobRadius,
                center = Offset(center.x, knobY),
                style = Stroke(width = 2.5.dp.toPx())
            )
        }
        Icon(
            imageVector = Icons.Filled.KeyboardArrowUp,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.72f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 6.dp)
                .size(20.dp)
        )
        Icon(
            imageVector = Icons.Filled.KeyboardArrowDown,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.72f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 6.dp)
                .size(20.dp)
        )
    }
}
