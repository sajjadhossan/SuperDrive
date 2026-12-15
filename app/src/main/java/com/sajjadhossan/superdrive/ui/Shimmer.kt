package com.sajjadhossan.superdrive.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.dp

/**
 * Animated shimmer placeholder used while content loads, so screens show a
 * skeleton of the real layout instead of a bare spinner.
 */
@Composable
fun ShimmerBox(modifier: Modifier = Modifier, shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(12.dp)) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val alpha by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.7f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "shimmer-alpha",
    )
    val base = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.18f)
        .compositeOver(MaterialTheme.colorScheme.surfaceVariant)
    androidx.compose.foundation.layout.Box(
        modifier = modifier.clip(shape).background(base.copy(alpha = alpha)),
    )
}

/** Skeleton rows matching the list-item layout of a loading screen. */
@Composable
fun ShimmerList(rows: Int = 4, avatar: Boolean = true) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(rows) {
            Row(modifier = Modifier.fillMaxWidth().height(56.dp)) {
                if (avatar) {
                    ShimmerBox(Modifier.size(44.dp), CircleShape)
                    Spacer(Modifier.width(12.dp))
                }
                Column(Modifier.fillMaxWidth()) {
                    ShimmerBox(Modifier.fillMaxWidth(0.6f).height(14.dp))
                    Spacer(Modifier.height(8.dp))
                    ShimmerBox(Modifier.fillMaxWidth(0.35f).height(10.dp))
                }
            }
        }
    }
}

/** Skeleton grid matching a media-gallery loading state. */
@Composable
fun ShimmerGrid(cells: Int = 6) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(2) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(cells / 2) {
                    ShimmerBox(
                        Modifier.weight(1f).height(84.dp),
                        RoundedCornerShape(12.dp),
                    )
                }
            }
        }
    }
}
