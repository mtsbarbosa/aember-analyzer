package com.aember.analyzer.engine.cota

import com.aember.analyzer.domain.ai.TacticalAI
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.PlayCardAction
import com.aember.analyzer.domain.engine.action.UseCreatureAction
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class FrancaAuditTest {
    private val library = CoreCardLibrary.create()

    @Test
    fun `Replicator only chooses a creature with a reap effect`() {
        val s = scenario {
            player1 { house(House.LOGOS); inPlay("replicator"); inPlay("doc-bookton"); deck("dust-pixie") }
            player2 { inPlay("troll"); inPlay("yxilx-dominator") }
        }
        s.run { reap("replicator") }
        assertThat(s.p1.hand).containsExactly("dust-pixie")
    }

    @Test
    fun `Guardian Demon heals a damaged creature that is not the strongest`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("guardian-demon"); inPlay("ember-imp", damage = 1) }
            player2 { inPlay("troll") }
        }
        s.run { reap("guardian-demon") }
        assertThat(s.p1.creatures.first { it.cardId == "ember-imp" }.damage).isZero()
        assertThat(s.p2.creatures.single().damage).isEqualTo(1)
    }

    private fun marsTurn(oppAmber: Int) = scenario {
        player1 { house(House.MARS); hand("psychic-network"); inPlay("blypyp"); inPlay("ganymede-archivist") }
        player2 { amber(oppAmber) }
    }.also { it.game.activePlayer().activeHouse = House.MARS }

    private fun choose(s: com.aember.analyzer.engine.support.Scenario) =
        TacticalAI(library).choose(s.game, ActionGenerator(library).generate(s.game))

    @Test
    fun `Psychic Network is played before the reaps when it can steal`() {
        assertThat(choose(marsTurn(oppAmber = 4))).isEqualTo(PlayCardAction("psychic-network"))
    }

    @Test
    fun `Psychic Network is not wasted on an empty bank`() {
        assertThat(choose(marsTurn(oppAmber = 0))).isInstanceOf(UseCreatureAction::class.java)
    }

    @Test
    fun `Vezyma declines to archive a healthy creature with nothing to replay`() {
        val s = scenario {
            player1 { house(House.MARS); inPlay("vezyma-thinkdrone"); inPlay("yxilx-dominator") }
            player2 { amber(3) }
        }
        val picked = TacticalAI(library).chooseArchiveFromPlay(s.game, s.p1, s.p1.creatures.toList())
        assertThat(picked).isNull()
    }

    @Test
    fun `Vezyma archives an empty Charette to capture again`() {
        val s = scenario {
            player1 { house(House.MARS); inPlay("charette") }
            player2 { amber(4) }
        }
        assertThat(TacticalAI(library).chooseArchiveFromPlay(s.game, s.p1, s.p1.creatures.toList())?.cardId).isEqualTo("charette")
    }
}
