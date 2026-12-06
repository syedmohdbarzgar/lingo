package org.token.english

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.token.english.core.audio.kitten.HttpKittenSource

/**
 * The redirect rule, without a socket.
 *
 * The class used to say a downgrade was "refused by `HttpURLConnection`'s own rule". That is an
 * implementation detail, it stops at the `3xx` rather than explaining itself, and nothing in it says
 * what the *destination* scheme is — so the transport now follows redirects itself and this is the
 * rule it holds: every hop stays on https, and anything that would leave it is refused outright.
 */
class HttpKittenSourceTest {

    private val base = "https://voices.example/kitten/model.onnx"

    @Test
    fun `a relative redirect stays on the same host and scheme`() {
        assertEquals(
            "https://voices.example/kitten/v2/model.onnx",
            HttpKittenSource.redirectTarget(base, "v2/model.onnx"),
        )
        assertEquals(
            "https://voices.example/model.onnx",
            HttpKittenSource.redirectTarget(base, "/model.onnx"),
        )
    }

    @Test
    fun `an absolute https redirect is followed, on any host`() {
        assertEquals(
            "https://cdn.example/model.onnx",
            HttpKittenSource.redirectTarget(base, "https://cdn.example/model.onnx"),
        )
    }

    @Test
    fun `a scheme-relative redirect inherits https`() {
        assertEquals(
            "https://cdn.example/model.onnx",
            HttpKittenSource.redirectTarget(base, "//cdn.example/model.onnx"),
        )
    }

    @Test
    fun `a redirect away from https is refused`() {
        listOf(
            "http://cdn.example/model.onnx",
            "http://voices.example/kitten/model.onnx",
            "file:///data/local/tmp/model.onnx",
            "ftp://cdn.example/model.onnx",
        ).forEach { location ->
            assertNull("\"$location\" must not be followed", HttpKittenSource.redirectTarget(base, location))
        }
    }

    @Test
    fun `a redirect with no usable target is refused`() {
        assertNull(HttpKittenSource.redirectTarget(base, null))
        assertNull(HttpKittenSource.redirectTarget(base, "   "))
        assertNull(HttpKittenSource.redirectTarget(base, "http://"))
    }
}
