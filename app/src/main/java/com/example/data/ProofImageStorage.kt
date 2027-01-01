package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Manages local private storage for compressed Proof of Payment images and secure FileProvider
 * URIs for camera capture and receipt PNG sharing. Never requires broad external storage permissions.
 */
object ProofImageStorage {

    private const val DIR_PROOFS = "payment_proofs"
    private const val DIR_STAGING = "proof_staging"
    private const val DIR_CAMERA = "camera_captures"
    private const val DIR_SHARED_RECEIPTS = "shared_receipts"
    private const val MAX_EDGE_PX = 1600
    private const val JPEG_QUALITY = 86

    fun authority(context: Context): String = "${context.packageName}.fileprovider"

    fun createTempCameraUri(context: Context): Uri {
        val dir = File(context.cacheDir, DIR_CAMERA).apply { mkdirs() }
        val tempFile = File(dir, "capture_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.jpg")
        return FileProvider.getUriForFile(context, authority(context), tempFile)
    }

    fun sharedReceiptsDir(context: Context): File =
        File(context.cacheDir, DIR_SHARED_RECEIPTS).apply { mkdirs() }

    fun shareableUriForFile(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, authority(context), file)

    /**
     * Immediately copies a picked gallery/Photo-Picker or camera URI into private cache storage
     * while the temporary read grant is guaranteed active. Returns a local `file://` URI that
     * never loses permission between selection and payment confirmation.
     */
    fun stageProofFromUri(context: Context, sourceUri: Uri): Result<Uri> = runCatching {
        if (sourceUri.scheme.equals("file", ignoreCase = true)) {
            val existing = sourceUri.path?.let(::File)
            if (existing != null && existing.exists() && existing.length() > 0L) {
                return@runCatching sourceUri
            }
        }
        val stagingDir = File(context.cacheDir, DIR_STAGING).apply { mkdirs() }
        val stagedFile = File(stagingDir, "staged_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.tmp")
        try {
            copyUriToFile(context, sourceUri, stagedFile)
            if (!stagedFile.exists() || stagedFile.length() == 0L) {
                throw IllegalStateException("Selected image appears to be empty.")
            }
            Uri.fromFile(stagedFile)
        } catch (t: Throwable) {
            if (stagedFile.exists()) stagedFile.delete()
            throw t
        }
    }

    /**
     * Copies and downscales a picked gallery screenshot, staged cache file, or camera capture
     * into private internal storage so the proof stays intact permanently even if the user deletes
     * the original screenshot. Reads external `content://` URIs at most once via a local temp file.
     */
    fun saveProofFromUri(context: Context, sourceUri: Uri): Result<String> = runCatching {
        var tempCopy: File? = null
        val localFile: File = try {
            if (sourceUri.scheme.equals("file", ignoreCase = true)) {
                val f = sourceUri.path?.let(::File)
                    ?: throw IllegalStateException("Invalid local proof image path.")
                if (!f.exists() || f.length() == 0L) {
                    throw IllegalStateException("Selected proof image is no longer available. Please pick it again.")
                }
                f
            } else {
                val stagingDir = File(context.cacheDir, DIR_STAGING).apply { mkdirs() }
                val tmp = File(stagingDir, "save_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.tmp")
                tempCopy = tmp
                copyUriToFile(context, sourceUri, tmp)
                if (!tmp.exists() || tmp.length() == 0L) {
                    throw IllegalStateException("Selected proof image is empty or unavailable.")
                }
                tmp
            }
        } catch (t: Throwable) {
            tempCopy?.let { if (it.exists()) it.delete() }
            throw t
        }

        try {
            val decoded = decodeBitmapFromFile(localFile)
            val finalBitmap = scaleDownIfNeeded(decoded, MAX_EDGE_PX)
            val outDir = File(context.filesDir, DIR_PROOFS).apply { mkdirs() }
            val outFile = File(outDir, "proof_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.jpg")

            FileOutputStream(outFile).use { out ->
                val ok = finalBitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                if (!ok) throw IllegalStateException("Failed to save compressed proof image.")
                out.flush()
            }

            if (finalBitmap !== decoded) {
                finalBitmap.recycle()
            }
            decoded.recycle()

            outFile.absolutePath
        } finally {
            tempCopy?.let { if (it.exists()) it.delete() }
        }
    }

    fun deleteStagedFileIfNeeded(uri: Uri?) {
        if (uri == null || !uri.scheme.equals("file", ignoreCase = true)) return
        runCatching {
            val file = uri.path?.let(::File) ?: return@runCatching
            if (file.parentFile?.name == DIR_STAGING && file.exists()) {
                file.delete()
            }
        }
    }

    fun deleteProofFile(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching {
            val file = File(path)
            if (file.exists()) file.delete()
        }
    }

    private fun copyUriToFile(context: Context, uri: Uri, destination: File) {
        val input = openStreamResiliently(context, uri)
            ?: throw IllegalStateException("Could not open selected proof image. Try picking a local screenshot or taking a photo.")
        input.use { stream ->
            FileOutputStream(destination).use { out ->
                stream.copyTo(out)
                out.flush()
            }
        }
    }

    /**
     * Tries multiple ContentResolver strategies because some Android Photo Pickers and OEM
     * gallery providers return null from openInputStream() while succeeding via FileDescriptor.
     */
    private fun openStreamResiliently(context: Context, uri: Uri): InputStream? {
        if (uri.scheme.equals("file", ignoreCase = true)) {
            val f = uri.path?.let(::File) ?: return null
            return if (f.exists()) FileInputStream(f) else null
        }
        val resolver = context.contentResolver
        val fromInputStream = runCatching { resolver.openInputStream(uri) }.getOrNull()
        if (fromInputStream != null) return fromInputStream

        val fromAssetFd = runCatching {
            resolver.openAssetFileDescriptor(uri, "r")?.createInputStream()
        }.getOrNull()
        if (fromAssetFd != null) return fromAssetFd

        return runCatching {
            resolver.openFileDescriptor(uri, "r")?.let { pfd ->
                ParcelFileDescriptor.AutoCloseInputStream(pfd)
            }
        }.getOrNull()
    }

    private fun decodeBitmapFromFile(file: File): Bitmap {
        // Prefer ImageDecoder on API 28+ (supports HEIC/HEIF/AVIF/WebP + automatic EXIF orientation)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val decoded = runCatching {
                val source = ImageDecoder.createSource(file)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val maxDim = max(info.size.width, info.size.height)
                    if (maxDim > MAX_EDGE_PX) {
                        val ratio = MAX_EDGE_PX.toFloat() / maxDim.toFloat()
                        val targetW = (info.size.width * ratio).roundToInt().coerceAtLeast(1)
                        val targetH = (info.size.height * ratio).roundToInt().coerceAtLeast(1)
                        decoder.setTargetSize(targetW, targetH)
                    }
                }
            }.getOrNull()
            if (decoded != null) return decoded
        }

        // Fallback: BitmapFactory (works on API 24-27 and unusual image containers)
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        FileInputStream(file).use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        require(boundsOpts.outWidth > 0 && boundsOpts.outHeight > 0) {
            "Selected file is not a valid image."
        }

        val maxDim = max(boundsOpts.outWidth, boundsOpts.outHeight)
        var sampleSize = 1
        while (maxDim / sampleSize > MAX_EDGE_PX * 2) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        return FileInputStream(file).use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: throw IllegalStateException("Failed to decode selected proof image.")
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxEdge) return bitmap
        val ratio = maxEdge.toFloat() / longest.toFloat()
        val targetW = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }
}
