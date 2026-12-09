package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Dangerous
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.CatAnimState
import com.example.model.PieceType
import com.example.model.RoundPhase
import com.example.ui.game.GameArenaCanvas
import com.example.ui.game.GameControlsHud
import com.example.ui.game.drawModularCat
import com.example.ui.theme.BerryCoral
import com.example.ui.theme.DeepPlumInk
import com.example.ui.theme.MintTurf
import com.example.ui.theme.SunnyMarigold
import com.example.viewmodel.GameMatchUiState
import com.example.viewmodel.MatchMode
import kotlinx.coroutines.delay
import kotlin.math.ceil

@Composable
fun GameArenaScreen(
    uiState: GameMatchUiState,
    onMoveInput: (moveX: Float, downHeld: Boolean) -> Unit,
    onJumpChanged: (Boolean) -> Unit,
    onSprintChanged: (Boolean) -> Unit,
    onPickPiece: (PieceType) -> Unit,
    onBuildMove: (dx: Int, dy: Int) -> Unit,
    onBuildGridTap: (gx: Int, gy: Int) -> Unit,
    onBuildRotate: () -> Unit,
    onBuildPlace: () -> Unit,
    onAdvanceScoreTally: () -> Unit,
    onPlayAgain: () -> Unit,
    onMatchFinishedStats: (won: Boolean, coins: Int, trapKills: Int) -> Unit,
    onExitMatch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onExitMatch() }

    LaunchedEffect(uiState.phase) {
        if (uiState.phase == RoundPhase.MATCH_OVER && !uiState.statsRecordedForMatch) {
            val localP = uiState.players.firstOrNull { it.slot == uiState.localSlot }
            val topScore = uiState.players.maxOfOrNull { it.score } ?: 0
            val won = localP != null && localP.score == topScore && topScore > 0
            val totalCoins = localP?.coinsCollected ?: 0
            val kills = (localP?.roundBreakdown?.trapKillPoints ?: 0) / 15
            onMatchFinishedStats(won, totalCoins, kills)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        GameArenaCanvas(
            uiState = uiState,
            onGridTapPlace = { gx, gy ->
                onBuildGridTap(gx, gy)
            },
        )

        GameControlsHud(
            uiState = uiState,
            onMoveInput = onMoveInput,
            onJumpChanged = onJumpChanged,
            onSprintChanged = onSprintChanged,
            onBuildMove = onBuildMove,
            onBuildRotate = onBuildRotate,
            onBuildPlace = onBuildPlace,
            onExitMatch = onExitMatch,
        )

        when (uiState.phase) {
            RoundPhase.PARTY_BOX -> {
                PartyBoxOverlay(
                    uiState = uiState,
                    onPickPiece = onPickPiece,
                )
            }
            RoundPhase.COUNTDOWN -> {
                CountdownOverlay(secondsLeft = uiState.phaseTimerSec)
            }
            RoundPhase.SCORE_TALLY -> {
                ScoreTallyOverlay(
                    uiState = uiState,
                    onContinue = onAdvanceScoreTally,
                )
            }
            RoundPhase.MATCH_OVER -> {
                VictoryPodiumOverlay(
                    uiState = uiState,
                    onPlayAgain = onPlayAgain,
                    onExit = onExitMatch,
                )
            }
            else -> Unit
        }
    }
}

