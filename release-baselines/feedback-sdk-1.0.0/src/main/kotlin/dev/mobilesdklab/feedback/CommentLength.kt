package dev.mobilesdklab.feedback

import com.ibm.icu.text.BreakIterator
import java.util.Locale

internal const val COMMENT_LIMIT = 1_000

/** Counts grapheme clusters, stopping as soon as the limit is exceeded. */
internal fun countCommentCharacters(text: String): Int {
    val breaks = BreakIterator.getCharacterInstance(Locale.ROOT)
    breaks.setText(text)
    var count = 0
    while (count <= COMMENT_LIMIT && breaks.next() != BreakIterator.DONE) {
        count++
    }
    return count
}
