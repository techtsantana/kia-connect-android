package io.github.techtsantana.kiaconnect.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** CA21 y CA22 de #27: cuándo sale la silueta 2D y el render bajo demanda. */
class CarSceneSupportTest {

    private val gles3 = 0x30000

    /** CA21. */
    @Test
    fun modeNeedsGles3() {
        assertEquals(CarViewMode.SCENE_3D, CarSceneSupport.mode(gles3, lowRam = false, pendingMark = false, initFailed = false))
        assertEquals(CarViewMode.SCENE_3D, CarSceneSupport.mode(0x30002, lowRam = false, pendingMark = false, initFailed = false))
        assertEquals(CarViewMode.DIAGRAM_2D, CarSceneSupport.mode(0x20000, lowRam = false, pendingMark = false, initFailed = false))
        assertEquals(CarViewMode.DIAGRAM_2D, CarSceneSupport.mode(0, lowRam = false, pendingMark = false, initFailed = false))
    }

    /** CA21. */
    @Test
    fun lowRamIs2d() {
        assertEquals(CarViewMode.DIAGRAM_2D, CarSceneSupport.mode(gles3, lowRam = true, pendingMark = false, initFailed = false))
    }

    /** CA21. */
    @Test
    fun pendingMarkIs2d() {
        assertEquals(CarViewMode.DIAGRAM_2D, CarSceneSupport.mode(gles3, lowRam = false, pendingMark = true, initFailed = false))
    }

    /** CA21. */
    @Test
    fun initFailureIs2d() {
        assertEquals(CarViewMode.DIAGRAM_2D, CarSceneSupport.mode(gles3, lowRam = false, pendingMark = false, initFailed = true))
    }

    /** CA22: quieto, deja de pedir frames tras SETTLE_FRAMES. */
    @Test
    fun schedulerStopsWhenIdle() {
        val scheduler = RenderScheduler()
        var frames = 0
        while (scheduler.onFrameRendered()) {
            frames++
            assertTrue("bucle sin fin", frames < 100)
        }
        assertEquals(RenderScheduler.SETTLE_FRAMES - 1, frames)
        assertFalse(scheduler.wantsFrame())
        assertFalse(scheduler.onFrameRendered())
    }

    /** CA22: cargando, sigue pidiendo; al terminar, se asienta y para. */
    @Test
    fun schedulerKeepsRenderingWhileLoading() {
        val scheduler = RenderScheduler()
        scheduler.onLoading(0.2f)
        repeat(50) { assertTrue(scheduler.onFrameRendered()) }
        scheduler.onLoading(1f)
        var frames = 0
        while (scheduler.onFrameRendered()) frames++
        assertEquals(RenderScheduler.SETTLE_FRAMES - 1, frames)
    }

    /** CA22. */
    @Test
    fun invalidateRequestsFrames() {
        val scheduler = RenderScheduler()
        var frames = 0
        while (scheduler.onFrameRendered()) frames++
        assertEquals(RenderScheduler.SETTLE_FRAMES - 1, frames)
        assertFalse(scheduler.wantsFrame())
        scheduler.invalidate()
        assertTrue(scheduler.wantsFrame())
        assertTrue(scheduler.onFrameRendered())
    }
}
