package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.domain.school.BimaManualCatalog
import com.example.domain.school.BimaManualPageLink
import com.example.domain.school.BimaManualPdfManager
import com.example.domain.school.BimaManualVolume
import com.example.domain.school.ManualPdfAvailability
import com.example.domain.time.BangladeshTime
import com.example.ui.theme.FocusIndigo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private class ManualPdfRendererSession(
    private val pfd: ParcelFileDescriptor,
    private val renderer: PdfRenderer
) {
    private val mutex = Mutex()

    suspend fun renderPage(pageOneBased: Int, targetWidthPx: Int): ImageBitmap? = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                val count = renderer.pageCount
                if (count <= 0) return@runCatching null
                val index = (pageOneBased - 1).coerceIn(0, count - 1)
                renderer.openPage(index).use { page ->
                    val safeWidth = targetWidthPx.coerceIn(720, 1800)
                    val aspect = page.height.toFloat() / page.width.coerceAtLeast(1).toFloat()
                    val safeHeight = (safeWidth * aspect).toInt().coerceIn(720, 2600)
                    val bitmap = Bitmap.createBitmap(safeWidth, safeHeight, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bitmap)
                    canvas.drawColor(AndroidColor.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bitmap.asImageBitmap()
                }
            }.getOrNull()
        }
    }

    fun close() {
        runCatching { renderer.close() }
        runCatching { pfd.close() }
    }
}

