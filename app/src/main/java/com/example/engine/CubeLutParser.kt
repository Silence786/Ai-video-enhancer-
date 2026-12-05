package com.example.engine

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import kotlin.math.floor

data class CubeLut3D(
    val title: String,
    val size: Int,
    val table: FloatArray // size^3 * 3 (RGB)
) {
    fun sample(r: Float, g: Float, b: Float): Triple<Float, Float, Float> {
        val maxIdx = (size - 1).toFloat()
        val rx = (r.coerceIn(0f, 1f) * maxIdx)
        val gx = (g.coerceIn(0f, 1f) * maxIdx)
        val bx = (b.coerceIn(0f, 1f) * maxIdx)

        val r0 = floor(rx).toInt().coerceIn(0, size - 1)
        val g0 = floor(gx).toInt().coerceIn(0, size - 1)
        val b0 = floor(bx).toInt().coerceIn(0, size - 1)
        val r1 = (r0 + 1).coerceAtMost(size - 1)
        val g1 = (g0 + 1).coerceAtMost(size - 1)
        val b1 = (b0 + 1).coerceAtMost(size - 1)

        val dr = rx - r0
        val dg = gx - g0
        val db = bx - b0

        fun getVal(ri: Int, gi: Int, bi: Int): Triple<Float, Float, Float> {
            val idx = ((bi * size * size) + (gi * size) + ri) * 3
            return Triple(table[idx], table[idx + 1], table[idx + 2])
        }

        val c000 = getVal(r0, g0, b0)
        val c100 = getVal(r1, g0, b0)
        val c010 = getVal(r0, g1, b0)
        val c110 = getVal(r1, g1, b0)
        val c001 = getVal(r0, g0, b1)
        val c101 = getVal(r1, g0, b1)
        val c011 = getVal(r0, g1, b1)
        val c111 = getVal(r1, g1, b1)

        fun lerp(a: Float, bVal: Float, t: Float) = a + (bVal - a) * t

        fun interpChannel(
            v000: Float, v100: Float, v010: Float, v110: Float,
            v001: Float, v101: Float, v011: Float, v111: Float
        ): Float {
            val c00 = lerp(v000, v100, dr)
            val c10 = lerp(v010, v110, dr)
            val c01 = lerp(v001, v101, dr)
            val c11 = lerp(v011, v111, dr)
            val c0 = lerp(c00, c10, dg)
            val c1 = lerp(c01, c11, dg)
            return lerp(c0, c1, db).coerceIn(0f, 1f)
        }

        return Triple(
            interpChannel(c000.first, c100.first, c010.first, c110.first, c001.first, c101.first, c011.first, c111.first),
            interpChannel(c000.second, c100.second, c010.second, c110.second, c001.second, c101.second, c011.second, c111.second),
            interpChannel(c000.third, c100.third, c010.third, c110.third, c001.third, c101.third, c011.third, c111.third)
        )
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CubeLut3D) return false
        return title == other.title && size == other.size && table.contentEquals(other.table)
    }

    override fun hashCode(): Int {
        var result = title.hashCode()
        result = 31 * result + size
        result = 31 * result + table.contentHashCode()
        return result
    }
}

object CubeLutParser {
    fun importAndParse(context: Context, uri: Uri): Result<Pair<String, CubeLut3D>> {
        return try {
            val displayName = queryName(context, uri) ?: "custom_lut.cube"
            if (!displayName.lowercase().endsWith(".cube")) {
                return Result.failure(IllegalArgumentException("Only .cube 3D LUT files are supported."))
            }
            val lutDir = File(context.filesDir, "luts").apply { mkdirs() }
            val destFile = File(lutDir, "${System.currentTimeMillis()}_${displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")}")
            context.contentResolver.openInputStream(uri)?.use { input ->
                destFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: return Result.failure(IllegalStateException("Unable to read selected LUT file."))

            val parsed = parseFile(destFile)
            Result.success(destFile.absolutePath to parsed)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun parseFile(file: File): CubeLut3D {
        var title = file.nameWithoutExtension
        var lutSize = 0
        val values = ArrayList<Float>(33 * 33 * 33 * 3)

        BufferedReader(InputStreamReader(file.inputStream())).use { reader ->
            var line: String? = reader.readLine()
            while (line != null) {
                val trimmed = line.trim()
                if (trimmed.isNotEmpty() && !trimmed.startsWith("#")) {
                    when {
                        trimmed.startsWith("TITLE") -> {
                            title = trimmed.removePrefix("TITLE").trim().trim('"')
                        }
                        trimmed.startsWith("LUT_3D_SIZE") -> {
                            lutSize = trimmed.removePrefix("LUT_3D_SIZE").trim().toIntOrNull() ?: 0
                        }
                        trimmed.startsWith("DOMAIN_") || trimmed.startsWith("LUT_1D_SIZE") -> {
                            // Ignore metadata lines
                        }
                        else -> {
                            val parts = trimmed.split(Regex("\\s+"))
                            if (parts.size >= 3) {
                                val r = parts[0].toFloatOrNull()
                                val g = parts[1].toFloatOrNull()
                                val b = parts[2].toFloatOrNull()
                                if (r != null && g != null && b != null) {
                                    values.add(r.coerceIn(0f, 1f))
                                    values.add(g.coerceIn(0f, 1f))
                                    values.add(b.coerceIn(0f, 1f))
                                }
                            }
                        }
                    }
                }
                line = reader.readLine()
            }
        }

        if (lutSize !in 2..65 || values.size < lutSize * lutSize * lutSize * 3) {
            throw IllegalArgumentException("Invalid or corrupted .cube 3D LUT file (expected ${lutSize}^3 RGB entries).")
        }

        val exact = FloatArray(lutSize * lutSize * lutSize * 3) { idx -> values[idx] }
        return CubeLut3D(title = title, size = lutSize, table = exact)
    }

    private fun queryName(context: Context, uri: Uri): String? {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) return c.getString(0)
        }
        return uri.lastPathSegment
    }
}
