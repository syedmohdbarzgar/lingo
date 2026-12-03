package org.token.english

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.token.english.core.audio.ModelOwnership

/**
 * The ordering rules behind the recogniser model's memory. Each case is one of the ways the first fix
 * could have freed the model too early (a crash) or not at all (the leak it was meant to fix).
 */
class ModelOwnershipTest {

    private fun loaded(): ModelOwnership = ModelOwnership().apply {
        val started = loadStarted()
        assertTrue(loadFinished(started))
    }

    @Test
    fun `a release with no session closes immediately`() {
        val ownership = loaded()
        assertTrue(ownership.requestRelease())
        assertFalse("the model is gone, so a second request has nothing to close", ownership.isLoaded)
    }

    @Test
    fun `a release during a live session is deferred, not executed`() {
        val ownership = loaded()
        ownership.beginSession()
        assertFalse("closing under a Recognizer is a native crash", ownership.requestRelease())
        assertTrue("the model is still there for the recogniser", ownership.isLoaded)
    }

    @Test
    fun `the deferred release happens when the last session ends`() {
        val ownership = loaded()
        ownership.beginSession()
        ownership.requestRelease()
        assertTrue(ownership.endSession())
        assertFalse(ownership.isLoaded)
    }

    @Test
    fun `an outer session keeps the model even after an inner one ends`() {
        val ownership = loaded()
        ownership.beginSession()
        ownership.beginSession()
        ownership.requestRelease()
        assertFalse("one of two sessions left", ownership.endSession())
        assertTrue(ownership.endSession())
        assertFalse(ownership.isLoaded)
    }

    @Test
    fun `a load that finishes after a close request is closed instead of kept`() {
        // The exit-during-load case: the learner left while the model was being built.
        val ownership = ModelOwnership()
        val started = ownership.loadStarted()
        assertFalse("a request during a load must not close nothing", ownership.requestRelease())
        assertFalse("the finished load lost the race and must be closed", ownership.loadFinished(started))
        assertFalse(ownership.isLoaded)
    }

    @Test
    fun `a load that was not raced by a close is kept`() {
        val ownership = ModelOwnership()
        val started = ownership.loadStarted()
        assertTrue(ownership.loadFinished(started))
        assertTrue(ownership.isLoaded)
    }

    @Test
    fun `a second close request after a deferred close is still just one close`() {
        val ownership = loaded()
        ownership.beginSession()
        assertFalse(ownership.requestRelease())
        assertFalse(ownership.requestRelease())
        assertTrue(ownership.endSession())
        assertFalse("nothing left to close, and endSession must not claim otherwise", ownership.endSession())
    }

    @Test
    fun `an unloaded model is not a release`() {
        assertFalse(ModelOwnership().requestRelease())
    }
}
