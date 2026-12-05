package com.example.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import com.example.data.model.EffectsParams
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

object BitmapEffectsProcessor {

    fun applyAllEffects(
        pixels: IntArray,
        width: Int,
        height: Int,
        effects: EffectsParams
    ): IntArray {
        var current = pixels

        // 1. Spatial Blurs (Gaussian, Directional, Motion, Lens, Soft Focus)
        if (effects.gaussianBlur > 0.01f) {
            val r = (effects.gaussianBlur * 8f).roundToInt().coerceIn(1, 10)
            current = fastBoxBlur(current, width, height, r)
        }
        if (effects.directionalBlur > 0.01f) {
            val dist = (effects.directionalBlur * 14f).roundToInt().coerceIn(1, 16)
            current = applyDirectionalBlur(current, width, height, dist, angleRad = 0.35f)
        }
        if (effects.motionBlur > 0.01f) {
            val dist = (effects.motionBlur * 18f).roundToInt().coerceIn(1, 20)
            current = applyDirectionalBlur(current, width, height, dist, angleRad = 0f)
        }
        if (effects.lensBlur > 0.01f) {
            val r = (effects.lensBlur * 7f).roundToInt().coerceIn(1, 9)
            val blurred = fastBoxBlur(current, width, height, r)
            current = blendLensBokeh(current, blurred, width, height, effects.lensBlur)
        }
        if (effects.softFocus > 0.01f) {
            val soft = fastBoxBlur(current, width, height, 4)
            current = blendArrays(current, soft, effects.softFocus * 0.55f)
        }

        // 2. Optical & Refraction Effects (RGB Split, Chromatic Aberration, Glass, Glass Break)
        if (effects.rgbSplit > 0.01f || effects.chromaticAberration > 0.01f) {
            current = applyChromaticAndRgbSplit(
                current, width, height,
                rgbSplit = effects.rgbSplit,
                chromatic = effects.chromaticAberration
            )
        }
        if (effects.glassEffect > 0.01f) {
            current = applyGlassRefraction(current, width, height, effects.glassEffect)
        }
        if (effects.glassBreak > 0.01f) {
            current = applyGlassBreakShards(current, width, height, effects.glassBreak)
        }

        // 3. Glow, Bloom, Neon Glow, Cinematic Glow
        val totalGlow = max(max(effects.glow, effects.bloom), max(effects.neonGlow, effects.cinematicGlow))
        if (totalGlow > 0.01f) {
            current = applyGlowAndBloom(current, width, height, effects)
        }

        // 4. Stylistic Pixel Transforms (HDR Look, Vintage, Anime Color Style, Colorize, Film Grain, Vignette)
        val hasPixelFx = effects.hdrLook > 0.01f ||
            effects.vintageLook > 0.01f ||
            effects.animeColorStyle > 0.01f ||
            effects.colorize > 0.01f ||
            effects.filmGrain > 0.01f ||
            effects.vignette > 0.01f

        if (hasPixelFx) {
            applyPixelStylization(current, width, height, effects)
        }

        return current
    }

