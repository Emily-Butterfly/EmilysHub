package de.emilyshub.ui.learning

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import de.emilyshub.R
import de.emilyshub.learning.Learning
import de.emilyshub.learning.LearningImageStorage
import de.emilyshub.learning.OcclusionGeometry
import de.emilyshub.learning.OcclusionRect
import java.util.Locale

/** Formats a byte count cleanly in KB or MB for storage cap display. */
internal fun formatStorageBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format(Locale.GERMAN, "%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> String.format(Locale.GERMAN, "%d KB", bytes / 1024L)
    else -> String.format(Locale.GERMAN, "%d B", bytes)
}

/** Displays current **Lernbild** storage usage against the combined 500-file / 25 MB cap + 7× backup estimate. */
@Composable
internal fun LearningImageStorageBanner(
    storage: LearningImageStorage,
    modifier: Modifier = Modifier,
) {
    Text(
        text = stringResource(
            R.string.learning_image_storage,
            storage.count,
            storage.maxCount,
            formatStorageBytes(storage.totalBytes),
            formatStorageBytes(storage.estimatedBackupBytes),
        ),
        style = MaterialTheme.typography.bodySmall,
        color = if (storage.canAddMore) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
        modifier = modifier.testTag("learning_image_storage_banner"),
    )
}

/** Loads and decodes a **Lernbild** from the encrypted Ablage into a display [Bitmap]. */
@Composable
private fun rememberLearningImageBitmap(learning: Learning, imageId: Long): Bitmap? {
    val bitmap by produceState<Bitmap?>(initialValue = null, learning, imageId) {
        value = learning.decodeLearningImagePreview(imageId)
    }
    return bitmap
}

/**
 * Interactive finger-drawn occlusion editor for a **Lernbild** (#214):
 * dragging on the image creates relative (0..1) rectangles either as a new **Teilfrage** or grouped with the last one.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LearningImageOcclusionEditor(
    learning: Learning,
    imageId: Long,
    rects: List<OcclusionRect>,
    onRectsChange: (List<OcclusionRect>) -> Unit,
    onRemoveImage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bitmap = rememberLearningImageBitmap(learning, imageId)
    val lastGroup = OcclusionGeometry.groups(rects).lastOrNull()
    var groupWithLast by remember { mutableStateOf(false) }
    val nextGroup = OcclusionGeometry.nextGroupKey(rects)
    val activeGroup = if (groupWithLast && lastGroup != null) lastGroup else nextGroup

    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var dragStart by remember { mutableStateOf<Offset?>(null) }
    var dragCurrent by remember { mutableStateOf<Offset?>(null) }

    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.learning_image_draw_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (bitmap != null) {
            val ratio = (bitmap.width.toFloat() / bitmap.height.toFloat()).coerceIn(0.4f, 2.5f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(ratio)
                    .onSizeChanged { canvasSize = it }
                    .testTag("learning_occlusion_editor_canvas")
                    .pointerInput(rects, activeGroup, canvasSize) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                dragStart = offset
                                dragCurrent = offset
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                dragCurrent = change.position
                            },
                            onDragEnd = {
                                val start = dragStart
                                val end = dragCurrent
                                dragStart = null
                                dragCurrent = null
                                if (start != null && end != null && canvasSize.width > 0 && canvasSize.height > 0 && rects.size < OcclusionGeometry.MAX_RECTS) {
                                    val created = OcclusionGeometry.normalize(
                                        x1 = start.x / canvasSize.width,
                                        y1 = start.y / canvasSize.height,
                                        x2 = end.x / canvasSize.width,
                                        y2 = end.y / canvasSize.height,
                                        id = OcclusionGeometry.nextRectId(rects),
                                        group = activeGroup,
                                    )
                                    if (created != null) {
                                        onRectsChange(rects + created)
                                    }
                                }
                            },
                            onDragCancel = {
                                dragStart = null
                                dragCurrent = null
                            },
                        )
                    },
            ) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = stringResource(R.string.learning_image_content_description),
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize(),
                )
                Canvas(modifier = Modifier.fillMaxSize()) {
                    for (rect in rects) {
                        val topLeft = Offset(rect.x * size.width, rect.y * size.height)
                        val rectSize = Size(rect.w * size.width, rect.h * size.height)
                        drawRect(color = primary.copy(alpha = 0.55f), topLeft = topLeft, size = rectSize)
                        drawRect(color = primary, topLeft = topLeft, size = rectSize, style = Stroke(width = 3f))
                    }
                    val start = dragStart
                    val end = dragCurrent
                    if (start != null && end != null) {
                        val left = minOf(start.x, end.x).coerceIn(0f, size.width)
                        val top = minOf(start.y, end.y).coerceIn(0f, size.height)
                        val right = maxOf(start.x, end.x).coerceIn(0f, size.width)
                        val bottom = maxOf(start.y, end.y).coerceIn(0f, size.height)
                        drawRect(
                            color = secondary.copy(alpha = 0.4f),
                            topLeft = Offset(left, top),
                            size = Size(right - left, bottom - top),
                        )
                        drawRect(
                            color = secondary,
                            topLeft = Offset(left, top),
                            size = Size(right - left, bottom - top),
                            style = Stroke(width = 3f),
                        )
                    }
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            FilterChip(
                selected = !groupWithLast || lastGroup == null,
                onClick = { groupWithLast = false },
                label = { Text(stringResource(R.string.learning_image_new_group, nextGroup)) },
            )
            if (lastGroup != null) {
                FilterChip(
                    selected = groupWithLast,
                    onClick = { groupWithLast = true },
                    label = { Text(stringResource(R.string.learning_image_same_group, lastGroup)) },
                )
            }
        }

        if (rects.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                rects.forEach { rect ->
                    InputChip(
                        selected = false,
                        onClick = { onRectsChange(rects.filterNot { it.id == rect.id }) },
                        label = { Text("${rect.group} (${rect.id})") },
                        trailingIcon = {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = stringResource(R.string.learning_image_rect_remove),
                            )
                        },
                    )
                }
            }
        }

        OutlinedButton(onClick = onRemoveImage) {
            Text(stringResource(R.string.learning_image_remove))
        }
    }
}

/**
 * Practice **Runde** view for an image-occlusion card (#214):
 * masks the [activeGroup] rectangles while `!revealed` and reveals them cleanly when `revealed`.
 */
