package com.pockethub.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhMotionTest {

    @Test
    fun easingFamilyStartsAndEndsAtTheEndpoints() {
        listOf(
            PhEasing.Emphasized,
            PhEasing.Exit,
            PhEasing.Overshoot,
            PhEasing.Gliding,
        ).forEach { easing ->
            assertEquals(0f, easing.transform(0f), 0.0001f)
            assertEquals(1f, easing.transform(1f), 0.0001f)
        }
    }

    @Test
    fun overshootCurveActuallyOvershoots() {
        val peak = (1..99).maxOf { PhEasing.Overshoot.transform(it / 100f) }
        assertTrue("expected a peak above 1f, got $peak", peak > 1f)
    }

    @Test
    fun eachStyleOwnsADistinctPressFeel() {
        val dark = styleDef(AppStyle.LinearDark).tokens
        val lavender = styleDef(AppStyle.Lavender).tokens
        val paper = styleDef(AppStyle.Paper).tokens

        assertEquals(0.5f, dark.pressDamping, 0f)
        assertEquals(0.4f, lavender.pressDamping, 0f)
        assertEquals(0.75f, paper.pressDamping, 0f)
        assertTrue(dark.pressStiffness != lavender.pressStiffness)
        assertTrue(dark.allowGlass)
        assertFalse(paper.allowGlass)
    }
}
