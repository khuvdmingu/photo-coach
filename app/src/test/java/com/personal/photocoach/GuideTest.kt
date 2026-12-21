package com.personal.photocoach

import com.personal.photocoach.camera.Comparison
import com.personal.photocoach.coach.*
import com.personal.photocoach.ui.GuideSession
import org.junit.Assert.*
import org.junit.Test

class GuideTest {
    @Test fun wipeFollowsDisplayLeftEdge() {
        for (q in listOf(0, 1, 3)) {
            val mask = Comparison(q, 0.5f)
            for (p in listOf(Spot(.1f,.2f), Spot(.9f,.8f))) {
                assertEquals(p.upright(q).x, mask.x*p.x + mask.y*p.y + mask.offset, 0.0001f)
            }
        }
        assertEquals(1f, Comparison(0, 2f).limit, 0f)
        assertEquals(0f, Comparison(0, -1f).limit, 0f)
    }

    @Test fun targetStaysOnThirdAfterCrop() {
        for (guide in LayoutGuide.entries) {
            val crop = Aim(guide, Spot(.5f,.5f), 1f, 1.4f)
            assertEquals(guide.target.x, (crop.target.x - .5f) * crop.scale + .5f, .0001f)
            assertTrue(crop.copy(point = crop.target).aligned)
            assertFalse(crop.copy(point = Spot(.8f,.5f)).aligned)
        }
    }

    @Test fun recommendationsRespectCurrentRange() {
        assertEquals(1.4f, guideZoom(1f, 10f, LayoutGuide.CENTER), .0001f)
        assertEquals(1.1f, guideZoom(1f, 1.1f, LayoutGuide.CENTER), .0001f)
        assertEquals(8f, guideZoom(8f, 10f, LayoutGuide.LEFT), .0001f)
        assertEquals(LayoutGuide.RIGHT, LayoutGuide.suggest(Spot(.76f,.5f), false))
        assertEquals(LayoutGuide.STREET, LayoutGuide.suggest(Spot(.5f,.5f), true))
    }

    private fun pattern(x: Int) = IntArray(64*80) { index ->
        if (index % 64 in x..x+5 && index / 64 in 36..44) 210 else 30
    }

    @Test fun followsSubjectAndRejectsBlankFrame() {
        val tracker = SpotTracker()
        val blank = IntArray(64*80) { 30 }
        assertNull(tracker.update(blank))
        val start = requireNotNull(tracker.update(pattern(20)))
        val end = requireNotNull(tracker.update(pattern(25)))
        assertEquals(5f / 64, end.x - start.x, .001f)
        assertNull(tracker.update(blank))
    }

    /** 가운데에 큰 것, 오른쪽에 작은 것 */
    private fun two(small: Int) = IntArray(64*80) { index ->
        val x = index % 64
        val y = index / 64
        if (x in 29..34 && y in 34..45) 230 else if (x in small..small+3 && y in 37..41) 170 else 30
    }

    @Test fun keepsTappedSubjectAcrossZoom() {
        val session = GuideSession()
        val tap = Spot(47f / 64, .5f)
        session.select(tap)
        session.follow(1f)
        val tracker = session.tracker
        val first = requireNotNull(tracker.update(two(45), session.tapped))
        session.tapped = null
        assertEquals(tap.x, first.x, .05f)
        // 배율이 그대로면 같은 추적기로 같은 것을 이어 본다
        session.follow(1f)
        assertSame(tracker, session.tracker)
        assertNull(session.tapped)
        assertEquals(first.x, requireNotNull(session.tracker.update(two(45))).x, .001f)
        // 배율이 바뀌면 옮겨 갔을 자리에서 찾는다
        session.follow(1.2f)
        val want = requireNotNull(first.zoomed(1.2f))
        assertEquals(want.x, requireNotNull(session.tapped).x, .001f)
        val moved = requireNotNull(session.tracker.update(two((want.x * 64).toInt() - 1), session.tapped))
        assertEquals(want.x, moved.x, .06f)
        assertNull(Spot(.9f, .5f).zoomed(2f))
    }

    @Test fun tapOverridesPreviousLocation() {
        val tracker = SpotTracker()
        val first = requireNotNull(tracker.update(pattern(20)))
        val second = requireNotNull(tracker.update(pattern(44), Spot(.69f, .5f)))
        assertTrue(second.x > first.x + .25f)
    }
}
