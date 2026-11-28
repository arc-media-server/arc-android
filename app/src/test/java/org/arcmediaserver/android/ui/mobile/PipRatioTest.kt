package org.arcmediaserver.android.ui.mobile

import android.util.Rational
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The picture-in-picture window's shape: the video's, within Android's limits. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class PipRatioTest {
    @Test
    fun theVideosOwnShape() {
        assertEquals(Rational(1920, 1080), pipRatio(1920, 1080))
        assertEquals(Rational(3840, 1608), pipRatio(3840, 1608))
    }

    @Test
    fun sixteenByNineUntilTheVideoIsKnown() {
        assertEquals(Rational(16, 9), pipRatio(0, 0))
        assertEquals(Rational(16, 9), pipRatio(1920, 0))
    }

    @Test
    fun keptWithinAndroidsLimits() {
        // Android refuses a window wider than 2.39:1 or taller than 1:2.39.
        assertEquals(Rational(239, 100), pipRatio(4000, 1000))
        assertEquals(Rational(100, 239), pipRatio(500, 2000))
    }
}