@Composable
fun BimaManualPageReader(
    volume: BimaManualVolume,
    currentPage: Int,
    activeSectionTitle: String,
    linksForPage: List<BimaManualPageLink>,
    onSelectPage: (Int) -> Unit,
    onOpenToc: () -> Unit,
    onOpenPageJumpDialog: () -> Unit,
    onOpenOnlineFlipbook: () -> Unit,
    onCacheChanged: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var pdfAvailability by remember(volume.id) {
        mutableStateOf<ManualPdfAvailability>(ManualPdfAvailability.Checking)
    }
    var downloadJob by remember(volume.id) { mutableStateOf<Job?>(null) }
    var session by remember(volume.id) { mutableStateOf<ManualPdfRendererSession?>(null) }
    var retryTick by remember(volume.id) { mutableIntStateOf(0) }

    var pageBitmap by remember(volume.id, currentPage) { mutableStateOf<ImageBitmap?>(null) }
    var renderFailed by remember(volume.id, currentPage) { mutableStateOf(false) }

    var zoomScale by remember(volume.id, currentPage) { mutableFloatStateOf(1f) }
    var offsetX by remember(volume.id, currentPage) { mutableFloatStateOf(0f) }
    var offsetY by remember(volume.id, currentPage) { mutableFloatStateOf(0f) }
    var pageSurfaceSize by remember { mutableStateOf(IntSize.Zero) }

    fun openSessionFromFile(file: File): ManualPdfRendererSession? = runCatching {
        val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        val renderer = PdfRenderer(pfd)
        ManualPdfRendererSession(pfd, renderer)
    }.getOrNull()

    fun startDownload() {
        if (downloadJob?.isActive == true) return
        downloadJob = scope.launch {
            pdfAvailability = ManualPdfAvailability.Downloading(0L, -1L)
            val result = BimaManualPdfManager.downloadVolumePdf(context, volume) { down, total ->
                pdfAvailability = ManualPdfAvailability.Downloading(down, total)
            }
            result.fold(
                onSuccess = { downloadedFile ->
                    onCacheChanged()
                    pdfAvailability = ManualPdfAvailability.Ready(downloadedFile)
                },
                onFailure = { err ->
                    if (err is kotlinx.coroutines.CancellationException) {
                        pdfAvailability = ManualPdfAvailability.NeedsDownload
                    } else {
                        pdfAvailability = ManualPdfAvailability.Error(
                            err.message?.takeIf { it.isNotBlank() }
                                ?: "PDF ডাউনলোড করা যায়নি। ইন্টারনেট সংযোগ যাচাই করুন।"
                        )
                    }
                }
            )
        }
    }

    LaunchedEffect(volume.id, retryTick) {
        downloadJob?.cancel()
        session?.close()
        session = null
        pdfAvailability = ManualPdfAvailability.Checking
        val resolved = BimaManualPdfManager.resolveLocalPdf(context, volume)
        pdfAvailability = if (resolved != null) {
            ManualPdfAvailability.Ready(resolved)
        } else {
            ManualPdfAvailability.NeedsDownload
        }
    }

    val readyFilePath = (pdfAvailability as? ManualPdfAvailability.Ready)?.file?.absolutePath

    LaunchedEffect(volume.id, readyFilePath) {
        session?.close()
        session = null
        if (readyFilePath != null) {
            val opened = withContext(Dispatchers.IO) {
                openSessionFromFile(File(readyFilePath))
            }
            if (opened != null) {
                session = opened
            } else {
                pdfAvailability = ManualPdfAvailability.Error("PDF ফাইলটি খোলা যায়নি। আবার ডাউনলোড করে চেষ্টা করুন।")
            }
        }
    }

    DisposableEffect(volume.id) {
        onDispose {
            downloadJob?.cancel()
            session?.close()
            session = null
        }
    }

    LaunchedEffect(session, volume.id, currentPage) {
        val activeSession = session ?: return@LaunchedEffect
        renderFailed = false
        val bmp = activeSession.renderPage(currentPage, targetWidthPx = 1360)
        pageBitmap = bmp
        renderFailed = (bmp == null)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("manual_page_view")
    ) {
        // Active section context bar
        Surface(
            color = FocusIndigo.copy(alpha = 0.08f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.MenuBook,
                        contentDescription = null,
                        tint = FocusIndigo,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = activeSectionTitle,
                        style = MaterialTheme.typography.labelLarge,
                        color = FocusIndigo,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("manual_active_section_title")
                    )
                }
                Text(
                    text = "পৃষ্ঠা ${BangladeshTime.toBengaliDigits(currentPage.toString())} / ${BangladeshTime.toBengaliDigits(volume.totalPages.toString())}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .testTag("manual_page_counter")
                )
            }
        }

        // Main Viewport
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                .clipToBounds(),
            contentAlignment = Alignment.Center
        ) {
            when (val availability = pdfAvailability) {
                is ManualPdfAvailability.Checking -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = "${volume.shortLabelBn} প্রস্তুত হচ্ছে...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                is ManualPdfAvailability.NeedsDownload -> {
                    DownloadPromptCard(
                        volume = volume,
                        currentPage = currentPage,
                        activeSectionTitle = activeSectionTitle,
                        errorMessage = null,
                        onDownloadClick = ::startDownload,
                        onOpenOnlineClick = onOpenOnlineFlipbook
                    )
                }

                is ManualPdfAvailability.Error -> {
                    DownloadPromptCard(
                        volume = volume,
                        currentPage = currentPage,
                        activeSectionTitle = activeSectionTitle,
                        errorMessage = availability.messageBn,
                        onDownloadClick = {
                            if (volume.pdfAssetName != null) {
                                retryTick += 1
                            } else {
                                BimaManualPdfManager.deleteCachedPdf(context, volume)
                                startDownload()
                            }
                        },
                        onOpenOnlineClick = onOpenOnlineFlipbook
                    )
                }

                is ManualPdfAvailability.Downloading -> {
                    DownloadingProgressCard(
                        volume = volume,
                        bytesDownloaded = availability.bytesDownloaded,
                        totalBytes = availability.totalBytes,
                        onCancel = {
                            downloadJob?.cancel()
                            pdfAvailability = ManualPdfAvailability.NeedsDownload
                        },
                        onOpenOnlineClick = onOpenOnlineFlipbook
                    )
                }

                is ManualPdfAvailability.Ready -> {
                    val bmp = pageBitmap
                    when {
                        bmp == null && !renderFailed -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator()
                                Text(
                                    text = "পৃষ্ঠা ${BangladeshTime.toBengaliDigits(currentPage.toString())} লোড হচ্ছে...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        bmp != null -> {
                            val pageAspectRatio = (bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat())
                                .coerceIn(0.45f, 1.8f)

                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                shadowElevation = 4.dp,
                                color = Color.White,
                                modifier = Modifier
                                    .padding(8.dp)
                                    .aspectRatio(pageAspectRatio, matchHeightConstraintsFirst = maxWidth / maxHeight > pageAspectRatio)
                                    .graphicsLayer(
                                        scaleX = zoomScale,
                                        scaleY = zoomScale,
                                        translationX = offsetX,
                                        translationY = offsetY
                                    )
                                    .onSizeChanged { pageSurfaceSize = it }
                                    .pointerInput(volume.id, currentPage, linksForPage) {
                                        detectTapGestures(
                                            onDoubleTap = {
                                                if (zoomScale > 1.1f) {
                                                    zoomScale = 1f
                                                    offsetX = 0f
                                                    offsetY = 0f
                                                } else {
                                                    zoomScale = 2.2f
                                                }
                                            },
                                            onTap = { tapOffset ->
                                                if (linksForPage.isNotEmpty() && pageSurfaceSize.width > 0 && pageSurfaceSize.height > 0) {
                                                    val nx = (tapOffset.x / pageSurfaceSize.width.toFloat()).coerceIn(0f, 1f)
                                                    val ny = (tapOffset.y / pageSurfaceSize.height.toFloat()).coerceIn(0f, 1f)
                                                    val target = BimaManualCatalog.findTappedLinkTarget(linksForPage, nx, ny)
                                                    if (target != null) {
                                                        onSelectPage(target)
                                                    }
                                                }
                                            }
                                        )
                                    }
                                    .pointerInput(volume.id, currentPage) {
                                        detectTransformGestures { _, pan, zoom, _ ->
                                            val nextScale = (zoomScale * zoom).coerceIn(1f, 3.2f)
                                            zoomScale = nextScale
                                            if (nextScale > 1.02f) {
                                                val maxPanX = (pageSurfaceSize.width * (nextScale - 1f)) / 2f
                                                val maxPanY = (pageSurfaceSize.height * (nextScale - 1f)) / 2f
                                                offsetX = (offsetX + pan.x).coerceIn(-maxPanX, maxPanX)
                                                offsetY = (offsetY + pan.y).coerceIn(-maxPanY, maxPanY)
                                            } else {
                                                offsetX = 0f
                                                offsetY = 0f
                                            }
                                        }
                                    }
                            ) {
                                Image(
                                    bitmap = bmp,
                                    contentDescription = "${volume.title} পৃষ্ঠা $currentPage",
                                    contentScale = ContentScale.FillBounds,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(8.dp))
                                )
                            }
                        }

                        else -> {
                            DownloadPromptCard(
                                volume = volume,
                                currentPage = currentPage,
                                activeSectionTitle = activeSectionTitle,
                                errorMessage = "এই পৃষ্ঠার প্রিভিউ রেন্ডার করা যায়নি।",
                                onDownloadClick = { retryTick += 1 },
                                onOpenOnlineClick = onOpenOnlineFlipbook
                            )
                        }
                    }
                }
            }
        }

        // Bottom Reader Controls
        Surface(
            tonalElevation = 3.dp,
            shadowElevation = 6.dp,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = { if (currentPage > 1) onSelectPage(currentPage - 1) },
                    enabled = currentPage > 1,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("manual_prev_page_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "পূর্বের পৃষ্ঠা")
                    Text("পূর্ব")
                }

                FilledTonalButton(
                    onClick = onOpenPageJumpDialog,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("manual_jump_page_button")
                ) {
                    Text(
                        text = "${BangladeshTime.toBengaliDigits(currentPage.toString())} / ${BangladeshTime.toBengaliDigits(volume.totalPages.toString())}",
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }

                FilledTonalButton(
                    onClick = onOpenToc,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("manual_back_to_toc_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ListAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("সূচী")
                }

                Button(
                    onClick = { if (currentPage < volume.totalPages) onSelectPage(currentPage + 1) },
                    enabled = currentPage < volume.totalPages,
                    colors = ButtonDefaults.buttonColors(containerColor = FocusIndigo),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("manual_next_page_button")
                ) {
                    Text("পর")
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "পরের পৃষ্ঠা")
                }
            }
        }
    }
}

