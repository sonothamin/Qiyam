package io.github.sonothamin.qiyam

import android.content.Context
import android.graphics.*

/** The onboarding arch, faded and speckled. White, so the layout can tint it to the theme. */
val widgetArch: Bitmap by lazy {
    val u = .5f
    val bitmap = Bitmap.createBitmap((910 * u).toInt(), (740 * u).toInt(), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.scale(u, u)
    canvas.translate(-171f, -374f)
    val path = Path().apply {
        moveTo(181f, 1220f)
        lineTo(181f, 890f)
        cubicTo(181f, 800f, 248f, 722f, 328f, 710f)
        cubicTo(328f, 570f, 470f, 505f, 540f, 462f)
        cubicTo(575f, 440f, 600f, 419f, 626f, 394f)
        cubicTo(652f, 419f, 677f, 440f, 712f, 462f)
        cubicTo(782f, 505f, 924f, 570f, 924f, 710f)
        cubicTo(1004f, 722f, 1071f, 800f, 1071f, 890f)
        lineTo(1071f, 1220f)
    }
    fun fade(alpha: Int) = LinearGradient(0f, 394f, 0f, 1110f,
        Color.argb(alpha, 255, 255, 255), Color.argb(0, 255, 255, 255), Shader.TileMode.CLAMP)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = fade(34) }
    canvas.drawPath(path, paint)
    canvas.save()
    canvas.clipPath(path)
    val random = java.util.Random(7)
    val speck = Paint()
    repeat(2600) {
        val y = 394f + random.nextFloat() * 716f
        speck.color = Color.argb((random.nextInt(70) * (1110f - y) / 716f).toInt(), 255, 255, 255)
        canvas.drawCircle(181f + random.nextFloat() * 890f, y, 2f, speck)
    }
    canvas.restore()
    paint.shader = fade(70)
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 14f
    canvas.drawPath(path, paint)
    bitmap
}

/** Arabic set in the app's Kufi face, which a widget cannot load from its layout. */
fun kufi(ctx: Context, text: String): Bitmap {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = ctx.resources.getFont(R.font.reem_kufi)
        textSize = 34f * ctx.resources.displayMetrics.density
        color = Color.WHITE
    }
    val box = Rect()
    paint.getTextBounds(text, 0, text.length, box)
    val bitmap = Bitmap.createBitmap(box.width() + 4, box.height() + 4, Bitmap.Config.ARGB_8888)
    Canvas(bitmap).drawText(text, 2f - box.left, 2f - box.top, paint)
    return bitmap
}
