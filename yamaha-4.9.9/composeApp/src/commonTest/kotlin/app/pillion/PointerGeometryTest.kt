package app.pillion

import app.pillion.core.*
import kotlin.test.*

class PointerGeometryTest {
    @Test fun landscapeBarsExcluded() {
        val r = PointerArea.fit(640, 360, 3120, 1440)!!
        assertEquals(0f, r.left, .01f)
        assertEquals(32.30769f, r.top, .01f)
        assertEquals(319.5f, r.map(PointerPoint()).x, .01f)
        assertEquals(179.5f, r.map(PointerPoint()).y, .01f)
    }
    @Test fun portraitBarsExcluded() {
        val r = PointerArea.fit(640, 360, 1080, 2400)!!
        assertEquals(239f, r.left, .01f)
        assertEquals(162f, r.w, .01f)
        assertNull(PointerArea.fit(640, 360, 0, 0))
    }
    @Test fun mapWindowWithOffset() {
        val app = PointerArea(80f, 20f, 1920f, 960f)
        val r = PointerArea.target(2160,1080,1920,960,app)!!
        assertEquals(PointerPoint(80f,20f), r.map(PointerPoint(0f,0f)))
        assertEquals(PointerPoint(1999f,979f), r.map(PointerPoint(1f,1f)))
    }
    @Test fun fullDisplayIncludesInsets() {
        val r = PointerArea.target(2400,1080,2400,1080,null)!!
        assertEquals(PointerPoint(2399f,1079f), r.map(PointerPoint(1f,1f)))
    }
    @Test fun rejectUnmatchedOrOffscreenWindow() {
        assertNull(PointerArea.target(2400,1080,1080,2400,null))
        assertNull(PointerArea.target(2400,1080,1600,900,PointerArea(0f,0f,1200f,900f)))
        assertNull(PointerArea.target(2400,1080,1600,900,PointerArea(900f,0f,1600f,900f)))
    }
    @Test fun movingAndClamping() {
        val r = PointerArea.fit(640,360,640,360)!!
        val center = PointerPoint()
        assertEquals(0f, center.move(pointerDirection("PRESET_2")!!,500f,r).x)
        assertEquals(1f, center.move(pointerDirection("PRESET_3")!!,500f,r).x)
        assertEquals(0f, center.move(pointerDirection("PRESET_4")!!,500f,r).y)
        assertEquals(1f, center.move(pointerDirection("PRESET_5")!!,500f,r).y)
        assertNull(pointerDirection("PRESET_1"))
    }
    @Test fun speedRampsAndCaps() {
        assertTrue(pointerStep(1,0) < pointerStep(3,0))
        assertTrue(pointerStep(3,0) < pointerStep(3,1000))
        assertEquals(pointerStep(3,2000), pointerStep(3,6000))
    }
}
