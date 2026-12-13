package com.aember.analyzer.engine.cota

import com.aember.analyzer.domain.ai.RemovalTargets
import com.aember.analyzer.domain.engine.dsl.DslCardScript
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class ReapStealAndOwnRemovalAITest {
    private val library = CoreCardLibrary.create()

    private fun effectOf(id: String) = (library.scriptFor(id) as DslCardScript).definition.let { d ->
        d.actionAbilities.firstOrNull()?.second ?: d.playEffect
    }

    private fun onlyOwn(id: String, enemy: String?, ownDamage: Boolean = false): Boolean {
        val s = scenario {
            player1 { house(House.SHADOWS); inPlay("urchin", damage = if (ownDamage) 1 else 0) }
            player2 { enemy?.let { inPlay(it) } }
        }
        return RemovalTargets.onlyOwn(effectOf(id), s.game, s.p1)
    }

    @Test
    fun `removal with only own targets is flagged`() {
        assertThat(onlyOwn("oubliette", null)).isTrue()
        assertThat(onlyOwn("bouncing-deathquark", null)).isTrue()
        assertThat(onlyOwn("anomaly-exploiter", "troll", ownDamage = true)).isTrue()
    }

    @Test
    fun `removal with an enemy target or nothing to hit is not flagged`() {
        assertThat(onlyOwn("oubliette", "urchin")).isFalse()
        assertThat(onlyOwn("bouncing-deathquark", "troll")).isFalse()
        assertThat(onlyOwn("anomaly-exploiter", "troll")).isFalse()
    }
}
