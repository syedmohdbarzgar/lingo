package org.token.english

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.token.english.core.designsystem.AppMotion

/**
 * The splash mark's arrival (`v15 §H-7`).
 *
 * The bug this class exists for is silent by nature: the entrance was declared with
 * `animateFloatAsState(targetValue = 1f)`, and Compose initialises that animatable **at**
 * its target, so the mark was fully opaque from the first frame on every device and the
 * documented "gentle entrance" never happened. Nothing could see that in a build, and a
 * screenshot could not see it either — the settled mark is the same pixels either way.
 *
 * So the two ends are pinned here, plus the shape between them and the token the screen
 * uses. The playback itself (a real 240 ms fade on a phone) stays a device check, because
 * a JVM suite cannot watch a frame clock.
 */
class SplashEntranceTest {

    @Test
    fun `the mark starts invisible, not already settled`() {
        // The old declaration got exactly this wrong: alpha was 1 at the first frame.
        assertEquals(0f, SplashEntrance.alpha(0f), 0.0001f)
        assertEquals(0f, SplashEntrance.alpha(-0.5f), 0.0001f)
    }

    @Test
    fun `a settled entrance is opaque at full size`() {
        assertEquals(1f, SplashEntrance.alpha(1f), 0.0001f)
        assertEquals(1f, SplashEntrance.alpha(2f), 0.0001f)
        assertEquals(1f, SplashEntrance.scale(1f), 0.0001f)
        // And it starts at the token's floor, not at a literal that happens to match today.
        assertEquals(AppMotion.SPLASH_ENTRY_SCALE_FROM, SplashEntrance.scale(0f), 0.0001f)
    }

    @Test
    fun `the entrance only ever grows`() {
        var previousAlpha = SplashEntrance.alpha(0f)
        var previousScale = SplashEntrance.scale(0f)
        for (step in 1..20) {
            val progress = step / 20f
            val alpha = SplashEntrance.alpha(progress)
            val scale = SplashEntrance.scale(progress)
            assertTrue("opacity went backwards at $progress", alpha >= previousAlpha)
            assertTrue("size went backwards at $progress", scale >= previousScale)
            assertTrue("the mark grew past full size at $progress", scale <= 1f)
            previousAlpha = alpha
            previousScale = scale
        }
    }

    /**
     * The duration half is what keeps this motion inside the promise `AppMotion`'s own doc
     * makes ("no single move is above ~0.35 s") — the literal it replaced was 450 ms, so the
     * entrance it claimed to run also contradicted the file it lived next to.
     */
    @Test
    fun `the entrance is one short move made of the design tokens`() {
        assertEquals(AppMotion.SPLASH_ENTRY_MS, SplashEntrance.DURATION_MS)
        assertTrue(
            "the splash entrance is ${SplashEntrance.DURATION_MS} ms, over the 350 ms single-move promise",
            SplashEntrance.DURATION_MS <= 350,
        )
        assertTrue("an entrance of zero length is not an entrance", SplashEntrance.DURATION_MS > 0)
        assertTrue(
            "the mark must not start smaller than a moving object reads as",
            AppMotion.SPLASH_ENTRY_SCALE_FROM in 0.9f..1f,
        )
    }
}
