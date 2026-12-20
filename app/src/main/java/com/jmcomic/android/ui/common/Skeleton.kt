package com.jmcomic.android.ui.common

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private @Composable
fun shimmerAlpha(): Float {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.75f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "skeletonAlpha",
    )
    return alpha
}

@Composable
fun SkeletonBox(modifier: Modifier = Modifier, shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(6.dp)) {
    Box(
        modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = shimmerAlpha() * 0.18f)),
    )
}

/** 列表首屏骨架：与真实三列格子的尺寸一致，避免加载完成时跳动。 */
@Composable
fun SkeletonBookGrid(
    rows: Int = 3,
    modifier: Modifier = Modifier,
) {
    val columns = bookGridColumns()
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        userScrollEnabled = false,
    ) {
        items(rows * columns) {
            Column {
                SkeletonBox(Modifier.fillMaxWidth().aspectRatio(0.72f))
                Spacer(Modifier.height(6.dp))
                SkeletonBox(Modifier.fillMaxWidth(0.85f).height(12.dp))
                Spacer(Modifier.height(4.dp))
                SkeletonBox(Modifier.fillMaxWidth(0.5f).height(10.dp))
            }
        }
    }
}

@Composable
fun SkeletonRows(rows: Int = 8, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
        repeat(rows) {
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                SkeletonBox(Modifier.size(40.dp), shape = RoundedCornerShape(20.dp))
                Column(Modifier.padding(start = 12.dp).fillMaxWidth()) {
                    SkeletonBox(Modifier.fillMaxWidth(0.35f).height(12.dp))
                    Spacer(Modifier.height(6.dp))
                    SkeletonBox(Modifier.fillMaxWidth(0.9f).height(10.dp))
                    Spacer(Modifier.height(4.dp))
                    SkeletonBox(Modifier.fillMaxWidth(0.6f).height(10.dp))
                }
            }
        }
    }
}

@Composable
fun SkeletonDetail(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().padding(16.dp)) {
        Row {
            SkeletonBox(Modifier.size(width = 140.dp, height = 196.dp))
            Column(Modifier.padding(start = 12.dp).fillMaxWidth()) {
                SkeletonBox(Modifier.fillMaxWidth(0.8f).height(22.dp))
                Spacer(Modifier.height(10.dp))
                SkeletonBox(Modifier.fillMaxWidth(0.5f).height(14.dp))
                Spacer(Modifier.height(6.dp))
                SkeletonBox(Modifier.fillMaxWidth(0.35f).height(14.dp))
            }
        }
        Spacer(Modifier.height(20.dp))
        SkeletonBox(Modifier.fillMaxWidth().height(40.dp))
        Spacer(Modifier.height(16.dp))
        repeat(3) {
            SkeletonBox(Modifier.fillMaxWidth().height(14.dp))
            Spacer(Modifier.height(8.dp))
        }
        Spacer(Modifier.height(16.dp))
        Row {
            repeat(6) {
                SkeletonBox(Modifier.size(width = 64.dp, height = 30.dp), shape = RoundedCornerShape(6.dp))
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}