@Composable
private fun DownloadPromptCard(
    volume: BimaManualVolume,
    currentPage: Int,
    activeSectionTitle: String,
    errorMessage: String?,
    onDownloadClick: () -> Unit,
    onOpenOnlineClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier
            .padding(14.dp)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.CloudDownload,
                contentDescription = null,
                tint = FocusIndigo,
                modifier = Modifier.size(34.dp)
            )
            Text(
                text = "${volume.title} • পৃষ্ঠা ${BangladeshTime.toBengaliDigits(currentPage.toString())}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = activeSectionTitle,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = FocusIndigo,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = errorMessage ?: "অ্যাপের সাইজ হালকা রাখতে ${volume.shortLabelBn} (${volume.approxSizeLabelBn}) প্রথমবার পড়ার সময় ডাউনলোড হয়ে ডিভাইসে অফলাইন সেভ থাকবে।",
                style = MaterialTheme.typography.bodySmall,
                color = if (errorMessage != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(2.dp))
            Button(
                onClick = onDownloadClick,
                colors = ButtonDefaults.buttonColors(containerColor = FocusIndigo),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("manual_download_pdf_button")
            ) {
                Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (errorMessage != null) "আবার চেষ্টা করুন" else "অফলাইন ডাউনলোড ও পড়ুন (${volume.approxSizeLabelBn.substringBefore(" ")})")
            }
            OutlinedButton(
                onClick = onOpenOnlineClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("manual_download_open_online")
            ) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("অনলাইন ফ্লিপবুক খুলুন")
            }
        }
    }
}

