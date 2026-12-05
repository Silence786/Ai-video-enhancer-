package com.example

import com.example.engine.CubeLutParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ExampleUnitTest {
    @Test
    fun cubeLutParser_parsesAndInterpolates3DLut() {
        val tmp = File.createTempFile("test_lut", ".cube")
        try {
            tmp.writeText(
                """
                TITLE "Unit Test LUT"
                LUT_3D_SIZE 2
                0.0 0.0 0.0
                1.0 0.0 0.0
                0.0 1.0 0.0
                1.0 1.0 0.0
                0.0 0.0 1.0
                1.0 0.0 1.0
                0.0 1.0 1.0
                1.0 1.0 1.0
                """.trimIndent()
            )
            val lut = CubeLutParser.parseFile(tmp)
            assertEquals("Unit Test LUT", lut.title)
            assertEquals(2, lut.size)
            val mid = lut.sample(0.5f, 0.5f, 0.5f)
            assertTrue(kotlin.math.abs(mid.first - 0.5f) < 0.001f)
            assertTrue(kotlin.math.abs(mid.second - 0.5f) < 0.001f)
            assertTrue(kotlin.math.abs(mid.third - 0.5f) < 0.001f)
        } finally {
            tmp.delete()
        }
    }
}
