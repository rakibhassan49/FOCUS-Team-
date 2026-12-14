package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.ui.theme.FocusIndigo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max

/**
 * Displays a user's circular avatar from either a compact Base64 data URI synced in Firestore
 * (`data:image/jpeg;base64,...`), a network/content URI via Coil, or a fallback initial/icon.
 */
@Composable
fun ProfileAvatar(
    photoUrl: String?,
    name: String,
    size: Dp,
    modifier: Modifier = Modifier
) {
    val cleanUrl = photoUrl?.trim().orEmpty()
    val decodedBitmap: ImageBitmap? = remember(cleanUrl) {
        if (cleanUrl.startsWith("data:image", ignoreCase = true)) {
            val commaIdx = cleanUrl.indexOf(',')
            if (commaIdx > 0 && commaIdx < cleanUrl.lastIndex) {
                runCatching {
                    val bytes = Base64.decode(cleanUrl.substring(commaIdx + 1), Base64.DEFAULT)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                }.getOrNull()
            } else null
        } else {
            null
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(FocusIndigo.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        when {
            decodedBitmap != null -> {
                Image(
                    bitmap = decodedBitmap,
                    contentDescription = "$name এর ছবি",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            cleanUrl.isNotBlank() && !cleanUrl.startsWith("data:image", ignoreCase = true) -> {
                AsyncImage(
                    model = cleanUrl,
                    contentDescription = "$name এর ছবি",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            name.isNotBlank() -> {
                Text(
                    text = name.trim().take(1).uppercase(),
                    style = if (size >= 56.dp) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = FocusIndigo
                )
            }
            else -> {
                Icon(
                    imageVector = Icons.Filled.Person,
                    contentDescription = "প্রোফাইল ছবি",
                    tint = FocusIndigo,
                    modifier = Modifier.size(size * 0.55f)
                )
            }
        }
    }
}

/**
 * Interactive Zoom-In / Zoom-Out and Drag photo crop dialog.
 * Renders a crisp 160x160 JPEG Base64 data URI synced via Firestore so all team members can view it.
 */
@Composable
fun PhotoCropZoomDialog(
    imageUri: Uri,
    onConfirmBase64: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var sourceBitmap by remember(imageUri) { mutableStateOf<Bitmap?>(null) }
    var loadError by remember(imageUri) { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }

    var zoom by remember { mutableFloatStateOf(1.1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var boxSizePx by remember { mutableIntStateOf(0) }

    LaunchedEffect(imageUri) {
        loadError = false
        sourceBitmap = null
        val loaded = withContext(Dispatchers.IO) {
            decodeScaledRotatedBitmap(context, imageUri, maxDimension = 1024)
        }
        if (loaded == null) {
            loadError = true
        } else {
            sourceBitmap = loaded
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = {
            Text(
                text = "প্রোফাইল ছবি সমন্বয় করুন",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "ছবি টেনে পজিশন ঠিক করুন এবং জুম ইন / জুম আউট করুন",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.Black,
                    modifier = Modifier
                        .size(240.dp)
                        .clipToBounds()
                        .onSizeChanged { boxSizePx = it.width }
                ) {
                    val bmp = sourceBitmap
                    when {
                        loadError -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text("ছবি লোড করা যায়নি", color = Color.White)
                            }
                        }
                        bmp == null -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = Color.White)
                            }
                        }
                        else -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(boxSizePx, bmp) {
                                        detectTransformGestures { _, pan, gestureZoom, _ ->
                                            val newZoom = (zoom * gestureZoom).coerceIn(1f, 4f)
                                            zoom = newZoom
                                            val maxPan = (boxSizePx * 0.45f * newZoom).coerceAtLeast(80f)
                                            val next = panOffset + pan
                                            panOffset = Offset(
                                                x = next.x.coerceIn(-maxPan, maxPan),
                                                y = next.y.coerceIn(-maxPan, maxPan)
                                            )
                                        }
                                    }
                            ) {
                                Image(
                                    bitmap = remember(bmp) { bmp.asImageBitmap() },
                                    contentDescription = "ছবি ক্রপ প্রিভিউ",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer(
                                            scaleX = zoom,
                                            scaleY = zoom,
                                            translationX = panOffset.x,
                                            translationY = panOffset.y
                                        )
                                )

                                // Circular crop guide overlay
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                                ) {
                                    drawRect(Color.Black.copy(alpha = 0.52f))
                                    val radius = size.minDimension * 0.46f
                                    drawCircle(
                                        color = Color.Transparent,
                                        radius = radius,
                                        center = center,
                                        blendMode = BlendMode.Clear
                                    )
                                    drawCircle(
                                        color = Color.White.copy(alpha = 0.9f),
                                        radius = radius,
                                        center = center,
                                        style = Stroke(width = 2.dp.toPx())
                                    )
                                }
                            }
                        }
                    }
                }

                // Explicit Zoom Out (-) / Slider / Zoom In (+) controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { zoom = (zoom - 0.25f).coerceIn(1f, 4f) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("photo_crop_zoom_out")
                    ) {
                        Icon(Icons.Filled.ZoomOut, contentDescription = "জুম আউট")
                    }
                    Slider(
                        value = zoom,
                        onValueChange = { zoom = it.coerceIn(1f, 4f) },
                        valueRange = 1f..4f,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("photo_crop_zoom_slider")
                    )
                    IconButton(
                        onClick = { zoom = (zoom + 0.25f).coerceIn(1f, 4f) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("photo_crop_zoom_in")
                    ) {
                        Icon(Icons.Filled.ZoomIn, contentDescription = "জুম ইন")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = sourceBitmap != null && !isSaving,
                onClick = {
                    val bmp = sourceBitmap ?: return@Button
                    val viewBox = boxSizePx.coerceAtLeast(240)
                    isSaving = true
                    scope.launch {
                        val base64Uri = withContext(Dispatchers.IO) {
                            renderCroppedAvatarBase64(
                                source = bmp,
                                viewBoxSizePx = viewBox.toFloat(),
                                zoom = zoom,
                                panOffset = panOffset,
                                targetSize = 160
                            )
                        }
                        isSaving = false
                        if (base64Uri.isNotBlank()) {
                            onConfirmBase64(base64Uri)
                        } else {
                            onDismiss()
                        }
                    }
                },
                modifier = Modifier.testTag("photo_crop_confirm")
            ) {
                Text(if (isSaving) "সংরক্ষণ হচ্ছে..." else "সংরক্ষণ করুন")
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isSaving,
                onClick = onDismiss
            ) {
                Text("বাতিল")
            }
        }
    )
}

private fun decodeScaledRotatedBitmap(context: Context, uri: Uri, maxDimension: Int): Bitmap? {
    return runCatching {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

        var inSample = 1
        while ((boundsOpts.outWidth / inSample) > maxDimension * 2 ||
            (boundsOpts.outHeight / inSample) > maxDimension * 2
        ) {
            inSample *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = inSample }
        val rawBitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return null

        val orientation = context.contentResolver.openInputStream(uri)?.use { stream ->
            ExifInterface(stream).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } ?: ExifInterface.ORIENTATION_NORMAL

        val rotationDegrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (rotationDegrees == 0f) {
            rawBitmap
        } else {
            val matrix = Matrix().apply { postRotate(rotationDegrees) }
            val rotated = Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true)
            if (rotated != rawBitmap) rawBitmap.recycle()
            rotated
        }
    }.getOrNull()
}