@Composable
private fun PartyBoxOverlay(
    uiState: GameMatchUiState,
    onPickPiece: (PieceType) -> Unit,
) {
    val localPlayer = uiState.players.firstOrNull { it.slot == uiState.localSlot }
    val picked = localPlayer?.draftedPiece

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DeepPlumInk.copy(alpha = 0.48f)),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth(0.84f)
                .padding(16.dp),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Inventory2, null, tint = BerryCoral, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Party Box — Pick a Piece!",
                            style = MaterialTheme.typography.headlineMedium,
                            color = DeepPlumInk,
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SunnyMarigold,
                    ) {
                        Text(
                            text = "${ceil(uiState.phaseTimerSec).toInt()}s",
                            style = MaterialTheme.typography.titleMedium,
                            color = DeepPlumInk,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    uiState.partyBoxOptions.forEachIndexed { idx, piece ->
                        val isSelected = picked == piece
                        val cardColor = when {
                            piece.isBomb -> Color(0xFFFFE5EC)
                            piece.isHazard -> Color(0xFFFFF0F3)
                            else -> Color(0xFFE8FBF8)
                        }
                        val accentColor = when {
                            piece.isBomb -> BerryCoral
                            piece.isHazard -> Color(0xFFE63946)
                            else -> MintTurf
                        }
                        Surface(
                            onClick = { onPickPiece(piece) },
                            shape = RoundedCornerShape(18.dp),
                            color = cardColor,
                            border = BorderStroke(
                                width = if (isSelected) 3.5.dp else 1.5.dp,
                                color = if (isSelected) BerryCoral else accentColor.copy(alpha = 0.6f),
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(132.dp)
                                .testTag("party_box_item_$idx"),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Icon(
                                    imageVector = when {
                                        piece.isBomb -> Icons.Rounded.LocalFireDepartment
                                        piece.isHazard -> Icons.Rounded.Dangerous
                                        else -> Icons.Rounded.ViewInAr
                                    },
                                    contentDescription = piece.title,
                                    tint = accentColor,
                                    modifier = Modifier.size(34.dp),
                                )
                                Text(
                                    text = piece.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = DeepPlumInk,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = when {
                                        piece.isBomb -> "Destroys traps"
                                        piece.isHazard -> "Hazard Trap"
                                        else -> "${piece.widthTiles}x${piece.heightTiles} Platform"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CountdownOverlay(secondsLeft: Float) {
    val label = when {
        secondsLeft > 1.6f -> "3"
        secondsLeft > 0.8f -> "2"
        secondsLeft > 0.25f -> "1"
        else -> "MEOW!"
    }
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = DeepPlumInk.copy(alpha = 0.85f),
            shadowElevation = 10.dp,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.displayLarge,
                color = SunnyMarigold,
                modifier = Modifier.padding(horizontal = 36.dp, vertical = 16.dp),
            )
        }
    }
}

@Composable
private fun ScoreTallyOverlay(
    uiState: GameMatchUiState,
    onContinue: () -> Unit,
) {
    val isHost = uiState.mode != MatchMode.WIFI_CLIENT
    val tooEasy = uiState.players.any { it.roundBreakdown.tooEasyCanceled }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DeepPlumInk.copy(alpha = 0.56f)),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth(0.76f)
                .padding(16.dp),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = if (tooEasy) "TOO EASY! No Goal Points!" else "Round ${uiState.roundNumber} Standings",
                    style = MaterialTheme.typography.headlineMedium,
                    color = if (tooEasy) BerryCoral else DeepPlumInk,
                )
                Spacer(Modifier.height(12.dp))

                uiState.players.sortedByDescending { it.score }.forEach { p ->
                    val b = p.roundBreakdown
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = p.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = DeepPlumInk,
                            )
                            Text(
                                text = "${p.score} / ${uiState.targetScore} (+${b.total})",
                                style = MaterialTheme.typography.labelLarge,
                                color = MintTurf,
                            )
                        }
                        Spacer(Modifier.height(3.dp))
                        LinearProgressIndicator(
                            progress = { (p.score.toFloat() / uiState.targetScore.toFloat()).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(10.dp),
                            color = BerryCoral,
                            trackColor = SunnyMarigold.copy(alpha = 0.25f),
                        )
                    }
                }

                if (isHost) {
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = onContinue,
                        colors = ButtonDefaults.buttonColors(containerColor = BerryCoral, contentColor = Color.White),
                        modifier = Modifier.height(48.dp).testTag("next_round_button"),
                    ) {
                        Text("Next Round (${ceil(uiState.phaseTimerSec).toInt()}s)")
                    }
                }
            }
        }
    }
}

@Composable
private fun VictoryPodiumOverlay(
    uiState: GameMatchUiState,
    onPlayAgain: () -> Unit,
    onExit: () -> Unit,
) {
    val sorted = uiState.players.sortedByDescending { it.score }
    val winner = sorted.firstOrNull()
    var animClock by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        while (true) {
            animClock += 0.016f
            delay(16)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DeepPlumInk.copy(alpha = 0.65f)),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(30.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 14.dp,
            modifier = Modifier.fillMaxWidth(0.76f),
        ) {
            Row(
                modifier = Modifier.padding(24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                if (winner != null) {
                    Column(
                        modifier = Modifier.weight(0.9f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(Icons.Rounded.EmojiEvents, null, tint = SunnyMarigold, modifier = Modifier.size(40.dp))
                        Canvas(modifier = Modifier.size(135.dp)) {
                            drawModularCat(
                                cat = winner.catProfile,
                                centerX = size.width / 2f,
                                bottomY = size.height * 0.84f,
                                scale = 2.2f,
                                facingRight = true,
                                animState = CatAnimState.GOAL,
                                animTime = animClock,
                            )
                        }
                        Text(
                            text = "${winner.displayName} Wins!",
                            style = MaterialTheme.typography.headlineMedium,
                            color = BerryCoral,
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1.1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = MintTurf)
                        Spacer(Modifier.width(6.dp))
                        Text("Final Match Podium", style = MaterialTheme.typography.titleLarge, color = DeepPlumInk)
                    }
                    sorted.forEachIndexed { rank, p ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (rank == 0) SunnyMarigold.copy(alpha = 0.24f) else MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("#${rank + 1} ${p.displayName}", style = MaterialTheme.typography.titleMedium, color = DeepPlumInk)
                                Text("${p.score} pts", style = MaterialTheme.typography.labelLarge, color = BerryCoral)
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (uiState.mode != MatchMode.WIFI_CLIENT) {
                            Button(
                                onClick = onPlayAgain,
                                colors = ButtonDefaults.buttonColors(containerColor = BerryCoral, contentColor = Color.White),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("play_again_button"),
                            ) {
                                Icon(Icons.Rounded.Replay, null)
                                Spacer(Modifier.width(6.dp))
                                Text("Rematch")
                            }
                        }
                        OutlinedButton(
                            onClick = onExit,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("podium_home_button"),
                        ) {
                            Text("Back to Hub")
                        }
                    }
                }
            }
        }
    }
}
