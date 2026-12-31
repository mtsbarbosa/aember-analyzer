package com.aember.analyzer.engine.mm

import com.aember.analyzer.domain.engine.effects.EffectRegistry
import com.aember.analyzer.domain.engine.model.Keyword
import com.aember.analyzer.domain.engine.model.keywordValue
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Creatures of 04-MM with keywords only; keyteki has no spec for them. */
class MmKeywordParityTest {

    @Test
    fun `keyword-only creatures have their printed keywords`() {
        val elusive = setOf(Keyword.ELUSIVE)
        val skirmish = setOf(Keyword.SKIRMISH)
        mapOf(
            "lyco-knight" to skirmish,
            "umbra-knight" to elusive,
            "lyco-thief" to elusive + skirmish,
            "sacro-thief" to elusive,
            "sacro-beast" to skirmish,
            "umbra-beast" to elusive + skirmish
        ).forEach { (card, keywords) ->
            val s = scenario {
                player1 { house(House.SANCTUM); inPlay(card) }
                player2 { }
            }
            EffectRegistry.recalculate(CoreCardLibrary.create(), s.game)
            val creature = s.p1.creature(card)
            listOf(Keyword.ELUSIVE, Keyword.SKIRMISH).forEach {
                assertThat(creature.keywordValue(it) > 0).describedAs("$card $it").isEqualTo(it in keywords)
            }
        }
    }
}