private fun renderCroppedAvatarBase64(
    source: Bitmap,
    viewBoxSizePx: Float,
    zoom: Float,
    panOffset: Offset,
    targetSize: Int = 160
): String {
    val outBitmap = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(outBitmap)

    // Preview applies ContentScale.Crop inside viewBoxSizePx, then scales around center + translates by panOffset.
    // The circular guide covers diameter = 0.92 * viewBoxSizePx. Map that exact circle to targetSize.
    val circleDiameterPx = (viewBoxSizePx * 0.92f).coerceAtLeast(1f)
    val outputScaleRatio = targetSize.toFloat() / circleDiameterPx

    val baseCropScale = max(
        viewBoxSizePx / source.width.toFloat(),
        viewBoxSizePx / source.height.toFloat()
    )
    val totalScale = baseCropScale * zoom * outputScaleRatio

    val matrix = Matrix().apply {
        postTranslate(-source.width / 2f, -source.height / 2f)
        postScale(totalScale, totalScale)
        postTranslate(
            targetSize / 2f + panOffset.x * outputScaleRatio,
            targetSize / 2f + panOffset.y * outputScaleRatio
        )
    }
    canvas.drawColor(android.graphics.Color.WHITE)
    canvas.drawBitmap(source, matrix, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))

    val baos = ByteArrayOutputStream()
    outBitmap.compress(Bitmap.CompressFormat.JPEG, 80, baos)
    if (baos.size() > 68_000) {
        baos.reset()
        outBitmap.compress(Bitmap.CompressFormat.JPEG, 60, baos)
    }
    outBitmap.recycle()
    val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    return "data:image/jpeg;base64,$b64"
}
