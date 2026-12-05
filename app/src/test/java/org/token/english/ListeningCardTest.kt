package org.token.english

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.token.english.core.designsystem.AppTheme
import org.token.english.core.designsystem.component.ListeningCard

/**
 * The listening card's three obligations, measured on the rendered surface.
 *
 * The card is the one place where a listening answer's honesty is decided: the layer above
 * refuses to write evidence for an answer typed while the line was visible, so this card
 * must (a) report that visibility, (b) not offer a way to listen when the device has no
 * English voice, and (c) offer the *route out* of that state instead of a dead end — the
 * install-voice action the lesson's step has had since B-3 and the review card lacked.
 *
 * The copy is pinned too: «این تمرین را با خواندن متن و تایپ آن ادامه بده» described a copy as
 * an ordinary answer, which stopped being true when a copy stopped counting.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ListeningCardTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `a card with no English voice shows the line and offers the way to install one`() {
        var installs = 0
        var transcriptReported: Boolean? = null
        compose.setContent {
            AppTheme {
                ListeningCard(
                    audioText = "I didn't go shopping yesterday.",
                    isPlaying = false,
                    onPlay = { error("no audio to play on this device") },
                    unavailable = true,
                    onInstallVoiceData = { installs++ },
                    onTranscriptVisibilityChange = { transcriptReported = it },
                )
            }
        }

        compose.onNodeWithText("صدای انگلیسی در دسترس نیست").assertExists()
        compose.onNodeWithText("نصب داده‌های صدا").performClick()

        assertEquals("the hint is a tap, not a dead end", 1, installs)
        assertEquals(
            "and the layer above is told the line was readable, so the answer cannot count",
            true,
            transcriptReported,
        )
    }

    @Test
    fun `a voice installed while the card is on screen lifts the transcript`() {
        // The journey the card's own link starts: the learner leaves for the device's settings and
        // comes back with a voice. The prop flips from the state the screen now re-reads on resume,
        // and the surface must stop saying the line is readable — otherwise every answer stays
        // suppressed for a device that could play it.
        var transcriptReported: Boolean? = null
        var unavailable by mutableStateOf(true)
        compose.setContent {
            AppTheme {
                ListeningCard(
                    audioText = "I didn't go shopping yesterday.",
                    isPlaying = false,
                    onPlay = {},
                    unavailable = unavailable,
                    onInstallVoiceData = {},
                    onTranscriptVisibilityChange = { transcriptReported = it },
                )
            }
        }

        assertEquals("without a voice the line is the exercise", true, transcriptReported)
        compose.onNodeWithContentDescription("پخش صدا").assertDoesNotExist()

        compose.runOnIdle { unavailable = false }
        compose.waitForIdle()

        assertEquals("with a voice the line is hidden again, and reported so", false, transcriptReported)
        compose.onNodeWithContentDescription("پخش صدا").assertExists()
        compose.onNodeWithText("صدای انگلیسی در دسترس نیست").assertDoesNotExist()
    }

    @Test
    fun `a card with audio keeps its line hidden until the learner asks for it`() {
        var transcriptReported: Boolean? = null
        compose.setContent {
            AppTheme {
                ListeningCard(
                    audioText = "Go straight and turn left.",
                    isPlaying = false,
                    onPlay = {},
                    onTranscriptVisibilityChange = { transcriptReported = it },
                )
            }
        }

        compose.onNodeWithText("نمایش متن").assertExists()
        assertEquals("a hidden line is not on screen", false, transcriptReported)

        compose.onNodeWithText("نمایش متن").performClick()
        compose.waitForIdle()

        // The toggle itself first: if the label did not flip, the click missed the button and
        // the next assertion would blame the wrong layer.
        compose.onNodeWithText("پنهان کردن متن").assertExists()
        compose.onNodeWithText("Go straight and turn left.").assertExists()
        assertEquals("showing it is reported, which is what stops the copy counting", true, transcriptReported)
    }
}
