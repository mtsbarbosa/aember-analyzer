package com.aember.analyzer.engine.mm

import com.aember.analyzer.domain.model.CardKey
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** keyteki cases of earlier-set cards that give a card bonus icons, which only Mass Mutation has. */
class MmEnhancedEarlierSetTest {

    private fun Scenario.copies(id: String) {
        game.copyChooser = { _, actions -> actions.first { CardKey.id(it) == id } }
    }

    private fun mimicry(vararg theirDiscard: String) = scenario {
        player1 { house(House.UNTAMED); inPlay("batdrone"); inPlay("ancient-bear"); hand("mimicry"); deck(*filler) }
        player2 { amber(5); discard(*theirDiscard); deck(*filler) }
    }

    @Test
    fun `mimicry resolves the icons of the copied card, not its own`() {
        val s = mimicry("neuro-syphon", "interdimensional-graft")
        s.enhance("mimicry", "amber", "amber", "amber", "amber", "amber")
        s.enhance("interdimensional-graft", "amber", "draw", "draw", "capture")
        s.copies("interdimensional-graft")
        s.picks("batdrone")
        s.play("mimicry")
        assertThat(s.p1.amber).isEqualTo(2)
        assertThat(s.p2.amber).isEqualTo(4)
        assertThat(s.p1.creature("batdrone").capturedAmber).isEqualTo(1)
        assertThat(s.p1.hand).hasSize(2)
    }

    @Test
    fun `mimicry resolves a copied damage icon before the copied play ability`() {
        val s = scenario {
            player1 { house(House.UNTAMED); hand("mimicry", "dust-pixie", "ancient-bear"); inPlay("dust-pixie"); deck(*filler) }
            player2 { inPlay("mindwarper"); inPlay("zorg"); discard("master-the-theory") }
        }
        s.enhance("master-the-theory", "damage")
        s.copies("master-the-theory")
        s.picks("dust-pixie")
        s.play("mimicry")
        assertThat(s.p1.creatures).isEmpty()
        assertThat(s.p1.archives).hasSize(2)
    }

    @Test
    fun `save the pack can destroy with its own damage icon`() {
        val s = scenario {
            player1 { house(House.UNTAMED); hand("save-the-pack"); inPlay("umbra"); inPlay("dust-pixie") }
            player2 { inPlay("bumpsy"); inPlay("troll") }
        }
        s.enhance("save-the-pack", "damage")
        s.picks("troll")
        s.play("save-the-pack")
        assertThat(s.p1.board()).containsExactly("umbra", "dust-pixie")
        assertThat(s.p2.board()).containsExactly("bumpsy")
        assertThat(s.p1.chains).isEqualTo(1)
    }

    @Test
    fun `rustgnawer counts the amber icons an artifact was enhanced with`() {
        val s = scenario {
            player1 { house(House.UNTAMED); amber(1); inPlay("rustgnawer") }
            player2 { artifact("screechbomb"); inPlay("nexus") }
        }
        s.enhance("screechbomb", "amber", "amber", "amber", "draw", "capture")
        s.fight("rustgnawer", "nexus")
        assertThat(s.p2.artifacts).isEmpty()
        assertThat(s.p1.amber).isEqualTo(4)
    }

    @Test
    fun `infurnace counts the amber icons of purged copies`() {
        val s = scenario {
            player1 { house(House.DIS); hand("infurnace"); discard("banish", "cull-the-weak") }
            player2 { amber(5) }
        }
        s.enhance("banish", "amber", "amber")
        s.game.confirmChooser = { _, _ -> false }
        s.game.cardChooser = { _, options -> options.indices.toList() }
        s.play("infurnace")
        assertThat(s.p1.purged).hasSize(2)
        assertThat(s.p2.amber).isEqualTo(1)
    }

    @Test
    fun `bot bookton plays an enhanced action from the top of the deck`() {
        val s = scenario {
            player1 { house(House.LOGOS); hand("library-access"); inPlay("bot-bookton"); deck("anger", "way-of-the-bear", "dextre") }
            player2 { inPlay("inka-the-spider"); artifact("lifeward") }
        }
        s.enhance("anger", "draw", "damage")
        s.picks("inka-the-spider", "bot-bookton")
        s.reap("bot-bookton")
        assertThat(s.p1.hand).containsExactlyInAnyOrder("library-access", "way-of-the-bear")
        assertThat(s.p2.discard).contains("inka-the-spider")
        assertThat(s.p1.creature("bot-bookton").exhausted).isFalse()
        assertThat(s.p1.discard).containsExactly("anger#rd")
        assertThat(s.p1.amber).isEqualTo(2)
    }
}
