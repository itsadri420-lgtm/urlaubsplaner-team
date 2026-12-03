package de.urlaubsplaner.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream

/** Lädt Fotos platzsparend, dreht sie richtig herum und verkleinert sie für den Upload. */
object Bilder {

    fun laden(c: Context, uri: Uri, maxKante: Int): Bitmap {
        val cr = c.contentResolver
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
        if (o.outWidth <= 0 || o.outHeight <= 0) throw ApiFehler("Das Foto konnte nicht gelesen werden.")
        var s = 1
        while (maxOf(o.outWidth, o.outHeight) / (s * 2) >= maxKante) s *= 2
        val roh = cr.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s })
        } ?: throw ApiFehler("Das Foto konnte nicht gelesen werden.")

        val drehung = try {
            cr.openInputStream(uri)?.use {
                when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        } catch (e: Exception) {
            0f
        }

        val faktor = minOf(1f, maxKante.toFloat() / maxOf(roh.width, roh.height))
        val m = Matrix()
        if (faktor < 1f) m.postScale(faktor, faktor)
        if (drehung != 0f) m.postRotate(drehung)
        if (m.isIdentity) return roh
        val fertig = Bitmap.createBitmap(roh, 0, 0, roh.width, roh.height, m, true)
        if (fertig != roh) roh.recycle()
        return fertig
    }

    /** JPEG für den Upload (lange Seite max. 1600 px). */
    fun alsJpeg(c: Context, uri: Uri): ByteArray {
        val bmp = laden(c, uri, 1600)
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 82, out)
        bmp.recycle()
        return out.toByteArray()
    }
}

