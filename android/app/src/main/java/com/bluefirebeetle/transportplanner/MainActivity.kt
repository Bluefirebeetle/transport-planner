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

    /* ---------- importing cargo tables ---------- */
    private val pictureLauncher = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) importPicture(uri) }
    private var photoUri: Uri? = null
    private val cameraLauncher = registerForActivityResult(ActivityResultContracts.TakePicture()) { ok -> val u = photoUri; if (ok && u != null) importPicture(u) }
    private val tableFileLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) importFile(uri) }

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
        handleShare(intent)
    }

    private lateinit var ads: Ads
    override fun openAdPrivacy() = ads.showPrivacyOptions()

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    /** Something shared to the app: a picture, an Excel/CSV file or plain text rows. */
    private fun handleShare(i: Intent?) {
        if (i?.action != Intent.ACTION_SEND) return
        state.importError = null; state.importSession = null; state.showImport = true; state.guideSeen = true
        @Suppress("DEPRECATION")
        val uri: Uri? = if (android.os.Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java) else i.getParcelableExtra(Intent.EXTRA_STREAM)
        val type = i.type ?: ""
        when {
            uri != null && type.startsWith("image/") -> importPicture(uri)
            uri != null -> importFile(uri)
            i.getStringExtra(Intent.EXTRA_TEXT) != null -> useText(i.getStringExtra(Intent.EXTRA_TEXT) ?: "")
        }
        i.action = null
    }

    private fun startSession(rows: List<List<String>>, source: String) {
        state.importBusy = false
        if (rows.isEmpty()) {
            state.importError = when (source) {
                "picture" -> "No table text found in that picture. Try a clearer, straighter picture, or crop it to the table."
                else -> "No rows found. Copy whole rows with at least a description, sizes and weight."
            }
            return
        }
        state.importError = null
        state.importSession = ImportSession(rows, source)
    }

    override fun useText(text: String) {
        startSession(com.bluefirebeetle.transportplanner.engine.TableImport.parseDelimited(text), "text")
    }

    override fun pasteFromClipboard() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = cm.primaryClip
        if (clip == null || clip.itemCount == 0) {
            state.importError = "Nothing has been copied yet. Copy the cells in Excel (or a picture of the table), then tap Paste."
            return
        }
        val item = clip.getItemAt(0)
        val uri = item.uri
        val mime = if (uri != null) contentResolver.getType(uri) ?: clip.description.getMimeType(0) else ""
        when {
            uri != null && mime.startsWith("image/") -> importPicture(uri)
            uri != null && !mime.startsWith("text/") -> importFile(uri)
            else -> {
                val text = item.coerceToText(this)?.toString() ?: ""
                if (text.isBlank()) state.importError = "The copied item has no text or picture in it." else useText(text)
            }
        }
    }

    override fun pickPicture() {
        pictureLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    override fun takePhoto() {
        val dir = File(cacheDir, "camera").apply { mkdirs() }
        val f = File(dir, "table.jpg")
        val u = FileProvider.getUriForFile(this, "$packageName.files", f)
        photoUri = u
        runCatching { cameraLauncher.launch(u) }.onFailure { state.importError = "No camera app found on this phone." }
    }

    override fun pickFile() {
        tableFileLauncher.launch(
            arrayOf(
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/vnd.ms-excel",
                "text/csv", "text/comma-separated-values", "text/plain", "text/tab-separated-values", "application/octet-stream",
            )
        )
    }

    private fun importPicture(uri: Uri) {
        state.importBusy = true; state.importBusyText = "Reading the table in the picture…"
        val recognizer = com.google.mlkit.vision.text.TextRecognition.getClient(com.google.mlkit.vision.text.latin.TextRecognizerOptions.DEFAULT_OPTIONS)
        val image = runCatching { com.google.mlkit.vision.common.InputImage.fromFilePath(this, uri) }.getOrElse {
            state.importBusy = false; state.importError = "That picture could not be opened."; return
        }
        recognizer.process(image)
            .addOnSuccessListener { text ->
                val words = ArrayList<com.bluefirebeetle.transportplanner.engine.TableImport.Word>()
                for (b in text.textBlocks) for (l in b.lines) for (e in l.elements) {
                    val r = e.boundingBox ?: continue
                    words.add(com.bluefirebeetle.transportplanner.engine.TableImport.Word(e.text, r.left.toDouble(), r.top.toDouble(), r.right.toDouble(), r.bottom.toDouble()))
                }
                lifecycleScope.launch {
                    val rows = withContext(Dispatchers.Default) { com.bluefirebeetle.transportplanner.engine.TableImport.fromWords(words) }
                    startSession(rows, "picture")
                }
            }
            .addOnFailureListener {
                state.importBusy = false; state.importError = "The picture could not be read: ${it.message ?: "unknown error"}"
            }
    }

    private fun importFile(uri: Uri) {
        state.importBusy = true; state.importBusyText = "Reading the file…"
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
                    when {
                        bytes.size >= 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte() ->
                            com.bluefirebeetle.transportplanner.engine.TableImport.parseXlsx(bytes.inputStream())
                        bytes.size >= 4 && bytes[0] == 0xD0.toByte() && bytes[1] == 0xCF.toByte() ->
                            throw IllegalArgumentException("This is an old Excel file (.xls). In Excel, save it as .xlsx or CSV and try again.")
                        else -> com.bluefirebeetle.transportplanner.engine.TableImport.parseDelimited(bytes.decodeToString())
                    }
                }
            }
            result.onSuccess { startSession(it, "file") }.onFailure {
                state.importBusy = false
                state.importError = it.message?.takeIf { m -> m.contains("Excel") } ?: "That file could not be read. Use an Excel .xlsx file or a CSV file."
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