    fun fastBoxBlur(src: IntArray, width: Int, height: Int, radius: Int): IntArray {
        if (radius <= 0) return src
        val temp = IntArray(src.size)
        val out = IntArray(src.size)
        val div = radius * 2 + 1

        // Horizontal pass
        for (y in 0 until height) {
            val rowOffset = y * width
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (i in -radius..radius) {
                val px = src[rowOffset + i.coerceIn(0, width - 1)]
                rSum += (px shr 16) and 0xFF
                gSum += (px shr 8) and 0xFF
                bSum += px and 0xFF
            }
            for (x in 0 until width) {
                val idx = rowOffset + x
                val a = (src[idx] ushr 24) and 0xFF
                temp[idx] = (a shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                val addX = (x + radius + 1).coerceIn(0, width - 1)
                val subX = (x - radius).coerceIn(0, width - 1)
                val addPx = src[rowOffset + addX]
                val subPx = src[rowOffset + subX]
                rSum += ((addPx shr 16) and 0xFF) - ((subPx shr 16) and 0xFF)
                gSum += ((addPx shr 8) and 0xFF) - ((subPx shr 8) and 0xFF)
                bSum += (addPx and 0xFF) - (subPx and 0xFF)
            }
        }

        // Vertical pass
        for (x in 0 until width) {
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (i in -radius..radius) {
                val py = i.coerceIn(0, height - 1)
                val px = temp[py * width + x]
                rSum += (px shr 16) and 0xFF
                gSum += (px shr 8) and 0xFF
                bSum += px and 0xFF
            }
            for (y in 0 until height) {
                val idx = y * width + x
                val a = (temp[idx] ushr 24) and 0xFF
                out[idx] = (a shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                val addY = (y + radius + 1).coerceIn(0, height - 1)
                val subY = (y - radius).coerceIn(0, height - 1)
                val addPx = temp[addY * width + x]
                val subPx = temp[subY * width + x]
                rSum += ((addPx shr 16) and 0xFF) - ((subPx shr 16) and 0xFF)
                gSum += ((addPx shr 8) and 0xFF) - ((subPx shr 8) and 0xFF)
                bSum += (addPx and 0xFF) - (subPx and 0xFF)
            }
        }
        return out
    }

    private fun applyDirectionalBlur(
        src: IntArray,
        width: Int,
        height: Int,
        distance: Int,
        angleRad: Float
    ): IntArray {
        val out = IntArray(src.size)
        val dx = cos(angleRad)
        val dy = sin(angleRad)
        val samples = 7
        for (y in 0 until height) {
            for (x in 0 until width) {
                var r = 0
                var g = 0
                var b = 0
                for (s in -samples..samples) {
                    val step = (s.toFloat() / samples) * distance
                    val sx = (x + step * dx).roundToInt().coerceIn(0, width - 1)
                    val sy = (y + step * dy).roundToInt().coerceIn(0, height - 1)
                    val px = src[sy * width + sx]
                    r += (px shr 16) and 0xFF
                    g += (px shr 8) and 0xFF
                    b += px and 0xFF
                }
                val count = samples * 2 + 1
                val idx = y * width + x
                val a = (src[idx] ushr 24) and 0xFF
                out[idx] = (a shl 24) or ((r / count) shl 16) or ((g / count) shl 8) or (b / count)
            }
        }
        return out
    }

    private fun blendLensBokeh(
        sharp: IntArray,
        blurred: IntArray,
        width: Int,
        height: Int,
        intensity: Float
    ): IntArray {
        val out = IntArray(sharp.size)
        val cx = width * 0.5f
        val cy = height * 0.5f
        val maxDist = hypot(cx, cy).coerceAtLeast(1f)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val idx = y * width + x
                val distNorm = (hypot(x - cx, y - cy) / maxDist).coerceIn(0f, 1f)
                val t = ((distNorm - 0.22f) / 0.78f).coerceIn(0f, 1f) * intensity
                out[idx] = lerpPixel(sharp[idx], blurred[idx], t)
            }
        }
        return out
    }

