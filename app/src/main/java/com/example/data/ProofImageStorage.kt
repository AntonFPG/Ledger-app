package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Manages local private storage for compressed Proof of Payment images and secure FileProvider
 * URIs for camera capture and receipt PNG sharing. Never requires broad external storage permissions.
 */
object ProofImageStorage {

    private const val DIR_PROOFS = "payment_proofs"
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
     * Copies and downscales a picked gallery screenshot or camera capture into private internal storage
     * so the proof stays intact permanently even if the user deletes the original screenshot.
     */
    fun saveProofFromUri(context: Context, sourceUri: Uri): Result<String> = runCatching {
        val resolver = context.contentResolver
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(sourceUri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        } ?: throw IllegalStateException("Could not open selected proof image.")

        require(boundsOpts.outWidth > 0 && boundsOpts.outHeight > 0) {
            "Selected file is not a valid image."
        }

        val maxDim = max(boundsOpts.outWidth, boundsOpts.outHeight)
        var sampleSize = 1
        while (maxDim / sampleSize > MAX_EDGE_PX * 2) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = resolver.openInputStream(sourceUri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: throw IllegalStateException("Failed to decode selected proof image.")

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
    }

    fun deleteProofFile(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching {
            val file = File(path)
            if (file.exists()) file.delete()
        }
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
