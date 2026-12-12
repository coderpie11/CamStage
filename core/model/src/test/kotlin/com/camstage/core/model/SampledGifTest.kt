package com.camstage.core.model

import java.awt.image.BufferedImage
import javax.imageio.ImageIO
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SampledGifTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun timedPartialFramesDisposeAndLoopOnSameCanvas() {
        val file = folder.newFile()
        // Logical screen 2x1, global black/red palette. Each frame writes one pixel.
        val header = "47494638396102000100800000000000ff0000"
        fun frame(x: String, flags: String, delay: String) =
            "21f904" + flags + delay + "0000002c" + x + "000000010001000002024c0100"
        val data = header + frame("00","04","00") + frame("01","0c","08") +
            frame("00","08","02") + frame("01","04","03") + "3b"
        file.writeBytes(data.chunked(2).map { it.toInt(16).toByte() }.toByteArray())
        SampledGif(file).use { gif ->
            val red = 0xffff0000.toInt()
            val buffer = gif.pixels
            repeat(3) {
                assertEquals(100, gif.advance())
                assertArrayEquals(intArrayOf(red,0), buffer)
                assertEquals(80, gif.advance())
                assertArrayEquals(intArrayOf(red,red), buffer)
                assertEquals(20, gif.advance())
                assertArrayEquals(intArrayOf(red,0), buffer)
                assertEquals(30, gif.advance())
                assertArrayEquals(intArrayOf(0,red), buffer)
            }
        }
    }

    @Test fun signaturesAndDeadlines() {
        val file = folder.newFile("old.jpg")
        file.writeText("GIF89a")
        assertTrue(file.hasGifHeader())
        file.writeBytes("RIFF0000WEBPANIM".toByteArray() + byteArrayOf(6,0,0,0) + ByteArray(6))
        assertTrue(file.hasAnimatedWebP())
        assertFalse(file.hasGifHeader())
        file.writeText("RIFF0000WEBPVP8 ANIM")
        assertFalse(file.hasAnimatedWebP())
        val clock = AnimationClock()
        assertTrue(clock.due(50))
        clock.advance(50, 10)
        assertFalse(clock.due(149))
        assertTrue(clock.due(150))
        clock.advance(153, 20)
        assertFalse(clock.due(169))
        assertTrue(clock.due(170))
        clock.advance(500, 0)
        assertFalse(clock.due(599))
        assertTrue(clock.due(600))
    }

    @Test fun interlacedDictionaryGrowthAndSamplingMatchReference() {
        val file = folder.newFile()
        val image = BufferedImage(329, 255, BufferedImage.TYPE_BYTE_INDEXED)
        val random = java.util.Random(42)
        for (y in 0 until image.height) for (x in 0 until image.width)
            image.raster.setSample(x,y,0,random.nextInt(256))
        ImageIO.write(image,"gif",file)
        val expected = ImageIO.read(file)
        SampledGif(file, 100).use { gif ->
            assertEquals(83,gif.outputWidth)
            assertEquals(64,gif.outputHeight)
            repeat(2) {
                gif.advance()
                for (y in 0 until gif.outputHeight) for (x in 0 until gif.outputWidth)
                    assertEquals(expected.getRGB(x*4,y*4),gif.pixels[y*gif.outputWidth+x])
            }
        }
    }
}
