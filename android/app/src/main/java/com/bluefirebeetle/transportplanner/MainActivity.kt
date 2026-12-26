package com.bluefirebeetle.transportplanner

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.bluefirebeetle.transportplanner.data.Store
import com.bluefirebeetle.transportplanner.ui.Platform
import com.bluefirebeetle.transportplanner.ui.TransportApp
import com.bluefirebeetle.transportplanner.ui.TransportTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class MainActivity : ComponentActivity(), Platform {
    private lateinit var state: AppState
    private val snack = SnackbarHostState()

    private val exportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runCatching {
            contentResolver.openOutputStream(uri)?.use { it.write(Store.exportJson(state.jobs).toByteArray()) }
        }.onSuccess { tell("Exported ${state.jobs.size} job${if (state.jobs.size > 1) "s" else ""}") }
            .onFailure { tell("Could not write the file") }
    }

    private val importLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val jobs = runCatching { contentResolver.openInputStream(uri)?.use { Store.importJson(it.readBytes().decodeToString()) } ?: emptyList() }.getOrDefault(emptyList())
            if (jobs.isEmpty()) tell("No jobs found in that file") else {
                state.importJobs(jobs); tell("Imported ${jobs.size} job${if (jobs.size > 1) "s" else ""}. Open them from Saved jobs.")
            }
        }
    }

    private val logoLauncher = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) lifecycleScope.launch {
            val bmp = withContext(Dispatchers.IO) { loadLogo(uri) }
            if (bmp == null) tell("That image could not be opened") else { withContext(Dispatchers.IO) { state.setLogoBitmap(bmp) }; tell("Logo saved on this phone") }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        state = AppState(Store(applicationContext))
        ads = Ads(this, state)
        setContent {
            TransportTheme {
                TransportApp(state, this, remember { snack }, banner = { AdBanner() })
            }
        }
        ads.start()
    }

    private lateinit var ads: Ads
    override fun openAdPrivacy() = ads.showPrivacyOptions()

    private fun startSession(rows: List<List<String>>, source: String) {
        state.importBusy = false
        if (rows.isEmpty()) {
            state.importError = "No rows found. Copy whole rows: Length, Width, Height and Quantity."
            return
        }
        state.importError = null
        state.importSession = ImportSession(rows, source, state.importFormat)
    }

    override fun useText(text: String) {
        startSession(com.bluefirebeetle.transportplanner.engine.TableImport.parseDelimited(text), "text")
    }

    override fun pasteFromClipboard() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = cm.primaryClip
        if (clip == null || clip.itemCount == 0) {
            state.importError = "Nothing has been copied yet. Select the cells in Excel, tap Copy, then tap Paste here."
            return
        }
        val item = clip.getItemAt(0)
        val uri = item.uri
        val mime = if (uri != null) contentResolver.getType(uri) ?: clip.description.getMimeType(0) else ""
        when {
            uri != null && !mime.startsWith("text/") -> state.importError = "The copied item is not a table. In Excel, select the cells and tap Copy, then try again."
            else -> {
                val text = item.coerceToText(this)?.toString() ?: ""
                if (text.isBlank()) state.importError = "The copied item has no text or picture in it." else useText(text)
            }
        }
    }


    override fun onStop() {
        super.onStop()
        state.persist()
    }

    private fun tell(msg: String) {
        lifecycleScope.launch { snack.currentSnackbarData?.dismiss(); snack.showSnackbar(msg) }
    }

    /* ---------- Platform ---------- */
    override fun copyText(text: String) {
        (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Transport plan", text))
    }

    override fun shareText(text: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Transport plan" + if (state.job.name.isNotBlank()) " – ${state.job.name}" else "")
            putExtra(Intent.EXTRA_TEXT, text)
        }
        startActivity(Intent.createChooser(send, "Share plan"))
    }

    private fun pdfName() = ("Transport plan " + state.job.name.ifBlank { com.bluefirebeetle.transportplanner.data.today() })
        .replace(Regex("[^A-Za-z0-9 ._-]"), "").trim() + ".pdf"

    override fun printPdf() {
        lifecycleScope.launch {
            val bytes = withContext(Dispatchers.Default) { PdfExport.build(state) }
            val pm = getSystemService(Context.PRINT_SERVICE) as PrintManager
            pm.print(pdfName().removeSuffix(".pdf"), BytesPrintAdapter(bytes, pdfName()), PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build())
        }
    }

    override fun sharePdf() {
        lifecycleScope.launch {
            val file = withContext(Dispatchers.IO) {
                val dir = File(cacheDir, "shared").apply { mkdirs() }
                dir.listFiles()?.forEach { it.delete() }
                File(dir, pdfName()).also { it.writeBytes(PdfExport.build(state)) }
            }
            val uri = FileProvider.getUriForFile(this@MainActivity, "$packageName.files", file)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(send, "Share PDF"))
        }
    }

    override fun exportJobs() {
        if (state.jobs.isEmpty()) tell("No saved jobs to export yet") else exportLauncher.launch("transport-jobs-${com.bluefirebeetle.transportplanner.data.today()}.json")
    }

    override fun importJobs() {
        importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
    }

    override fun pickLogo() {
        logoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    /** Read the picked image and shrink it to at most 600 x 200 px. */
    private fun loadLogo(uri: Uri): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= 600 || bounds.outHeight / (sample * 2) >= 200) sample *= 2
        val raw = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return null
        val k = minOf(1.0, 600.0 / raw.width, 200.0 / raw.height)
        if (k >= 1.0) raw else Bitmap.createScaledBitmap(raw, (raw.width * k).toInt().coerceAtLeast(1), (raw.height * k).toInt().coerceAtLeast(1), true)
    }.getOrNull()
}

/** Hands a ready-made PDF to Android's print screen (which also offers Save as PDF). */
private class BytesPrintAdapter(private val bytes: ByteArray, private val name: String) : PrintDocumentAdapter() {
    override fun onLayout(
        oldAttributes: PrintAttributes?, newAttributes: PrintAttributes, cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback, extras: Bundle?,
    ) {
        if (cancellationSignal?.isCanceled == true) { callback.onLayoutCancelled(); return }
        callback.onLayoutFinished(PrintDocumentInfo.Builder(name).setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).build(), true)
    }

    override fun onWrite(pages: Array<out PageRange>, destination: ParcelFileDescriptor, cancellationSignal: CancellationSignal?, callback: WriteResultCallback) {
        try {
            FileOutputStream(destination.fileDescriptor).use { it.write(bytes) }
            callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (e: Exception) {
            callback.onWriteFailed(e.message)
        }
    }
}
