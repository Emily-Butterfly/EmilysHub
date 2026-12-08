package de.emilyshub.learning

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OcclusionGeometryTest {

    @Test
    fun `normalize clamps coordinates to 0 to 1 and handles reverse drag`() {
        val rect = OcclusionGeometry.normalize(
            x1 = 0.8f,
            y1 = 1.2f,
            x2 = -0.1f,
            y2 = 0.3f,
            id = "r1",
            group = "o1",
            label = "Aorta",
        )
        assertNotNull(rect)
        rect!!
        assertEquals(0f, rect.x, 0.0001f)
        assertEquals(0.3f, rect.y, 0.0001f)
        assertEquals(0.8f, rect.w, 0.0001f)
        assertEquals(0.7f, rect.h, 0.0001f)
        assertEquals("o1", rect.group)
        assertEquals("Aorta", rect.label)
    }

    @Test
    fun `normalize rejects tiny accidental taps below minimum size`() {
        val tiny = OcclusionGeometry.normalize(0.5f, 0.5f, 0.505f, 0.505f, id = "r1", group = "o1")
        assertNull(tiny)
    }

    @Test
    fun `groups preserves distinct Teilfrage keys in first-appearance order for single and grouped rects`() {
        val rects = listOf(
            OcclusionRect("r1", 0.1f, 0.1f, 0.2f, 0.1f, group = "o1", label = "V. cava superior"),
            OcclusionRect("r2", 0.4f, 0.2f, 0.2f, 0.1f, group = "o2", label = "Aorta"),
            OcclusionRect("r3", 0.1f, 0.5f, 0.2f, 0.1f, group = "o1", label = "V. cava inferior"),
        )
        assertEquals(listOf("o1", "o2"), OcclusionGeometry.groups(rects))
        assertEquals("o3", OcclusionGeometry.nextGroupKey(rects))
    }

    @Test
    fun `encode and decode round-trip relative rectangles cleanly`() {
        val rects = listOf(
            OcclusionRect("r1", 0.125f, 0.25f, 0.3f, 0.15f, group = "o1", label = "N. vagus"),
            OcclusionRect("r2", 0.5f, 0.6f, 0.2f, 0.2f, group = "o2"),
        )
        val json = OcclusionGeometry.encode(rects)
        val decoded = OcclusionGeometry.decode(json)
        assertEquals(rects.size, decoded.size)
        assertEquals(rects[0].id, decoded[0].id)
        assertEquals(rects[0].x, decoded[0].x, 0.0001f)
        assertEquals(rects[0].y, decoded[0].y, 0.0001f)
        assertEquals(rects[0].w, decoded[0].w, 0.0001f)
        assertEquals(rects[0].h, decoded[0].h, 0.0001f)
        assertEquals(rects[0].group, decoded[0].group)
        assertEquals(rects[0].label, decoded[0].label)
        assertEquals(rects[1].group, decoded[1].group)
    }

    @Test
    fun `decode returns empty list for null, blank, or malformed JSON`() {
        assertTrue(OcclusionGeometry.decode(null).isEmpty())
        assertTrue(OcclusionGeometry.decode("   ").isEmpty())
        assertTrue(OcclusionGeometry.decode("{not-an-array").isEmpty())
    }
}
