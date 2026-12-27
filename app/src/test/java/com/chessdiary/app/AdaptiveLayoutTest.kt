package com.chessdiary.app

import androidx.compose.ui.unit.dp
import com.chessdiary.app.ui.components.shouldUseTwoPane
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveLayoutTest {
    @Test
    fun portraitTabletKeepsSinglePane() {
        assertFalse(shouldUseTwoPane(width = 800.dp, height = 1280.dp))
    }

    @Test
    fun portraitPhoneKeepsSinglePane() {
        assertFalse(shouldUseTwoPane(width = 412.dp, height = 915.dp))
    }

    @Test
    fun landscapeTabletUsesTwoPane() {
        assertTrue(shouldUseTwoPane(width = 1280.dp, height = 800.dp))
        assertTrue(shouldUseTwoPane(width = 1024.dp, height = 768.dp))
    }

    @Test
    fun narrowLandscapeStaysSinglePane() {
        assertFalse(shouldUseTwoPane(width = 568.dp, height = 320.dp))
    }
}
