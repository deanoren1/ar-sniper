package com.arsniper.ml

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PhotoPrepTest {
    @Test
    fun halfNumbersComeBackTheSame() {
        for (h in 0 until 0x7c00) {
            assertEquals(h, PackedModel.floatToHalf(PackedModel.halfToFloat(h)))
            assertEquals(h or 0x8000, PackedModel.floatToHalf(PackedModel.halfToFloat(h or 0x8000)))
        }
    }

    @Test
    fun onlySquaresNearTheRemovedPersonAreDropped() {
        val w = 1000
        val h = 500
        val mask = PersonMask(w, h, BooleanArray(w * h))
        mask.paintCircle(100, 250, 40, true)
        val old = PhotoPrep.Squares(w, h, "a")
        val sq = PhotoPrep.Squares(w, h, "b", old, mask)
        for (left in listOf(0, 300, 625)) old.put(PhotoPrep.Square(left, 0, 375, ByteArray(1), FloatArray(1)))
        assertNull(sq.get(0, 0, 375))
        assertNotNull(sq.get(300, 0, 375))
        assertNotNull(sq.get(625, 0, 375))
        // scanned again after the removal
        sq.put(PhotoPrep.Square(0, 0, 375, ByteArray(1), FloatArray(1)))
        assertNotNull(sq.get(0, 0, 375))
    }

    @Test
    fun gridIsTheOldGrid() {
        val g = SamAuto.gridPoints()
        assertEquals(84, g.size)
        assertEquals(0.04f + 0.92f * 0.5f / 12, g[0].first, 0f)
        assertEquals(0.08f + 0.88f * 4.5f / 7, g[0].second, 0f)
    }
}
