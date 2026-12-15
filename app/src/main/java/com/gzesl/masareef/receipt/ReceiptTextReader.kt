package com.gzesl.masareef.receipt

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs

/**
 * Reads the text of a receipt photo on the device (nothing is uploaded). The recogniser reads
 * Latin letters and digits; Arabic-only labels are not read, but amounts and English labels are.
 */
object ReceiptTextReader {

    suspend fun read(context: Context, uri: Uri): String {
        val image = InputImage.fromFilePath(context, uri)
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val result: Text = suspendCancellableCoroutine { cont ->
                recognizer.process(image)
                    .addOnSuccessListener { cont.resume(it) }
                    .addOnFailureListener { cont.resumeWithException(it) }
            }
            return toRows(result)
        } finally {
            recognizer.close()
        }
    }

    /**
     * Receipts print a label on the left and its value on the right, which the recogniser often
     * returns as separate blocks. Lines are regrouped by their vertical position so each printed
     * row ("TOTAL ... 48.00") becomes one line of text again.
     */
    private fun toRows(result: Text): String {
        data class Piece(val text: String, val top: Int, val bottom: Int, val left: Int)
        val pieces = result.textBlocks.flatMap { block ->
            block.lines.mapNotNull { line ->
                val box = line.boundingBox ?: return@mapNotNull null
                Piece(line.text, box.top, box.bottom, box.left)
            }
        }
        if (pieces.isEmpty()) return result.text

        val rows = mutableListOf<MutableList<Piece>>()
        pieces.sortedBy { (it.top + it.bottom) / 2 }.forEach { piece ->
            val center = (piece.top + piece.bottom) / 2
            val height = (piece.bottom - piece.top).coerceAtLeast(1)
            val row = rows.lastOrNull()?.takeIf { existing ->
                val ref = existing.first()
                abs(center - (ref.top + ref.bottom) / 2) <= height * 0.6
            }
            if (row != null) row += piece else rows += mutableListOf(piece)
        }
        return rows.joinToString("\n") { row -> row.sortedBy { it.left }.joinToString("   ") { it.text } }
    }
}
