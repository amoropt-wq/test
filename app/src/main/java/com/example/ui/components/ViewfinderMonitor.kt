package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ScaleMode
import com.example.data.VirtualCamConfig
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CyanSignal
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.ObsidianOutline
import kotlinx.coroutines.delay

@Composable
fun ViewfinderMonitor(
    config: VirtualCamConfig,
    frames: List<Bitmap>,
    isLoading: Boolean,
    modifier: Modifier = Modifier
) {
    var frameCounter by remember { mutableLongStateOf(0L) }
    var currentFrameIndex by remember { mutableIntStateOf(0) }

    LaunchedEffect(config.enabled, config.targetFps, frames.size) {
        val stepDelayMs = (1000L / config.targetFps.coerceIn(1, 60)).coerceAtLeast(33L)
        while (true) {
            delay(if (frames.isNotEmpty()) 450L else stepDelayMs)
            frameCounter++
            if (frames.isNotEmpty() && config.enabled) {
                currentFrameIndex = (currentFrameIndex + 1) % frames.size
            }
        }
    }

    val aspect = (config.targetWidth.toFloat() / config.targetHeight.coerceAtLeast(1).toFloat())
        .coerceIn(0.6f, 2.2f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(ObsidianBase)
            .border(1.5.dp, if (config.enabled) CyanSignal.copy(alpha = 0.6f) else ObsidianOutline, RoundedCornerShape(20.dp))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(aspect.coerceAtLeast(1.25f))
                .clip(RoundedCornerShape(20.dp)),
            contentAlignment = Alignment.Center
        ) {
            val activeBitmap = if (frames.isNotEmpty()) {
                frames[currentFrameIndex.coerceIn(0, frames.lastIndex)]
            } else {
                null
            }

            if (activeBitmap != null) {
                val contentScale = when (config.scaleMode) {
                    ScaleMode.CROP -> ContentScale.Crop
                    ScaleMode.FIT -> ContentScale.Fit
                    ScaleMode.STRETCH -> ContentScale.FillBounds
                }
                Image(
                    bitmap = activeBitmap.asImageBitmap(),
                    contentDescription = "Virtual camera video frame preview",
                    contentScale = contentScale,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = if (config.mirrorHorizontal) -1f else 1f
                            scaleY = if (config.flipVertical) -1f else 1f
                            rotationZ = config.rotationDeg.toFloat()
                            alpha = if (config.enabled) 1f else 0.35f
                        }
                )
            } else {
                SyntheticTestSignalCanvas(
                    config = config,
                    frameCounter = frameCounter,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = if (config.mirrorHorizontal) -1f else 1f
                            scaleY = if (config.flipVertical) -1f else 1f
                            rotationZ = config.rotationDeg.toFloat()
                            alpha = if (config.enabled) 1f else 0.35f
                        }
                )
            }

            // Viewfinder reticle & rule-of-thirds overlay (always un-mirrored HUD)
            ViewfinderHudOverlay(
                enabled = config.enabled,
                modifier = Modifier.fillMaxSize()
            )

            if (isLoading) {
                CircularProgressIndicator(
                    color = CyanSignal,
                    modifier = Modifier.size(36.dp)
                )
            }

            // Top HUD telemetry bar
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = ObsidianBase.copy(alpha = 0.82f),
                    shape = RoundedCornerShape(999.dp),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (config.enabled) EmeraldActive.copy(alpha = 0.7f) else AmberWarn.copy(alpha = 0.7f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (config.enabled) EmeraldActive else AmberWarn)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (config.enabled) "INJECTING" else "PASSTHROUGH",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Surface(
                    color = ObsidianBase.copy(alpha = 0.82f),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = "${config.targetWidth}×${config.targetHeight} • ${config.targetFps} FPS • ${config.yuvFormat.jsonValue}",
                        style = MaterialTheme.typography.labelSmall,
                        color = CyanSignal,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            // Bottom HUD transform badges
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, ObsidianBase.copy(alpha = 0.88f))
                        )
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val flags = buildList {
                    if (config.mirrorHorizontal) add("MIRROR")
                    if (config.flipVertical) add("FLIP-V")
                    if (config.rotationDeg != 0) add("${config.rotationDeg}°")
                    add(config.scaleMode.label.uppercase())
                    if (config.loop) add("LOOP")
                }.joinToString(" • ")

                Text(
                    text = flags,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.9f)
                )

                Text(
                    text = "FRM #${frameCounter.toString().padStart(5, '0')}",
                    style = MaterialTheme.typography.labelSmall,
                    color = EmeraldActive
                )
            }
        }
    }
}

