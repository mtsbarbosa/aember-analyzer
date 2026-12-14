package com.aember.analyzer.engine.pure

import com.aember.analyzer.domain.engine.CardPattern
import com.aember.analyzer.domain.engine.lowercaseCardText
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class CardTextTest {

    @Test
    fun `groups holds the whole first match and then its captures`() {
        val steal = CardPattern("steal (\\d+)")
        assertThat(steal.groups("play: steal 2<a>. reap: steal 3<a>.")).containsExactly("steal 2", "2")
    }

    @Test
    fun `no match is null, also when asked again`() {
        val steal = CardPattern("steal (\\d+)")
        repeat(2) {
            assertThat(steal.groups("play: gain 1<a>.")).isNull()
            assertThat(steal.containsMatchIn("play: gain 1<a>.")).isFalse()
        }
    }

    @Test
    fun `answers are kept apart by text and by pattern`() {
        val steal = CardPattern("steal (\\d+)")
        val gain = CardPattern("gain (\\d+)")
        assertThat(steal.groups("steal 1")!![1]).isEqualTo("1")
        assertThat(steal.groups("steal 4")!![1]).isEqualTo("4")
        assertThat(gain.containsMatchIn("steal 1")).isFalse()
    }

    @Test
    fun `regex options apply`() {
        assertThat(CardPattern("reap").containsMatchIn("Reap: draw")).isFalse()
        assertThat(CardPattern("reap", RegexOption.IGNORE_CASE).containsMatchIn("Reap: draw")).isTrue()
    }

    @Test
    fun `lower-cased card text is the same as lowercase, also when asked again`() {
        val text = "Play: Steal 1<A>."
        repeat(2) { assertThat(text.lowercaseCardText()).isEqualTo("play: steal 1<a>.") }
    }
}
