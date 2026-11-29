package com.kekestudio.kimchi.phone

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import org.json.JSONArray
import org.json.JSONObject

/**
 * 사진 편집(폰 안에서만): Bitmap·ColorMatrix.
 * ops 예: [{"op":"crop","ratio":"1:1"},{"op":"rotate","deg":90},{"op":"brightness","value":20},
 *          {"op":"contrast","value":15},{"op":"saturation","value":-30},{"op":"grayscale"},{"op":"warm","value":30},
 *          {"op":"cool","value":30},{"op":"resize","max":1080},{"op":"text","text":"안녕","pos":"bottom","size":8,"color":"#FFFFFF"},{"op":"flip"}]
 */
object PhotoEdit {
    fun apply(src: Bitmap, ops: JSONArray): Pair<Bitmap, List<String>> {
        var b = src; val done = mutableListOf<String>()
        for (i in 0 until ops.length()) {
            val o = ops.optJSONObject(i) ?: JSONObject().put("op", ops.optString(i))
            val v = o.optDouble("value", 30.0).toFloat()
            when (o.optString("op").lowercase()) {
                "crop" -> { b = crop(b, o.optString("ratio", "1:1"), o.optString("pos", "center")); done.add("자르기 ${o.optString("ratio", "1:1")}") }
                "rotate" -> { val d = o.optInt("deg", 90); b = Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(d.toFloat()) }, true); done.add("돌리기 ${d}°") }
                "flip" -> { b = Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postScale(-1f, 1f) }, true); done.add("좌우 뒤집기") }
                "brightness" -> { b = color(b, brightness(v)); done.add("밝기 ${sign(v)}") }
                "contrast" -> { b = color(b, contrast(v)); done.add("대비 ${sign(v)}") }
                "saturation" -> { b = color(b, ColorMatrix().apply { setSaturation(1f + v / 100f) }); done.add("채도 ${sign(v)}") }
                "grayscale", "bw", "흑백" -> { b = color(b, ColorMatrix().apply { setSaturation(0f) }); done.add("흑백") }
                "sepia" -> { b = color(b, ColorMatrix().apply { setSaturation(0f); postConcat(ColorMatrix().apply { setScale(1.07f, 0.95f, 0.8f, 1f) }) }); done.add("세피아") }
                "warm" -> { b = color(b, tint(v / 100f, 0f, -v / 100f)); done.add("따뜻하게") }
                "cool" -> { b = color(b, tint(-v / 100f, 0f, v / 100f)); done.add("차갑게") }
                "resize" -> { val m = o.optInt("max", 1280); b = resize(b, m); done.add("크기 ${b.width}×${b.height}") }
                "text" -> { b = text(b, o); done.add("글자 \"${o.optString("text").take(12)}\"") }
            }
        }
        return b to done
    }

    private fun sign(v: Float) = if (v >= 0) "+${v.toInt()}" else "${v.toInt()}"

    fun crop(b: Bitmap, ratio: String, pos: String = "center"): Bitmap {
        val p = ratio.split(":", "/", "x").mapNotNull { it.trim().toFloatOrNull() }
        if (p.size != 2 || p[0] <= 0 || p[1] <= 0) return b
        val want = p[0] / p[1]; val have = b.width.toFloat() / b.height
        var w = b.width; var h = b.height
        if (have > want) w = (h * want).toInt() else h = (w / want).toInt()
        val x = when (pos) { "left" -> 0; "right" -> b.width - w; else -> (b.width - w) / 2 }
        val y = when (pos) { "top" -> 0; "bottom" -> b.height - h; else -> (b.height - h) / 2 }
        return Bitmap.createBitmap(b, x, y, w, h)
    }

    fun resize(b: Bitmap, max: Int): Bitmap {
        val big = maxOf(b.width, b.height); if (big <= max || max < 16) return b
        return Bitmap.createScaledBitmap(b, b.width * max / big, b.height * max / big, true)
    }

    private fun brightness(v: Float): ColorMatrix { val t = v * 2.55f
        return ColorMatrix(floatArrayOf(1f, 0f, 0f, 0f, t, 0f, 1f, 0f, 0f, t, 0f, 0f, 1f, 0f, t, 0f, 0f, 0f, 1f, 0f)) }
    private fun contrast(v: Float): ColorMatrix { val s = 1f + v / 100f; val t = 128f * (1f - s)
        return ColorMatrix(floatArrayOf(s, 0f, 0f, 0f, t, 0f, s, 0f, 0f, t, 0f, 0f, s, 0f, t, 0f, 0f, 0f, 1f, 0f)) }
    private fun tint(r: Float, g: Float, bl: Float) = ColorMatrix().apply { setScale(1f + r * 0.4f, 1f + g * 0.4f, 1f + bl * 0.4f, 1f) }

    private fun color(b: Bitmap, m: ColorMatrix): Bitmap {
        val out = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(b, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(m) })
        return out
    }

    private fun text(b: Bitmap, o: JSONObject): Bitmap {
        val s = o.optString("text"); if (s.isBlank()) return b
        val out = b.copy(Bitmap.Config.ARGB_8888, true); val cv = Canvas(out)
        val size = b.width * (o.optDouble("size", 7.0).toFloat().coerceIn(2f, 30f)) / 100f
        val col = runCatching { android.graphics.Color.parseColor(o.optString("color", "#FFFFFF")) }.getOrElse { 0xFFFFFFFF.toInt() }
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; color = col; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER
            setShadowLayer(size / 8, 0f, size / 16, 0xAA000000.toInt()) }
        val lines = s.split("\n")
        val lh = size * 1.25f
        val total = lh * lines.size
        val top = when (o.optString("pos", "bottom")) { "top" -> size * 1.4f; "center" -> (b.height - total) / 2 + size; else -> b.height - total - size * 0.6f + size }
        lines.forEachIndexed { k, l -> cv.drawText(l, b.width / 2f, top + k * lh, p) }
        return out
    }
}