@Composable
private fun DownloadingProgressCard(
    volume: BimaManualVolume,
    bytesDownloaded: Long,
    totalBytes: Long,
    onCancel: () -> Unit,
    onOpenOnlineClick: () -> Unit
) {
    val downloadedMb = String.format(Locale.US, "%.1f", bytesDownloaded / (1024f * 1024f))
    val totalMb = if (totalBytes > 0L) String.format(Locale.US, "%.1f", totalBytes / (1024f * 1024f)) else ""
    val progress = if (totalBytes > 0L) (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else null

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier
            .padding(14.dp)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .testTag("manual_download_progress_card")
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "${volume.title} ডাউনলোড হচ্ছে...",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            if (progress != null) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth()
                )
                val pct = (progress * 100).toInt()
                Text(
                    text = "${BangladeshTime.toBengaliDigits(pct.toString())}% • ${BangladeshTime.toBengaliDigits(downloadedMb)} / ${BangladeshTime.toBengaliDigits(totalMb)} MB",
                    style = MaterialTheme.typography.bodySmall,
                    color = FocusIndigo,
                    fontWeight = FontWeight.SemiBold
                )
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(
                    text = "${BangladeshTime.toBengaliDigits(downloadedMb)} MB ডাউনলোড হয়েছে...",
                    style = MaterialTheme.typography.bodySmall,
                    color = FocusIndigo
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = onCancel,
                    modifier = Modifier.testTag("manual_download_cancel_button")
                ) {
                    Text("বাতিল")
                }
                OutlinedButton(onClick = onOpenOnlineClick) {
                    Text("অনলাইনে পড়ুন")
                }
            }
        }
    }
}
