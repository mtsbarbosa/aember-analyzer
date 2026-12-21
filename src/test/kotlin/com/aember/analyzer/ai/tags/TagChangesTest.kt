package com.aember.analyzer.ai.tags

import com.aember.analyzer.ai.valuation.board
import com.aember.analyzer.ai.valuation.library
import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.TacticalAI
import com.aember.analyzer.domain.ai.tactical.valuation.CreatureValuation
import com.aember.analyzer.domain.model.CardTag
import com.aember.analyzer.domain.model.TagChanges
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test

class TagChangesTest {

    private fun tags(spec: String, card: String) = library.withTags(TagChanges.parse(spec)).cardData(card)!!.tags

    @Test
    fun `a tag is added with its level, set to a new level or removed`() {
        assertThat(tags("troll:+AMBER_ENGINE=3", "troll").amount(CardTag.AMBER_ENGINE)).isEqualTo(3)
        assertThat(tags("ember-imp:+LOCKS_OPPONENT=2", "ember-imp").amount(CardTag.LOCKS_OPPONENT)).isEqualTo(2)
        assertThat(CardTag.LOCKS_OPPONENT in tags("ember-imp:-LOCKS_OPPONENT", "ember-imp")).isFalse()
        assertThat(tags("troll:+GREAT_CONTROL|troll:+SCALING_CONTROL", "troll").all)
            .contains(CardTag.GREAT_CONTROL, CardTag.SCALING_CONTROL)
    }

    @Test
    fun `the original library and the file are not changed`() {
        library.withTags(TagChanges.parse("ember-imp:-LOCKS_OPPONENT"))
        assertThat(library.cardData("ember-imp")!!.tags.amount(CardTag.LOCKS_OPPONENT)).isEqualTo(5)
        assertThat(library.withTags(TagChanges.NONE)).isSameAs(library)
    }

    @Test
    fun `scripts are shared with the view`() {
        val view = library.withTags(TagChanges.parse("troll:+AMBER_ENGINE=1"))
        assertThat(view.scriptFor("urchin")).isSameAs(library.scriptFor("urchin"))
    }

    @Test
    fun `bad specs are rejected`() {
        for (bad in listOf("troll", "troll:AMBER_ENGINE", "troll:+NO_SUCH_TAG", "troll:+AMBER_ENGINE=x"))
            assertThatThrownBy { TagChanges.parse(bad) }.isInstanceOf(IllegalArgumentException::class.java)
        assertThatThrownBy { library.withTags(TagChanges.parse("no-such-card:+STUN")) }
            .isInstanceOf(IllegalArgumentException::class.java).hasMessageContaining("no-such-card")
    }

    @Test
    fun `the tags setting changes what the creature valuation sees`() {
        val s = board(me = { inPlay("troll") })
        val plain = CreatureValuation(library, AISettings())
        val tagged = CreatureValuation(library.withTags(TagChanges.parse("troll:+AMBER_ENGINE=4")), AISettings())
        val creature = s.p1.creatures.single()
        assertThat(tagged.creatureWorth(creature) - plain.creatureWorth(creature))
            .isCloseTo(4 * AISettings().combat.engineWorthPerLevel, within(1e-9))
    }

    @Test
    fun `a tactical AI reads the setting and rejects a bad one`() {
        TacticalAI(library, AISettings().withOverrides("tags=troll:+AMBER_ENGINE=4"))
        assertThatThrownBy { TacticalAI(library, AISettings().withOverrides("tags=troll:+NOPE")) }
            .isInstanceOf(IllegalArgumentException::class.java)
    }
}