@Composable
internal fun LearningImageOcclusionPracticeView(
    learning: Learning,
    imageId: Long,
    rects: List<OcclusionRect>,
    activeGroup: String,
    revealed: Boolean,
    modifier: Modifier = Modifier,
) {
    val bitmap = rememberLearningImageBitmap(learning, imageId)
    val maskColor = MaterialTheme.colorScheme.primary
    val otherMaskColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
    val revealOutline = MaterialTheme.colorScheme.primary

    if (bitmap == null) {
        Text(
            text = stringResource(R.string.learning_image_missing),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier.padding(vertical = 8.dp),
        )
        return
    }

    val ratio = (bitmap.width.toFloat() / bitmap.height.toFloat()).coerceIn(0.4f, 2.5f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(ratio)
            .testTag(if (revealed) "learning_occlusion_revealed" else "learning_occlusion_masked"),
    ) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = stringResource(R.string.learning_image_content_description),
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize(),
        )
        Canvas(modifier = Modifier.fillMaxSize()) {
            for (rect in rects) {
                val topLeft = Offset(rect.x * size.width, rect.y * size.height)
                val rectSize = Size(rect.w * size.width, rect.h * size.height)
                val isActive = rect.group == activeGroup
                when {
                    isActive && !revealed -> {
                        drawRect(color = maskColor, topLeft = topLeft, size = rectSize)
                        drawRect(color = Color.White, topLeft = topLeft, size = rectSize, style = Stroke(width = 3f))
                    }
                    isActive && revealed -> {
                        drawRect(color = revealOutline, topLeft = topLeft, size = rectSize, style = Stroke(width = 4f))
                    }
                    !isActive -> {
                        drawRect(color = otherMaskColor, topLeft = topLeft, size = rectSize)
                    }
                }
            }
        }
    }
}
