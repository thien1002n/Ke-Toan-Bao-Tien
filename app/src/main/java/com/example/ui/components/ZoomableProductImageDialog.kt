package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.roundToInt

private const val MIN_ZOOM_SCALE = 1f
private const val MAX_ZOOM_SCALE = 5f
private const val DOUBLE_TAP_ZOOM_SCALE = 2.5f
private const val ZOOM_BUTTON_STEP = 0.75f

/**
 * Full-screen interactive product image lightbox supporting:
 * - Pinch-to-zoom (1.0x – 5.0x)
 * - Drag-to-pan safely clamped to image bounds
 * - Double-tap zoom toggle (1.0x <-> 2.5x toward tap focal point)
 * - Accessible +/-/reset zoom controls + high-res Google Drive preview (2000px)
 */
@Composable
fun ZoomableProductImageDialog(
    title: String,
    subtitle: String = "",
    customerName: String = "",
    notes: String = "",
    driveUrl: String,
    driveFileId: String,
    legacyBase64: String,
    onOpenDrive: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var copiedLink by remember(driveUrl) { mutableStateOf(false) }

    var targetScale by remember { mutableFloatStateOf(MIN_ZOOM_SCALE) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var isGesturing by remember { mutableStateOf(false) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }

    val animatedScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = spring(stiffness = 500f),
        label = "product_zoom_scale"
    )
    val animatedOffsetX by animateFloatAsState(
        targetValue = offsetX,
        animationSpec = spring(stiffness = 500f),
        label = "product_zoom_offset_x"
    )
    val animatedOffsetY by animateFloatAsState(
        targetValue = offsetY,
        animationSpec = spring(stiffness = 500f),
        label = "product_zoom_offset_y"
    )

    val effectiveScale = if (isGesturing) targetScale else animatedScale
    val effectiveOffsetX = if (isGesturing) offsetX else animatedOffsetX
    val effectiveOffsetY = if (isGesturing) offsetY else animatedOffsetY

    fun clampOffset(rawX: Float, rawY: Float, scale: Float): Offset {
        if (scale <= MIN_ZOOM_SCALE || viewportSize == IntSize.Zero) return Offset.Zero
        val maxX = ((viewportSize.width * (scale - 1f)) / 2f).coerceAtLeast(0f)
        val maxY = ((viewportSize.height * (scale - 1f)) / 2f).coerceAtLeast(0f)
        return Offset(
            x = rawX.coerceIn(-maxX, maxX),
            y = rawY.coerceIn(-maxY, maxY)
        )
    }

    fun applyZoom(newScale: Float, focalPoint: Offset? = null) {
        val clampedScale = newScale.coerceIn(MIN_ZOOM_SCALE, MAX_ZOOM_SCALE)
        if (clampedScale <= MIN_ZOOM_SCALE) {
            targetScale = MIN_ZOOM_SCALE
            offsetX = 0f
            offsetY = 0f
            return
        }
        val nextOffset = if (focalPoint != null && viewportSize != IntSize.Zero) {
            val centerX = viewportSize.width / 2f
            val centerY = viewportSize.height / 2f
            val rawX = (centerX - focalPoint.x) * (clampedScale - 1f)
            val rawY = (centerY - focalPoint.y) * (clampedScale - 1f)
            clampOffset(rawX, rawY, clampedScale)
        } else {
            val ratio = clampedScale / targetScale.coerceAtLeast(MIN_ZOOM_SCALE)
            clampOffset(offsetX * ratio, offsetY * ratio, clampedScale)
        }
        targetScale = clampedScale
        offsetX = nextOffset.x
        offsetY = nextOffset.y
    }

    val zoomPercent = (targetScale * 100f).roundToInt()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0A0D10))
                .testTag("zoomable_product_image_dialog")
        ) {
            // Interactive Zoom & Pan Canvas
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds()
                    .onSizeChanged { viewportSize = it }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onDoubleTap = { tapOffset ->
                                isGesturing = false
                                if (targetScale > 1.15f) {
                                    applyZoom(MIN_ZOOM_SCALE)
                                } else {
                                    applyZoom(DOUBLE_TAP_ZOOM_SCALE, focalPoint = tapOffset)
                                }
                            }
                        )
                    }
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            isGesturing = true
                            val nextScale = (targetScale * zoom).coerceIn(MIN_ZOOM_SCALE, MAX_ZOOM_SCALE)
                            if (nextScale <= MIN_ZOOM_SCALE) {
                                targetScale = MIN_ZOOM_SCALE
                                offsetX = 0f
                                offsetY = 0f
                            } else {
                                val scaleDelta = nextScale / targetScale.coerceAtLeast(MIN_ZOOM_SCALE)
                                val clamped = clampOffset(
                                    rawX = offsetX * scaleDelta + pan.x,
                                    rawY = offsetY * scaleDelta + pan.y,
                                    scale = nextScale
                                )
                                targetScale = nextScale
                                offsetX = clamped.x
                                offsetY = clamped.y
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                ProductImageDisplay(
                    driveUrl = driveUrl,
                    driveFileId = driveFileId,
                    legacyBase64 = legacyBase64,
                    contentDescription = title,
                    contentScale = ContentScale.Fit,
                    thumbnailSizePx = 2000,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = effectiveScale
                            scaleY = effectiveScale
                            translationX = effectiveOffsetX
                            translationY = effectiveOffsetY
                        }
                        .testTag("zoomable_product_image_canvas")
                )
            }

            // Top Header Scrim
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.82f),
                                Color.Black.copy(alpha = 0.42f),
                                Color.Transparent
                            )
                        )
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title.ifBlank { "Hình ảnh sản phẩm" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val infoLine = listOfNotNull(
                            subtitle.takeIf { it.isNotBlank() },
                            customerName.takeIf { it.isNotBlank() }?.let { "KH: $it" }
                        ).joinToString(" • ")
                        if (infoLine.isNotBlank()) {
                            Text(
                                text = infoLine,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.8f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.White.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = "$zoomPercent%",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            modifier = Modifier
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                .testTag("zoom_percent_label")
                        )
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .background(Color.White.copy(alpha = 0.14f), CircleShape)
                            .testTag("zoom_image_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Đóng xem ảnh phóng to",
                            tint = Color.White
                        )
                    }
                }
            }

            // Bottom Zoom Controls & Drive Actions Scrim
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.65f),
                                Color.Black.copy(alpha = 0.9f)
                            )
                        )
                    )
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = if (targetScale > 1.05f) {
                        "Kéo ảnh để xem chi tiết • Chạm đúp để thu về 100%"
                    } else {
                        "Chụm 2 ngón hoặc chạm đúp để phóng to ảnh sản phẩm"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.78f)
                )

                // Zoom Controls Pill Bar
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.White.copy(alpha = 0.14f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            enabled = targetScale > MIN_ZOOM_SCALE + 0.01f,
                            onClick = {
                                isGesturing = false
                                applyZoom(targetScale - ZOOM_BUTTON_STEP)
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("zoom_out_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ZoomOut,
                                contentDescription = "Thu nhỏ ảnh",
                                tint = if (targetScale > MIN_ZOOM_SCALE + 0.01f) Color.White else Color.White.copy(alpha = 0.35f)
                            )
                        }

                        TextButton(
                            onClick = {
                                isGesturing = false
                                applyZoom(MIN_ZOOM_SCALE)
                            },
                            enabled = targetScale > MIN_ZOOM_SCALE + 0.01f,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("zoom_reset_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.RestartAlt,
                                contentDescription = "Đặt lại mức phóng 100%",
                                tint = if (targetScale > MIN_ZOOM_SCALE + 0.01f) Color.White else Color.White.copy(alpha = 0.45f),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "100%",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (targetScale > MIN_ZOOM_SCALE + 0.01f) Color.White else Color.White.copy(alpha = 0.45f)
                            )
                        }

                        IconButton(
                            enabled = targetScale < MAX_ZOOM_SCALE - 0.01f,
                            onClick = {
                                isGesturing = false
                                applyZoom(targetScale + ZOOM_BUTTON_STEP)
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("zoom_in_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ZoomIn,
                                contentDescription = "Phóng to ảnh",
                                tint = if (targetScale < MAX_ZOOM_SCALE - 0.01f) Color.White else Color.White.copy(alpha = 0.35f)
                            )
                        }
                    }
                }

                if (notes.isNotBlank()) {
                    Text(
                        text = "Ghi chú: $notes",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.85f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (driveUrl.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (onOpenDrive != null) {
                            OutlinedButton(
                                onClick = { onOpenDrive(driveUrl) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("zoom_open_drive_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Mở Google Drive",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(driveUrl))
                                copiedLink = true
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("zoom_copy_drive_link_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentCopy,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (copiedLink) "Đã chép link" else "Chép link Drive",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}
