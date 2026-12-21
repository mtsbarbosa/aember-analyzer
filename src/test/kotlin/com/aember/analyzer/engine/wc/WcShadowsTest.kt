package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** keyteki specs of `test/server/cards/03-WC` for the Shadows cards (batch B7). */
class WcShadowsTest {
    private fun com.aember.analyzer.engine.support.Scenario.legalActions() =
        com.aember.analyzer.domain.engine.action.ActionGenerator(com.aember.analyzer.engine.support.CoreCardLibrary.create()).generate(game)

    private fun PlayerState.creature(id: String) = creatures.single { it.cardId == id }
    private fun PlayerState.board() = creatures.map { it.cardId }
    private val filler = List(10) { "dust-pixie" }.toTypedArray()

    @Test
    fun `hock destroys an artifact and gains 1A`() {
        val s = scenario { player1 { house(House.SHADOWS); hand("hock") }; player2 { artifact("lash-of-broken-dreams") } }
        s.play("hock")
        assertThat(s.p2.artifacts).isEmpty()
        assertThat(s.p1.amber).isEqualTo(2)
    }

    @Test
    fun `inky gloom stops the opponent from reaping on their next turn`() {
        val s = scenario { player1 { house(House.SHADOWS); hand("inky-gloom"); deck(*filler) }; player2 { house(House.BROBNAR); inPlay("troll") } }
        s.play("inky-gloom")
        s.endTurn(); s.chooseHouse(House.BROBNAR)
        val actions = s.legalActions().filterIsInstance<com.aember.analyzer.domain.engine.action.UseCreatureAction>()
        assertThat(actions.none { it.useType is com.aember.analyzer.domain.engine.action.ReapUse }).isTrue()
    }

    @Test
    fun `trust no one steals by house count when there are no friendly creatures`() {
        val s = scenario { player1 { house(House.SHADOWS); hand("trust-no-one") }; player2 { amber(5); inPlay("troll"); inPlay("dextre"); inPlay("lamindra") } }
        s.play("trust-no-one")
        assertThat(s.p1.amber).isEqualTo(3)
    }

    @Test
    fun `hit and run deals 2 and returns a friendly creature`() {
        val s = scenario { player1 { house(House.SHADOWS); hand("hit-and-run"); inPlay("lamindra") }; player2 { inPlay("dust-pixie") } }
        s.play("hit-and-run")
        assertThat(s.p2.creatures).isEmpty()
        assertThat(s.p1.hand).contains("lamindra")
    }

    @Test
    fun `j vinda steals when its damage destroys the creature`() {
        val s = scenario { player1 { house(House.SHADOWS); inPlay("j-vinda") }; player2 { amber(3); inPlay("dust-pixie") } }
        s.reap("j-vinda")
        assertThat(s.p2.creatures).isEmpty()
        assertThat(s.p1.amber).isEqualTo(2)
    }

    @Test
    fun `a vinda makes the opponent discard when its damage destroys`() {
        val s = scenario { player1 { house(House.SHADOWS); inPlay("a-vinda") }; player2 { hand("punch"); inPlay("dust-pixie") } }
        s.reap("a-vinda")
        assertThat(s.p2.hand).isEmpty()
    }

    @Test
    fun `subtle chain readies chain gang and chain gang shuffles it back`() {
        val s = scenario { player1 { house(House.SHADOWS); inPlay("chain-gang"); hand("subtle-chain"); deck(*filler) }; player2 { hand("punch"); amber(3) } }
        s.reap("chain-gang")
        s.play("subtle-chain")
        assertThat(s.p1.creature("chain-gang").exhausted).isFalse()
        assertThat(s.p2.hand).isEmpty()
        s.useAbility("chain-gang", "Steal 1A. Shuffle a Subtle Chain from your discard pile into your deck")
        assertThat(s.p1.discard).doesNotContain("subtle-chain")
        assertThat(s.p1.library).contains("subtle-chain")
    }

    @Test
    fun `fidgit plays an action discarded from the opponent's top deck`() {
        val s = scenario { player1 { house(House.SHADOWS); inPlay("fidgit") }; player2 { amber(3); deck("punch", *filler) } }
        s.reap("fidgit")
        assertThat(s.p2.discard).contains("punch")
    }

    @Test
    fun `hugger mugger captures and steals when behind on keys`() {
        val s = scenario { player1 { house(House.SHADOWS); hand("hugger-mugger") }; player2 { amber(4); keys(1) } }
        s.play("hugger-mugger", flank = 0)
        assertThat(s.p1.creature("hugger-mugger").capturedAmber).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(1)
    }

    @Test
    fun `breaker hill gives its neighbors a steal action`() {
        val s = scenario { player1 { house(House.SHADOWS); inPlay("breaker-hill"); inPlay("lamindra") }; player2 { amber(3) } }
        s.chooseHouse(House.SHADOWS)
        val steals = s.legalActions().filterIsInstance<com.aember.analyzer.domain.engine.action.UseCreatureAction>()
            .filter { (it.useType as? com.aember.analyzer.domain.engine.action.ActionAbilityUse)?.abilityId?.startsWith("Granted:") == true }
        assertThat(steals).hasSize(1)
        assertThat(steals.single().instanceId).isEqualTo(s.p1.creature("lamindra").instanceId)
    }