@Composable
private fun SyntheticTestSignalCanvas(
    config: VirtualCamConfig,
    frameCounter: Long,
    modifier: Modifier = Modifier
) {
    val barColors = remember {
        listOf(
            Color(0xFFE2E8F0),
            Color(0xFFFACC15),
            Color(0xFF22D3EE),
            Color(0xFF10B981),
            Color(0xFFE879F9),
            Color(0xFFF43F5E),
            Color(0xFF3B82F6)
        )
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        drawRect(color = Color(0xFF09101D))

        // Top 68%: broadcast color bars
        val barWidth = w / barColors.size
        val topSectionHeight = h * 0.68f
        barColors.forEachIndexed { idx, color ->
            drawRect(
                color = color.copy(alpha = 0.85f),
                topLeft = Offset(idx * barWidth, 0f),
                size = Size(barWidth + 1f, topSectionHeight)
            )
        }

        // Bottom 32%: dark luma ramp & pulse grid
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(Color(0xFF0F172A), Color(0xFF334155), Color(0xFF94A3B8), Color(0xFFF8FAFC))
            ),
            topLeft = Offset(0f, topSectionHeight),
            size = Size(w, h - topSectionHeight)
        )

        // Animated horizontal sweep line to verify frame pacing
        val sweepProgress = ((frameCounter % 60L) / 60f)
        val sweepY = sweepProgress * h
        drawLine(
            color = CyanSignal.copy(alpha = 0.9f),
            start = Offset(0f, sweepY),
            end = Offset(w, sweepY),
            strokeWidth = 3f
        )

        // Center directional arrow so mirror/flip/rotation changes are visually obvious
        val cx = w / 2f
        val cy = h * 0.45f
        val radius = minOf(w, h) * 0.16f
        drawCircle(
            color = Color(0xCC0B1220),
            radius = radius,
            center = Offset(cx, cy)
        )
        drawCircle(
            color = CyanSignal,
            radius = radius,
            center = Offset(cx, cy),
            style = Stroke(width = 4f)
        )
        // Asymmetric F-marker inside reticle so orientation & mirror are unmistakable
        val stemX = cx - radius * 0.25f
        val topY = cy - radius * 0.45f
        val botY = cy + radius * 0.45f
        drawLine(Color.White, Offset(stemX, topY), Offset(stemX, botY), strokeWidth = 7f)
        drawLine(CyanSignal, Offset(stemX, topY), Offset(cx + radius * 0.4f, topY), strokeWidth = 7f)
        drawLine(EmeraldActive, Offset(stemX, cy), Offset(cx + radius * 0.25f, cy), strokeWidth = 6f)
    }
}

@Composable
private fun ViewfinderHudOverlay(
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Subtle rule-of-thirds grid
        val gridColor = Color.White.copy(alpha = 0.12f)
        drawLine(gridColor, Offset(w / 3f, 0f), Offset(w / 3f, h), strokeWidth = 1f)
        drawLine(gridColor, Offset(w * 2f / 3f, 0f), Offset(w * 2f / 3f, h), strokeWidth = 1f)
        drawLine(gridColor, Offset(0f, h / 3f), Offset(w, h / 3f), strokeWidth = 1f)
        drawLine(gridColor, Offset(0f, h * 2f / 3f), Offset(w, h * 2f / 3f), strokeWidth = 1f)

        // Corner brackets
        val bracketColor = if (enabled) CyanSignal.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.3f)
        val pad = 28f
        val len = 34f
        val stroke = 3f

        // Top-left
        drawLine(bracketColor, Offset(pad, pad), Offset(pad + len, pad), stroke)
        drawLine(bracketColor, Offset(pad, pad), Offset(pad, pad + len), stroke)
        // Top-right
        drawLine(bracketColor, Offset(w - pad, pad), Offset(w - pad - len, pad), stroke)
        drawLine(bracketColor, Offset(w - pad, pad), Offset(w - pad, pad + len), stroke)
        // Bottom-left
        drawLine(bracketColor, Offset(pad, h - pad), Offset(pad + len, h - pad), stroke)
        drawLine(bracketColor, Offset(pad, h - pad), Offset(pad, h - pad - len), stroke)
        // Bottom-right
        drawLine(bracketColor, Offset(w - pad, h - pad), Offset(w - pad - len, h - pad), stroke)
        drawLine(bracketColor, Offset(w - pad, h - pad), Offset(w - pad, h - pad - len), stroke)
    }
}