    private fun applyChromaticAndRgbSplit(
        src: IntArray,
        width: Int,
        height: Int,
        rgbSplit: Float,
        chromatic: Float
    ): IntArray {
        val out = IntArray(src.size)
        val shiftX = (rgbSplit * 18f).roundToInt()
        val cx = width * 0.5f
        val cy = height * 0.5f

        for (y in 0 until height) {
            for (x in 0 until width) {
                val idx = y * width + x
                val caFactor = if (chromatic > 0.01f) {
                    val nx = (x - cx) / cx.coerceAtLeast(1f)
                    val ny = (y - cy) / cy.coerceAtLeast(1f)
                    chromatic * 14f * hypot(nx, ny)
                } else 0f

                val rx = (x + shiftX + caFactor.roundToInt()).coerceIn(0, width - 1)
                val bx = (x - shiftX - caFactor.roundToInt()).coerceIn(0, width - 1)
                val r = (src[y * width + rx] shr 16) and 0xFF
                val g = (src[idx] shr 8) and 0xFF
                val b = src[y * width + bx] and 0xFF
                val a = (src[idx] ushr 24) and 0xFF
                out[idx] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return out
    }

    private fun applyGlassRefraction(
        src: IntArray,
        width: Int,
        height: Int,
        intensity: Float
    ): IntArray {
        val out = IntArray(src.size)
        val amp = intensity * 14f
        val freq = 0.06f
        for (y in 0 until height) {
            for (x in 0 until width) {
                val offsetX = (sin(x * freq + y * 0.02f) * amp).roundToInt()
                val offsetY = (cos(y * freq - x * 0.02f) * amp).roundToInt()
                val sx = (x + offsetX).coerceIn(0, width - 1)
                val sy = (y + offsetY).coerceIn(0, height - 1)
                val refracted = src[sy * width + sx]
                val idx = y * width + x
                out[idx] = lerpPixel(src[idx], refracted, 0.85f)
            }
        }
        return out
    }

    private fun applyGlassBreakShards(
        src: IntArray,
        width: Int,
        height: Int,
        intensity: Float
    ): IntArray {
        val out = IntArray(src.size)
        val cx = width * 0.5f
        val cy = height * 0.5f
        val maxR = hypot(cx, cy).coerceAtLeast(1f)
        val numWedges = 14
        for (y in 0 until height) {
            for (x in 0 until width) {
                val dx = x - cx
                val dy = y - cy
                val r = hypot(dx, dy)
                val theta = kotlin.math.atan2(dy.toDouble(), dx.toDouble()).toFloat() + PI.toFloat()
                val wedgeIdx = floor((theta / (2f * PI.toFloat())) * numWedges).toInt()
                val ringIdx = floor((r / maxR) * 5f).toInt()
                val seed = ((wedgeIdx * 73 + ringIdx * 37) % 19) - 9
                val disp = (seed * intensity * 2.2f).roundToInt()
                val sx = (x + disp).coerceIn(0, width - 1)
                val sy = (y - disp / 2).coerceIn(0, height - 1)
                var px = src[sy * width + sx]

                // Highlight crack edges between shards
                val wedgeFrac = ((theta / (2f * PI.toFloat())) * numWedges) - wedgeIdx
                val ringFrac = ((r / maxR) * 5f) - ringIdx
                if (wedgeFrac < 0.03f || ringFrac < 0.035f) {
                    val crackAlpha = (intensity * 0.65f).coerceIn(0f, 0.8f)
                    px = lerpPixel(px, Color.rgb(215, 240, 255), crackAlpha)
                }
                out[y * width + x] = px
            }
        }
        return out
    }

    private fun applyGlowAndBloom(
        src: IntArray,
        width: Int,
        height: Int,
        effects: EffectsParams
    ): IntArray {
        val brightOnly = IntArray(src.size)
        val threshold = if (effects.neonGlow > 0.05f) 140 else 175
        for (i in src.indices) {
            val px = src[i]
            val r = (px shr 16) and 0xFF
            val g = (px shr 8) and 0xFF
            val b = px and 0xFF
            val lum = (r * 77 + g * 150 + b * 29) shr 8
            brightOnly[i] = if (lum > threshold) px else Color.BLACK
        }
        val blurRadius = (4 + (effects.bloom + effects.cinematicGlow) * 6).roundToInt().coerceIn(3, 12)
        val bloomMap = fastBoxBlur(brightOnly, width, height, blurRadius)
        val glowStrength = (
            effects.glow * 0.55f +
                effects.bloom * 0.75f +
                effects.neonGlow * 0.85f +
                effects.cinematicGlow * 0.65f
            ).coerceIn(0f, 1.5f)

        val out = IntArray(src.size)
        for (i in src.indices) {
            val s = src[i]
            val bl = bloomMap[i]
            val sr = (s shr 16) and 0xFF
            val sg = (s shr 8) and 0xFF
            val sb = s and 0xFF
            val br = (bl shr 16) and 0xFF
            val bg = (bl shr 8) and 0xFF
            val bb = bl and 0xFF

            // Neon bias pushes cyan/violet highlights
            val nr = (sr + br * glowStrength * (1f + effects.neonGlow * 0.25f)).roundToInt().coerceIn(0, 255)
            val ng = (sg + bg * glowStrength * (1f + effects.neonGlow * 0.1f)).roundToInt().coerceIn(0, 255)
            val nb = (sb + bb * glowStrength * (1f + effects.neonGlow * 0.45f)).roundToInt().coerceIn(0, 255)
            val a = (s ushr 24) and 0xFF
            out[i] = (a shl 24) or (nr shl 16) or (ng shl 8) or nb
        }
        return out
    }

    private fun applyPixelStylization(
        pixels: IntArray,
        width: Int,
        height: Int,
        effects: EffectsParams
    ) {
        val cx = width * 0.5f
        val cy = height * 0.5f
        val maxDist = hypot(cx, cy).coerceAtLeast(1f)
        val colorizeRgb = Color.HSVToColor(floatArrayOf(effects.colorizeHue, 0.7f, 1f))
        val colR = Color.red(colorizeRgb) / 255f
        val colG = Color.green(colorizeRgb) / 255f
        val colB = Color.blue(colorizeRgb) / 255f

        for (y in 0 until height) {
            for (x in 0 until width) {
                val idx = y * width + x
                val px = pixels[idx]
                val a = (px ushr 24) and 0xFF
                var r = ((px shr 16) and 0xFF) / 255f
                var g = ((px shr 8) and 0xFF) / 255f
                var b = (px and 0xFF) / 255f

                // HDR Look: local tone compression + micro pop
                if (effects.hdrLook > 0.01f) {
                    val h = effects.hdrLook
                    val lum = 0.299f * r + 0.587f * g + 0.114f * b
                    val lifted = kotlin.math.sqrt(lum.coerceAtLeast(0f))
                    val ratio = if (lum > 0.001f) (lum + (lifted - lum) * h * 0.65f) / lum else 1f
                    r = (r * ratio).coerceIn(0f, 1f)
                    g = (g * ratio).coerceIn(0f, 1f)
                    b = (b * ratio).coerceIn(0f, 1f)
                    // Boost saturation slightly
                    val avg = (r + g + b) / 3f
                    r = (avg + (r - avg) * (1f + h * 0.4f)).coerceIn(0f, 1f)
                    g = (avg + (g - avg) * (1f + h * 0.4f)).coerceIn(0f, 1f)
                    b = (avg + (b - avg) * (1f + h * 0.4f)).coerceIn(0f, 1f)
                }

                // Vintage Look: warm sepia fade + lifted blacks
                if (effects.vintageLook > 0.01f) {
                    val v = effects.vintageLook
                    val vr = (r * 0.393f + g * 0.769f + b * 0.189f).coerceIn(0f, 1f)
                    val vg = (r * 0.349f + g * 0.686f + b * 0.168f).coerceIn(0f, 1f)
                    val vb = (r * 0.272f + g * 0.534f + b * 0.131f).coerceIn(0f, 1f)
                    r = (r + (vr - r) * v * 0.75f + v * 0.05f).coerceIn(0f, 1f)
                    g = (g + (vg - g) * v * 0.75f + v * 0.03f).coerceIn(0f, 1f)
                    b = (b + (vb - b) * v * 0.75f + v * 0.02f).coerceIn(0f, 1f)
                }

                // Anime Color Style: cel-shaded quantization + vibrant boost
                if (effects.animeColorStyle > 0.01f) {
                    val an = effects.animeColorStyle
                    val levels = (10f - an * 5f).coerceIn(4f, 10f)
                    val qr = (floor(r * levels) / levels).coerceIn(0f, 1f)
                    val qg = (floor(g * levels) / levels).coerceIn(0f, 1f)
                    val qb = (floor(b * levels) / levels).coerceIn(0f, 1f)
                    r = (r + (qr - r) * an * 0.65f)
                    g = (g + (qg - g) * an * 0.65f)
                    b = (b + (qb - b) * an * 0.65f)
                    val avg = (r + g + b) / 3f
                    r = (avg + (r - avg) * (1f + an * 0.55f)).coerceIn(0f, 1f)
                    g = (avg + (g - avg) * (1f + an * 0.55f)).coerceIn(0f, 1f)
                    b = (avg + (b - avg) * (1f + an * 0.55f)).coerceIn(0f, 1f)
                }

                // Colorize
                if (effects.colorize > 0.01f) {
                    val lum = 0.299f * r + 0.587f * g + 0.114f * b
                    val t = effects.colorize
                    r = (r + (lum * colR - r) * t).coerceIn(0f, 1f)
                    g = (g + (lum * colG - g) * t).coerceIn(0f, 1f)
                    b = (b + (lum * colB - b) * t).coerceIn(0f, 1f)
                }

                // Film Grain (deterministic spatial hash for flicker-free preview)
                if (effects.filmGrain > 0.01f) {
                    val hash = ((x * 374761393 + y * 668265263) xor (x * y)) and 0xFF
                    val noise = ((hash / 255f) - 0.5f) * effects.filmGrain * 0.24f
                    r = (r + noise).coerceIn(0f, 1f)
                    g = (g + noise).coerceIn(0f, 1f)
                    b = (b + noise).coerceIn(0f, 1f)
                }

                // Vignette
                if (effects.vignette > 0.01f) {
                    val dist = (hypot(x - cx, y - cy) / maxDist).coerceIn(0f, 1f)
                    val vig = (1f - (dist * dist * effects.vignette * 0.85f)).coerceIn(0.15f, 1f)
                    r *= vig
                    g *= vig
                    b *= vig
                }

                pixels[idx] = (a shl 24) or
                    ((r * 255f).roundToInt().coerceIn(0, 255) shl 16) or
                    ((g * 255f).roundToInt().coerceIn(0, 255) shl 8) or
                    (b * 255f).roundToInt().coerceIn(0, 255)
            }
        }
    }

    fun applyOpticalOverlays(bitmap: Bitmap, effects: EffectsParams): Bitmap {
        if (effects.lightLeak <= 0.01f && effects.lensFlare <= 0.01f) return bitmap
        val canvas = Canvas(bitmap)
        val w = bitmap.width.toFloat()
        val h = bitmap.height.toFloat()

        if (effects.lightLeak > 0.01f) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
                shader = LinearGradient(
                    0f, 0f, w * 0.65f, h * 0.7f,
                    intArrayOf(
                        Color.argb((effects.lightLeak * 170).roundToInt().coerceIn(0, 255), 255, 110, 48),
                        Color.argb((effects.lightLeak * 110).roundToInt().coerceIn(0, 255), 255, 55, 145),
                        Color.TRANSPARENT
                    ),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, w, h, paint)
        }

        if (effects.lensFlare > 0.01f) {
            val fx = w * 0.76f
            val fy = h * 0.24f
            val flarePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
                shader = RadialGradient(
                    fx, fy, min(w, h) * 0.45f,
                    intArrayOf(
                        Color.argb((effects.lensFlare * 210).roundToInt().coerceIn(0, 255), 210, 245, 255),
                        Color.argb((effects.lensFlare * 120).roundToInt().coerceIn(0, 255), 90, 175, 255),
                        Color.TRANSPARENT
                    ),
                    floatArrayOf(0f, 0.32f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawCircle(fx, fy, min(w, h) * 0.45f, flarePaint)

            // Anamorphic horizontal streak
            val streakPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
                shader = LinearGradient(
                    0f, fy, w, fy,
                    intArrayOf(
                        Color.TRANSPARENT,
                        Color.argb((effects.lensFlare * 145).roundToInt().coerceIn(0, 255), 0, 215, 255),
                        Color.TRANSPARENT
                    ),
                    null,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, fy - h * 0.025f, w, fy + h * 0.025f, streakPaint)
        }

        return bitmap
    }

    fun drawTextOverlay(
        bitmap: Bitmap,
        overlayText: String,
        subtitleText: String,
        position: com.example.data.model.TextOverlayPosition
    ) {
        if (overlayText.isBlank() && subtitleText.isBlank()) return
        val canvas = Canvas(bitmap)
        val w = bitmap.width.toFloat()
        val h = bitmap.height.toFloat()

        if (overlayText.isNotBlank()) {
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = (h * 0.055f).coerceIn(22f, 84f)
                textAlign = Paint.Align.CENTER
                isFakeBoldText = true
                setShadowLayer(8f, 0f, 3f, Color.argb(200, 0, 0, 0))
            }
            val y = when (position) {
                com.example.data.model.TextOverlayPosition.TOP -> h * 0.14f
                com.example.data.model.TextOverlayPosition.CENTER -> h * 0.52f
                com.example.data.model.TextOverlayPosition.BOTTOM -> h * 0.86f
            }
            canvas.drawText(overlayText, w * 0.5f, y, textPaint)
        }

        if (subtitleText.isNotBlank()) {
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = (h * 0.038f).coerceIn(16f, 54f)
                textAlign = Paint.Align.CENTER
            }
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(170, 8, 12, 22)
            }
            val textWidth = subPaint.measureText(subtitleText)
            val padH = 22f
            val padV = 12f
            val cy = h * 0.92f
            canvas.drawRoundRect(
                w * 0.5f - textWidth * 0.5f - padH,
                cy - subPaint.textSize - padV,
                w * 0.5f + textWidth * 0.5f + padH,
                cy + padV,
                16f, 16f, bgPaint
            )
            canvas.drawText(subtitleText, w * 0.5f, cy, subPaint)
        }
    }

    private fun blendArrays(a: IntArray, b: IntArray, t: Float): IntArray {
        val out = IntArray(a.size)
        for (i in a.indices) {
            out[i] = lerpPixel(a[i], b[i], t)
        }
        return out
    }

    private fun lerpPixel(p1: Int, p2: Int, t: Float): Int {
        val ct = t.coerceIn(0f, 1f)
        val a = (p1 ushr 24) and 0xFF
        val r1 = (p1 shr 16) and 0xFF
        val g1 = (p1 shr 8) and 0xFF
        val b1 = p1 and 0xFF
        val r2 = (p2 shr 16) and 0xFF
        val g2 = (p2 shr 8) and 0xFF
        val b2 = p2 and 0xFF
        val r = (r1 + (r2 - r1) * ct).roundToInt().coerceIn(0, 255)
        val g = (g1 + (g2 - g1) * ct).roundToInt().coerceIn(0, 255)
        val b = (b1 + (b2 - b1) * ct).roundToInt().coerceIn(0, 255)
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }
}