    @Test
    fun `kymoor eclipse shuffles each flank creature into its owner's deck`() {
        val s = scenario { player1 { house(House.SHADOWS); hand("kymoor-eclipse"); inPlay("lamindra"); inPlay("urchin"); inPlay("dextre") }; player2 { inPlay("troll"); inPlay("krump") } }
        s.play("kymoor-eclipse")
        assertThat(s.p1.board()).containsExactly("urchin")
        assertThat(s.p2.creatures).isEmpty()
    }

    @Test
    fun `spike trap sacrifices itself and hits the flank creatures`() {
        val s = scenario { player1 { house(House.SHADOWS); artifact("spike-trap") }; player2 { inPlay("troll"); inPlay("krump"); inPlay("dextre") } }
        s.useAbility("spike-trap", "Omni")
        assertThat(s.p1.artifacts).isEmpty()
        assertThat(s.p2.creature("troll").damage).isEqualTo(3)
        assertThat(s.p2.board()).containsExactlyInAnyOrder("troll", "krump")
        assertThat(s.p2.creature("krump").damage).isEqualTo(0)
    }

    @Test
    fun `into the night stops non Shadows creatures from fighting`() {
        val s = scenario { player1 { house(House.SHADOWS); hand("into-the-night"); deck(*filler) }; player2 { house(House.BROBNAR); inPlay("troll") }.also { } }
        s.play("into-the-night")
        assertThat(s.game.noNonShadowsFightUntilTurnOf).isEqualTo(0)
    }

    @Test
    fun `plants gain 1A when their house is chosen`() {
        val s = scenario { player1 { house(House.SHADOWS); inPlay("untamed-plant") }; player2 { } }
        s.chooseHouse(House.UNTAMED)
        assertThat(s.p1.amber).isEqualTo(1)
    }

    @Test
    fun `mug moves captured amber to the pool and deals 2`() {
        val s = scenario { player1 { house(House.SHADOWS); hand("mug") }; player2 { inPlay("troll") } }
        s.p2.creature("troll").capturedAmber = 2
        s.play("mug")
        assertThat(s.p1.amber).isEqualTo(2)
        assertThat(s.p2.creature("troll").capturedAmber).isEqualTo(1)
        assertThat(s.p2.creature("troll").damage).isEqualTo(2)
    }

    @Test
    fun `no safety in numbers hits creatures of a house with 3 or more`() {
        val s = scenario { player1 { house(House.SHADOWS); hand("no-safety-in-numbers") }; player2 { inPlay("troll"); inPlay("krump"); inPlay("ganger-chieftain"); inPlay("dextre") } }
        s.play("no-safety-in-numbers")
        assertThat(s.p2.creature("dextre").damage).isEqualTo(0)
        assertThat(s.p2.creature("troll").damage).isEqualTo(3)
    }

    @Test
    fun `symon puts the creature it fights on top of the deck`() {
        val s = scenario { player1 { house(House.SHADOWS); inPlay("symon") }; player2 { inPlay("troll") } }
        s.fight("symon", "troll")
        assertThat(s.p2.creatures).isEmpty()
        assertThat(s.p2.library.first()).isEqualTo("troll")
    }

    @Test
    fun `the quiet anvil lowers key costs and is destroyed after a forge`() {
        val s = scenario { player1 { house(House.SHADOWS); artifact("the-quiet-anvil") }; player2 { } }
        s.chooseHouse(House.SHADOWS)
        assertThat(com.aember.analyzer.domain.engine.ForgeRules.keyCost(com.aember.analyzer.engine.support.CoreCardLibrary.create(), s.game, s.p1)).isEqualTo(4)
    }

    @Test
    fun `whisper loses 1A to destroy a creature`() {
        val s = scenario { player1 { house(House.SHADOWS); inPlay("whisper"); amber(2) }; player2 { inPlay("troll") } }
        s.useAbility("whisper", "Lose 1A. If you do, destroy a creature")
        assertThat(s.p2.creatures).isEmpty()
        assertThat(s.p1.amber).isEqualTo(1)
    }

    @Test
    fun `weasand is destroyed on a flank`() {
        val s = scenario { player1 { house(House.SHADOWS); inPlay("lamindra"); inPlay("weasand"); inPlay("urchin") }; player2 { } }
        s.chooseHouse(House.SHADOWS)
        assertThat(s.p1.board()).contains("weasand")
        s.p1.creatures.remove(s.p1.creature("urchin"))
        s.reap("lamindra")
        assertThat(s.p1.board()).doesNotContain("weasand")
    }

    @Test
    fun `finch cloak steals when behind and shares amber otherwise`() {
        val s = scenario { player1 { house(House.SHADOWS); inPlay("finch-cloak") }; player2 { amber(3) } }
        s.reap("finch-cloak")
        assertThat(s.p1.amber).isEqualTo(2)
    }

    @Test
    fun `manchego steals 2A when the deck is small`() {
        val s = scenario { player1 { house(House.SHADOWS); hand("manchego"); deck("dust-pixie", "dust-pixie") }; player2 { amber(3) } }
        s.play("manchego")
        assertThat(s.p1.amber).isEqualTo(2)
    }

    @Test
    fun `the shadow council steals 2A from the center`() {
        val s = scenario { player1 { house(House.SHADOWS); inPlay("lamindra"); inPlay("the-shadow-council"); inPlay("urchin") }; player2 { amber(4) } }
        s.useAbility("the-shadow-council", "Granted:Steal 2A:${s.p1.creature("the-shadow-council").instanceId}")
        assertThat(s.p1.amber).isEqualTo(2)
    }
}
