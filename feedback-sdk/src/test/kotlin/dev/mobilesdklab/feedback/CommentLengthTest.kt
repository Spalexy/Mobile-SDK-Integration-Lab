package dev.mobilesdklab.feedback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommentLengthTest {
    @Test
    fun countsCombinedCharactersAndEmojiAsSingleClusters() {
        assertEquals(0, countCommentCharacters(""))
        assertEquals(1, countCommentCharacters("e\u0301"))
        assertEquals(1, countCommentCharacters("👩🏽‍💻"))
        assertEquals(1, countCommentCharacters("👍🏽"))
        assertEquals(3, countCommentCharacters("e\u0301 👩🏽‍💻"))
    }

    @Test
    fun acceptsBoundaryAndRejectsOverflowWithoutChangingDraft() {
        val interaction = checkNotNull(FeedbackSdk().open {})
        val belowLimit = "a".repeat(999)
        val atLimit = belowLimit + "👩🏽‍💻"

        assertEquals(999, countCommentCharacters(belowLimit))
        assertEquals(1_000, countCommentCharacters(atLimit))
        assertEquals(1_001, countCommentCharacters(atLimit + "b"))
        assertTrue(interaction.updateComment(belowLimit))
        assertEquals(999, interaction.commentCount)
        assertTrue(interaction.updateComment(atLimit))
        assertEquals(1_000, interaction.commentCount)
        assertFalse(interaction.updateComment(atLimit + "b"))
        assertEquals(atLimit, interaction.comment)
        assertEquals(1_000, interaction.commentCount)
    }

    @Test
    fun rejectsOversizedPasteAfterFailureAndRetriesWithAcceptedText() {
        val interaction = checkNotNull(FeedbackSdk().open {})
        interaction.selectRating(3)
        interaction.updateComment("Demo")
        interaction.complete(checkNotNull(interaction.submit()), succeeded = false)

        assertFalse(interaction.updateComment("e\u0301".repeat(1_001)))
        assertEquals("Demo", interaction.comment)
        assertEquals(4, interaction.commentCount)
        val acceptedPaste = "e\u0301".repeat(1_000)
        assertTrue(interaction.updateComment(acceptedPaste))
        val retry = checkNotNull(interaction.submit())
        assertEquals(acceptedPaste, retry.comment)
        assertEquals(1_000, interaction.commentCount)

        interaction.complete(retry, succeeded = true)
        assertTrue(interaction.close())
        assertEquals("", interaction.comment)
        assertEquals(0, interaction.commentCount)
    }
}
