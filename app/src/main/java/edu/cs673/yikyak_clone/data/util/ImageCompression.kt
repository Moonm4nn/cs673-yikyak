package edu.cs673.yikyak_clone.data.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import java.io.ByteArrayOutputStream

fun compressToJpeg(
    context: Context,
    uri: Uri,
    maxSide: Int = 1080,
    quality: Int = 85
): ByteArray {
    val bitmap: Bitmap =
        if (Build.VERSION.SDK_INT >= 28) {
            val source = ImageDecoder.createSource(
                context.contentResolver,
                uri
            )

            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE

                val longest = maxOf(
                    info.size.width,
                    info.size.height
                )

                if (longest > maxSide) {
                    val scale = maxSide.toFloat() / longest

                    decoder.setTargetSize(
                        (info.size.width * scale).toInt()
                            .coerceAtLeast(1),
                        (info.size.height * scale).toInt()
                            .coerceAtLeast(1)
                    )
                }
            }
        } else {
            val decoded = context.contentResolver
                .openInputStream(uri)
                ?.use { BitmapFactory.decodeStream(it) }
                ?: error("Unable to decode image")

            val longest = maxOf(
                decoded.width,
                decoded.height
            )

            if (longest > maxSide) {
                val scale = maxSide.toFloat() / longest

                Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * scale).toInt()
                        .coerceAtLeast(1),
                    (decoded.height * scale).toInt()
                        .coerceAtLeast(1),
                    true
                )
            } else {
                decoded
            }
        }

    return ByteArrayOutputStream().use { output ->
        check(
            bitmap.compress(
                Bitmap.CompressFormat.JPEG,
                quality,
                output
            )
        ) {
            "Unable to compress image"
        }

        output.toByteArray()
    }
}