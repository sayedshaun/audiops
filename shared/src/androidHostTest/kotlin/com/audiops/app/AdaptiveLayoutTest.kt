package com.audiops.app

import androidx.compose.ui.unit.dp
import com.audiops.app.ui.usesTwoPanes
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveLayoutTest {
    @Test
    fun phonesAndUnfoldedFoldablesStaySinglePane() {
        assertFalse(usesTwoPanes(360.dp)) // small phone
        assertFalse(usesTwoPanes(411.dp)) // phone
        assertFalse(usesTwoPanes(840.dp)) // Pixel Fold, unfolded
        assertFalse(usesTwoPanes(899.dp))
    }

    @Test
    fun tabletsUseTwoPanes() {
        assertTrue(usesTwoPanes(900.dp))
        assertTrue(usesTwoPanes(1280.dp)) // Pixel Tablet, landscape
    }
}
