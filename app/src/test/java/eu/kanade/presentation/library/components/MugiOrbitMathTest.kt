package eu.kanade.presentation.library.components

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.abs

class MugiOrbitMathTest {
    private val vw = 1080f

    @Test fun `shelf at rest is the exact flat grid`() {
        for (col in 0 until 3) {
            val p = shelfPose(0f, col, 3, vw, 24f)
            val width = (vw - 2 * 24f) / 3
            assertEquals((col - 1) * (width + 24f), p.x, 0.001f)
            assertEquals(0f, p.y); assertEquals(0f, p.z); assertEquals(0f, p.yaw)
            assertEquals(1f, p.scale); assertEquals(1f, p.brightness)
        }
    }

    @Test fun `shelfPoseAt at rest keeps the offset`() {
        val p = shelfPoseAt(0f, 123f, 3, vw)
        assertEquals(123f, p.x); assertEquals(0f, p.yaw); assertEquals(1f, p.scale)
    }

    @Test fun `shelf orbit curves backward and mirrors by direction`() {
        val a = shelfPoseAt(0.5f, 0f, 3, vw)
        val b = shelfPoseAt(-0.5f, 0f, 3, vw)
        assertTrue(a.z < 0f, "moving books go back in depth")
        assertEquals(a.x, -b.x, 0.01f)
        assertEquals(a.yaw, -b.yaw, 0.01f)
        assertTrue(a.brightness > 0.85f, "nearly no fading")
    }

    @Test fun `chapter orbit front cover is flat at rest`() {
        assertEquals(RestPose, chapterPose(0f, 200f))
        val out = chapterPose(-0.6f, 200f)
        val inc = chapterPose(0.4f, 200f)
        assertTrue(out.x < 0f && inc.x > 0f)
        assertTrue(out.z < 0f && inc.z < 0f)
    }

    @Test fun `momentum moves at most two categories and clamps`() {
        assertEquals(1, snapTarget(0.2f, 3f, 10))
        assertEquals(2, snapTarget(0.6f, 100f, 10)) // 0.6 + 1.5 = 2.1 → 2
        assertEquals(0, snapTarget(0.4f, -100f, 10))
        assertEquals(4, snapTarget(4.2f, 50f, 5))
        assertEquals(3, snapTarget(3.3f, 0f, 10))
        assertTrue(abs(snapTarget(5f, 1000f) - 5) <= 2)
    }

    @Test fun `reverse mid flight snaps back`() {
        // dragged 40% toward the next category, then flicked back
        assertEquals(0, snapTarget(0.4f, -4f, 3))
    }

    @Test fun `horizontal intent needs slop and a sideways angle`() {
        assertFalse(horizontalIntent(5f, 0f, 8f))
        assertTrue(horizontalIntent(20f, 5f, 8f))
        assertFalse(horizontalIntent(20f, 18f, 8f))
    }

    @Test fun `horizon centre is larger and brighter than neighbours`() {
        val (cs, ca) = horizonLabel(0f)
        val (ns, na) = horizonLabel(1f)
        assertTrue(cs > ns && ca > na)
        assertEquals(0f, horizonLabel(2f).second)
        assertEquals(1f, horizonStretch(0f))
        assertTrue(horizonStretch(0.5f) > 1f)
    }

    @Test fun `privacy flip goes edge on then back to flat`() {
        assertEquals(0f, flipRotation(0f), 0.001f)
        val split = FLIP_OUT_MS.toFloat() / (FLIP_OUT_MS + FLIP_IN_MS)
        assertEquals(90f, abs(flipRotation(split - 0.0001f)), 0.1f)
        assertEquals(0f, flipRotation(1f), 0.001f)
        assertFalse(flipPastMidpoint(split - 0.01f))
        assertTrue(flipPastMidpoint(split))
    }

    @Test fun `projected scale shrinks with depth`() {
        val p = OrbitPose(0f, 0f, -300f, 0f, 1f, 1f)
        assertTrue(projectedScale(p, 2000f) < 1f)
        assertEquals(1f, projectedScale(RestPose, 2000f), 0.0001f)
    }

    @Test fun `wrapped distance`() {
        assertEquals(1f, wrappedDistance(0, 9f, 10), 0.0001f)
        assertEquals(-1f, wrappedDistance(9, 0f, 10), 0.0001f)
    }

    @Test
    fun `books turn on their spines only while the shelf turns, toward the travel, within 22 degrees`() {
        // flat at rest
        org.junit.jupiter.api.Assertions.assertEquals(0f, bookTurnYaw(0f, 0.5f))
        // largest mid-turn, small near the ends
        val mid = bookTurnYaw(0.5f, 0f)
        val early = bookTurnYaw(0.1f, 0f)
        org.junit.jupiter.api.Assertions.assertTrue(mid > early && early > 0f)
        // direction follows the turn
        org.junit.jupiter.api.Assertions.assertTrue(bookTurnYaw(-0.5f, 0f) < 0f)
        // never more than 22°, for any book position
        for (d in listOf(-1f, -0.5f, -0.2f, 0.2f, 0.5f, 1f)) for (rel in listOf(-1f, 0f, 1f)) {
            org.junit.jupiter.api.Assertions.assertTrue(kotlin.math.abs(bookTurnYaw(d, rel)) <= 22f)
        }
    }
}
