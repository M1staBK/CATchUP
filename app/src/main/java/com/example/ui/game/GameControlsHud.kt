package com.example.ui.game

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.RoundPhase
import com.example.ui.theme.BerryCoral
import com.example.ui.theme.DeepPlumInk
import com.example.ui.theme.MintTurf
import com.example.ui.theme.SunnyMarigold
import com.example.viewmodel.GameMatchUiState
import com.example.viewmodel.MatchMode
import kotlin.math.ceil

@Composable
fun GameControlsHud(
    uiState: GameMatchUiState,
    onMoveInput: (moveX: Float, downHeld: Boolean) -> Unit,
    onJumpChanged: (Boolean) -> Unit,
    onSprintChanged: (Boolean) -> Unit,
    onBuildMove: (dx: Int, dy: Int) -> Unit,
    onBuildRotate: () -> Unit,
    onBuildPlace: () -> Unit,
    onExitMatch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        // TOP STATUS BAR
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                    shadowElevation = 3.dp,
                ) {
                    IconButton(
                        onClick = onExitMatch,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("exit_match_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Leave match",
                            tint = DeepPlumInk,
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = DeepPlumInk.copy(alpha = 0.86f),
                    shadowElevation = 3.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "R${uiState.roundNumber}",
                            style = MaterialTheme.typography.labelLarge,
                            color = SunnyMarigold,
                        )
                        Text(
                            text = when (uiState.phase) {
                                RoundPhase.PARTY_BOX -> "PARTY BOX"
                                RoundPhase.BUILD -> "BUILD!"
                                RoundPhase.COUNTDOWN -> "READY..."
                                RoundPhase.RACE -> "RACE!"
                                RoundPhase.SCORE_TALLY -> "SCORES"
                                else -> "LOBBY"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                        )
                        if (uiState.phaseTimerSec > 0f) {
                            Text(
                                text = "${ceil(uiState.phaseTimerSec).toInt()}s",
                                style = MaterialTheme.typography.labelMedium,
                                color = MintTurf,
                            )
                        }
                        if (uiState.mode != MatchMode.SOLO_BOTS && uiState.roomCode.isNotBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Wifi,
                                    contentDescription = "Wi-Fi room",
                                    tint = MintTurf,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (uiState.pingMs > 0) "${uiState.roomCode} ${uiState.pingMs}ms" else uiState.roomCode,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                )
                            }
                        }
                    }
                }
            }

            // Player Score Chips
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                uiState.players.forEach { p ->
                    val slotColor = when (p.slot) {
                        0 -> BerryCoral
                        1 -> Color(0xFF3A86FF)
                        2 -> MintTurf
                        else -> SunnyMarigold
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                        border = androidx.compose.foundation.BorderStroke(
                            width = if (p.slot == uiState.localSlot) 2.5.dp else 1.5.dp,
                            color = slotColor,
                        ),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(slotColor),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "${p.displayName.take(7)}: ${p.score}",
                                style = MaterialTheme.typography.labelMedium,
                                color = DeepPlumInk,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }

        // BOTTOM CONTROLS: D-PAD (LEFT) & JUMP+SPRINT or PLACE+ROTATE (RIGHT)
        if (uiState.phase == RoundPhase.RACE || uiState.phase == RoundPhase.COUNTDOWN) {
            DpadCluster(
                modifier = Modifier.align(Alignment.BottomStart),
                onMoveInput = onMoveInput,
            )

            Row(
                modifier = Modifier.align(Alignment.BottomEnd),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                HoldActionCircleButton(
                    label = "SPRINT",
                    icon = Icons.Rounded.Bolt,
                    containerColor = SunnyMarigold,
                    contentColor = DeepPlumInk,
                    sizeDp = 72,
                    testTag = "sprint_button",
                    onPressedChanged = onSprintChanged,
                )
                HoldActionCircleButton(
                    label = "JUMP",
                    icon = Icons.Rounded.KeyboardArrowUp,
                    containerColor = BerryCoral,
                    contentColor = Color.White,
                    sizeDp = 86,
                    testTag = "jump_button",
                    onPressedChanged = onJumpChanged,
                )
            }
        } else if (uiState.phase == RoundPhase.BUILD) {
            val localPlayer = uiState.players.firstOrNull { it.slot == uiState.localSlot }
            if (localPlayer != null && !localPlayer.hasPlacedThisRound) {
                BuildDpadCluster(
                    modifier = Modifier.align(Alignment.BottomStart),
                    onStep = onBuildMove,
                )

                Row(
                    modifier = Modifier.align(Alignment.BottomEnd),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = onBuildRotate,
                        modifier = Modifier
                            .height(54.dp)
                            .testTag("rotate_piece_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SunnyMarigold,
                            contentColor = DeepPlumInk,
                        ),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.RotateRight, contentDescription = "Rotate piece")
                        Spacer(Modifier.width(6.dp))
                        Text("Rotate", style = MaterialTheme.typography.labelLarge)
                    }
                    Button(
                        onClick = onBuildPlace,
                        modifier = Modifier
                            .height(58.dp)
                            .testTag("place_piece_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MintTurf,
                            contentColor = Color.White,
                        ),
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = "Place piece")
                        Spacer(Modifier.width(6.dp))
                        Text("Place!", style = MaterialTheme.typography.titleMedium)
                    }
                }
            } else {
                Surface(
                    modifier = Modifier.align(Alignment.BottomCenter),
                    shape = RoundedCornerShape(20.dp),
                    color = DeepPlumInk.copy(alpha = 0.85f),
                ) {
                    Text(
                        text = "Piece placed! Waiting for other cats...",
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DpadCluster(
    onMoveInput: (moveX: Float, downHeld: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var leftActive by remember { mutableStateOf(false) }
    var rightActive by remember { mutableStateOf(false) }
    var downActive by remember { mutableStateOf(false) }

    fun emitDirection() {
        val mx = when {
            leftActive && !rightActive -> -1f
            rightActive && !leftActive -> 1f
            else -> 0f
        }
        onMoveInput(mx, downActive)
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DpadHoldPad(
                icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                contentDescription = "Move Left",
                active = leftActive,
                testTag = "dpad_left",
                onHoldChanged = { held ->
                    leftActive = held
                    emitDirection()
                },
            )
            DpadHoldPad(
                icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = "Move Right",
                active = rightActive,
                testTag = "dpad_right",
                onHoldChanged = { held ->
                    rightActive = held
                    emitDirection()
                },
            )
        }
        Spacer(Modifier.height(6.dp))
        DpadHoldPad(
            icon = Icons.Rounded.KeyboardArrowDown,
            contentDescription = "Crouch or Fast Fall",
            active = downActive,
            testTag = "dpad_down",
            onHoldChanged = { held ->
                downActive = held
                emitDirection()
            },
        )
    }
}

@Composable
private fun DpadHoldPad(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    active: Boolean,
    testTag: String,
    onHoldChanged: (Boolean) -> Unit,
) {
    Box(
        modifier = Modifier
            .size(60.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(
                if (active) BerryCoral.copy(alpha = 0.92f)
                else DeepPlumInk.copy(alpha = 0.68f)
            )
            .border(
                width = 2.dp,
                color = Color.White.copy(alpha = 0.75f),
                shape = RoundedCornerShape(18.dp),
            )
            .pointerInput(Unit) {
                awaitEachGesture {
                    while (true) {
                        val event = awaitPointerEvent()
                        val anyPressed = event.changes.any { it.pressed }
                        onHoldChanged(anyPressed)
                        if (!anyPressed) break
                    }
                }
            }
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(34.dp),
        )
    }
}

@Composable
private fun HoldActionCircleButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    containerColor: Color,
    contentColor: Color,
    sizeDp: Int,
    testTag: String,
    onPressedChanged: (Boolean) -> Unit,
) {
    var pressed by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(if (pressed) containerColor.copy(alpha = 1f) else containerColor.copy(alpha = 0.88f))
            .border(
                width = if (pressed) 4.dp else 2.5.dp,
                color = Color.White,
                shape = CircleShape,
            )
            .pointerInput(Unit) {
                awaitEachGesture {
                    while (true) {
                        val event = awaitPointerEvent()
                        val anyPressed = event.changes.any { it.pressed }
                        pressed = anyPressed
                        onPressedChanged(anyPressed)
                        if (!anyPressed) break
                    }
                }
            }
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(28.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun BuildDpadCluster(
    onStep: (dx: Int, dy: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            onClick = { onStep(0, -1) },
            shape = RoundedCornerShape(14.dp),
            color = DeepPlumInk.copy(alpha = 0.78f),
            modifier = Modifier.size(48.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.KeyboardArrowUp, "Cursor Up", tint = Color.White)
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                onClick = { onStep(-1, 0) },
                shape = RoundedCornerShape(14.dp),
                color = DeepPlumInk.copy(alpha = 0.78f),
                modifier = Modifier.size(48.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Cursor Left", tint = Color.White)
                }
            }
            Surface(
                onClick = { onStep(0, 1) },
                shape = RoundedCornerShape(14.dp),
                color = DeepPlumInk.copy(alpha = 0.78f),
                modifier = Modifier.size(48.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.KeyboardArrowDown, "Cursor Down", tint = Color.White)
                }
            }
            Surface(
                onClick = { onStep(1, 0) },
                shape = RoundedCornerShape(14.dp),
                color = DeepPlumInk.copy(alpha = 0.78f),
                modifier = Modifier.size(48.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Cursor Right", tint = Color.White)
                }
            }
        }
    }
}
