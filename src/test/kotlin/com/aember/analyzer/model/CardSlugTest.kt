package com.aember.analyzer.model

import com.aember.analyzer.domain.model.CardSlug
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class CardSlugTest {

    @Test
    fun `lower-cases and joins words with a hyphen`() {
        assertThat(CardSlug.fromTitle("Too Much to Protect")).isEqualTo("too-much-to-protect")
    }

    @Test
    fun `an apostrophe joins its word, other punctuation separates`() {
        assertThat(CardSlug.fromTitle("Nature's Call")).isEqualTo("natures-call")
        assertThat(CardSlug.fromTitle("Bouncing Death-Quark, Jr.")).isEqualTo("bouncing-death-quark-jr")
    }

    @Test
    fun `no hyphen is left at either end`() {
        assertThat(CardSlug.fromTitle("  \"Ammonia Clouds\"! ")).isEqualTo("ammonia-clouds")
        assertThat(CardSlug.fromTitle("!!!")).isEmpty()
    }
}
