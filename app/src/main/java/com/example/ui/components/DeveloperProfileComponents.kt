package com.example.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.StudioVisuals
import com.example.ui.theme.springPressScale

object DeveloperCredits {
    const val NAME = "Sheshmani Singh"
    const val INSTAGRAM_HANDLE = "smsingh1000"
    const val INSTAGRAM_URL = "https://www.instagram.com/smsingh1000/"
}

@Composable
fun DeveloperInfoDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val instaInteraction = remember { MutableInteractionSource() }

    val pulseTransition = rememberInfiniteTransition(label = "dev_insta_pulse")
    val iconScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dev_insta_icon_scale"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("developer_info_dialog"),
        icon = {
            Image(
                painter = painterResource(R.drawable.proimage_vibrant_icon_1798705005053),
                contentDescription = "ProImage Studio icon",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(62.dp)
                    .shadow(
                        elevation = 10.dp,
                        shape = RoundedCornerShape(18.dp),
                        spotColor = StudioVisuals.PrismMid.copy(alpha = 0.55f)
                    )
                    .clip(RoundedCornerShape(18.dp))
            )
        },
        title = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "ProImage Studio",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Verified,
                        contentDescription = null,
                        tint = StudioVisuals.InstagramAccent,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Developed by ${DeveloperCredits.NAME}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Read-only animated Developer + Instagram Card
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .springPressScale(instaInteraction, 0.96f)
                        .testTag("developer_instagram_link_card")
                        .clickable(
                            interactionSource = instaInteraction,
                            indication = ripple(),
                            onClick = { openInstagramProfile(context, DeveloperCredits.INSTAGRAM_HANDLE) }
                        ),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.5.dp, StudioVisuals.InstagramGradient)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .graphicsLayer {
                                    scaleX = iconScale
                                    scaleY = iconScale
                                }
                                .shadow(
                                    elevation = 6.dp,
                                    shape = RoundedCornerShape(13.dp),
                                    spotColor = StudioVisuals.InstagramAccent.copy(alpha = 0.5f)
                                )
                                .clip(RoundedCornerShape(13.dp))
                                .background(StudioVisuals.InstagramGradient),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CameraAlt,
                                contentDescription = "Instagram",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = DeveloperCredits.NAME,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AlternateEmail,
                                    contentDescription = null,
                                    tint = StudioVisuals.InstagramAccent,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = DeveloperCredits.INSTAGRAM_HANDLE,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StudioVisuals.InstagramAccent,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = "Open Instagram profile",
                            tint = StudioVisuals.InstagramAccent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Follow button
                Button(
                    onClick = { openInstagramProfile(context, DeveloperCredits.INSTAGRAM_HANDLE) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("follow_instagram_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StudioVisuals.InstagramAccent,
                        contentColor = Color.White
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CameraAlt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Follow on Instagram")
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(StudioVisuals.BrandPrismGradient),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                    Text(
                        text = "60 Tools • Ad-Free • Offline-First",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("close_developer_dialog_button")
            ) {
                Text("Close")
            }
        }
    )
}

fun openInstagramProfile(context: Context, rawHandle: String) {
    val clean = rawHandle.trim()
        .removePrefix("https://www.instagram.com/")
        .removePrefix("https://instagram.com/")
        .removePrefix("http://instagram.com/")
        .removePrefix("@")
        .trimEnd('/')
        .substringBefore('?')
    if (clean.isBlank()) return

    val webUri = Uri.parse("https://www.instagram.com/$clean/")
    val intent = Intent(Intent.ACTION_VIEW, webUri).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "Instagram: @$clean", Toast.LENGTH_SHORT).show()
    }
}
