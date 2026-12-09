package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CatAnimState
import com.example.model.CatProfile
import com.example.model.UserProfile
import com.example.ui.game.drawModularCat
import com.example.ui.theme.BerryCoral
import com.example.ui.theme.DeepPlumInk
import com.example.ui.theme.MintTurf
import com.example.ui.theme.SkyLagoon
import com.example.ui.theme.SunnyMarigold
import com.example.ui.theme.WonderCream
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(
    userProfile: UserProfile?,
    activeCat: CatProfile,
    isSignedIn: Boolean,
    onHostWifi: () -> Unit,
    onJoinWifi: () -> Unit,
    onPlayBots: () -> Unit,
    onOpenCatStudio: () -> Unit,
    onOpenSignIn: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var animClock by remember { mutableFloatStateOf(0f) }
    var previewAnim by remember { mutableStateOf(CatAnimState.IDLE) }

    LaunchedEffect(Unit) {
        while (true) {
            animClock += 0.016f
            delay(16)
        }
    }

    LaunchedEffect(previewAnim) {
        if (previewAnim != CatAnimState.IDLE) {
            delay(750)
            previewAnim = CatAnimState.IDLE
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Image(
            painter = painterResource(id = R.drawable.img_home_hero),
            contentDescription = "CATchUP Home backdrop",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            WonderCream.copy(alpha = 0.78f),
                            WonderCream.copy(alpha = 0.92f),
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 20.dp, vertical = 14.dp),
        ) {
            // Top Header Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "CATchUP!",
                        style = MaterialTheme.typography.displayMedium,
                        color = BerryCoral,
                    )
                    Spacer(Modifier.width(12.dp))
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = SunnyMarigold.copy(alpha = 0.25f),
                    ) {
                        Text(
                            text = userProfile?.displayName ?: "WhiskerAce",
                            style = MaterialTheme.typography.labelLarge,
                            color = DeepPlumInk,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StatBadge(
                        icon = Icons.Rounded.EmojiEvents,
                        label = "${userProfile?.wins ?: 0} Wins",
                        tint = SunnyMarigold,
                    )
                    StatBadge(
                        label = "${userProfile?.totalCoins ?: 0} Coins",
                        tint = MintTurf,
                    )
                    StatBadge(
                        label = "${userProfile?.trapKills ?: 0} Trap KOs",
                        tint = BerryCoral,
                    )
                    if (isSignedIn) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            shadowElevation = 2.dp,
                        ) {
                            IconButton(
                                onClick = onSignOut,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("sign_out_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                                    contentDescription = "Sign out",
                                    tint = DeepPlumInk,
                                )
                            }
                        }
                    } else {
                        Button(
                            onClick = onOpenSignIn,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                contentColor = DeepPlumInk,
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("optional_sign_in_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccountCircle,
                                contentDescription = "Optional Google Sign-In",
                                tint = BerryCoral,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Google Sync", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Main Split Dashboard
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                // Left Cat Showcase Stage
                Surface(
                    modifier = Modifier
                        .weight(0.95f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(28.dp))
                        .clickable { previewAnim = CatAnimState.GOAL }
                        .testTag("home_cat_preview"),
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                    shadowElevation = 6.dp,
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = activeCat.name,
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = DeepPlumInk,
                                )
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = SkyLagoon.copy(alpha = 0.14f),
                                ) {
                                    Text(
                                        text = "${activeCat.shapeEnum().label} • ${activeCat.furEnum().label}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = DeepPlumInk,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                            }

                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            ) {
                                // Stage ledge
                                drawRoundRect(
                                    color = MintTurf,
                                    topLeft = androidx.compose.ui.geometry.Offset(size.width * 0.15f, size.height * 0.78f),
                                    size = androidx.compose.ui.geometry.Size(size.width * 0.70f, 18f),
                                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(9f, 9f),
                                )
                                drawModularCat(
                                    cat = activeCat,
                                    centerX = size.width / 2f,
                                    bottomY = size.height * 0.79f,
                                    scale = 2.65f,
                                    facingRight = true,
                                    animState = previewAnim,
                                    animTime = animClock,
                                )
                            }

                            Text(
                                text = "Tap cat to pounce • ${activeCat.outfitEnum().label}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                // Right 2x2 Action Grid
                Column(
                    modifier = Modifier
                        .weight(1.35f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        HomeActionTile(
                            title = "Host Wi-Fi Party",
                            subtitle = "Create room code & broadcast locally",
                            icon = Icons.Rounded.WifiTethering,
                            containerColor = BerryCoral,
                            contentColor = Color.White,
                            testTag = "host_wifi_button",
                            onClick = onHostWifi,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                        HomeActionTile(
                            title = "Join Wi-Fi / Code",
                            subtitle = "Local matchmaking or 6-char code",
                            icon = Icons.Rounded.Groups,
                            containerColor = MintTurf,
                            contentColor = Color.White,
                            testTag = "join_wifi_button",
                            onClick = onJoinWifi,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        HomeActionTile(
                            title = "Solo vs. Bots",
                            subtitle = "Instant Party Box match with AI cats",
                            icon = Icons.Rounded.SmartToy,
                            containerColor = SunnyMarigold,
                            contentColor = DeepPlumInk,
                            testTag = "play_bots_button",
                            onClick = onPlayBots,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                        HomeActionTile(
                            title = "Cat Studio",
                            subtitle = "Ears, tails, fur, shapes & outfits",
                            icon = Icons.Rounded.Brush,
                            containerColor = SkyLagoon,
                            contentColor = Color.White,
                            testTag = "cat_studio_button",
                            onClick = onOpenCatStudio,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatBadge(
    label: String,
    tint: Color,
    icon: ImageVector? = null,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
            } else {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(tint),
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = DeepPlumInk,
            )
        }
    }
}

@Composable
private fun HomeActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = containerColor,
        shadowElevation = 6.dp,
        modifier = modifier.testTag(testTag),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(18.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.White.copy(alpha = 0.24f),
                modifier = Modifier.size(46.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = contentColor,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = contentColor,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = contentColor.copy(alpha = 0.9f),
                )
            }
        }
    }
}
