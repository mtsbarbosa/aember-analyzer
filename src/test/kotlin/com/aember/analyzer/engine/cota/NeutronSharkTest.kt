package com.aember.analyzer.engine.cota

import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/**
 * keyteki NeutronShark.spec.js (Play: destroy an enemy and a friendly creature or artifact, discard the top
 * card, repeat while Shark is in play and the card is not Logos), plus the friendly pick against Reassembling
 * Automaton, whose rebuild needs another creature in play.
 */
class NeutronSharkTest {
    private fun PlayerState.board() = creatures.map { it.cardId }

    @Test
    fun `a Logos top card ends the effect after one destroy of each side`() {
        val s = scenario {
            player1 { house(House.LOGOS); hand("neutron-shark"); inPlay("dust-pixie"); deck("dextre", "urchin", "umbra") }
            player2 { inPlay("troll", power = 8); inPlay("ember-imp", power = 3) }
        }
        s.play("neutron-shark")
        assertThat(s.p2.board()).containsExactly("ember-imp")
        assertThat(s.p1.board()).containsExactly("neutron-shark")
        assertThat(s.p1.discard).contains("dextre")
        assertThat(s.p1.library).containsExactly("urchin", "umbra")
    }

    @Test
    fun `a non-Logos top card repeats the effect while Shark is in play`() {
        val s = scenario {
            player1 { house(House.LOGOS); hand("neutron-shark"); inPlay("reassembling-automaton"); deck("urchin", "umbra", "dextre") }
            player2 { inPlay("troll", power = 8); inPlay("ember-imp", power = 3); inPlay("batdrone", power = 2) }
        }
        s.play("neutron-shark")
        // two non-Logos cards (urchin, umbra) repeat it, Dextre stops it: three rounds
        assertThat(s.p2.board()).isEmpty()
        assertThat(s.p1.board()).containsExactlyInAnyOrder("neutron-shark", "reassembling-automaton")
        assertThat(s.p1.discard).contains("urchin", "umbra", "dextre")
    }

    @Test
    fun `Reassembling Automaton is the friendly victim only while another creature is in play`() {
        val s = scenario {
            player1 { house(House.LOGOS); hand("neutron-shark"); inPlay("reassembling-automaton"); inPlay("dust-pixie"); deck("dextre") }
            player2 { inPlay("troll", power = 8) }
        }
        s.play("neutron-shark")
        assertThat(s.p1.board()).containsExactlyInAnyOrder("neutron-shark", "reassembling-automaton", "dust-pixie")
        assertThat(s.p1.creatures.single { it.cardId == "reassembling-automaton" }.exhausted).isTrue()
    }

    @Test
    fun `Shark does not repeat when it destroyed itself`() {
        val s = scenario {
            player1 { house(House.LOGOS); hand("neutron-shark"); deck("urchin", "umbra", "dextre") }
            player2 { inPlay("troll", power = 8); inPlay("ember-imp", power = 3) }
        }
        s.play("neutron-shark")
        assertThat(s.p1.board()).isEmpty()
        assertThat(s.p2.board()).containsExactly("ember-imp")
        assertThat(s.p1.discard).contains("urchin")
        assertThat(s.p1.library).containsExactly("umbra", "dextre")
    }

    @Test
    fun `without a creature that survives, the cheapest creature is sacrificed, not Shark`() {
        val s = scenario {
            player1 { house(House.LOGOS); hand("neutron-shark"); inPlay("dust-pixie", power = 1); inPlay("troll", power = 8); deck("dextre") }
            player2 { inPlay("ember-imp", power = 3) }
        }
        s.play("neutron-shark")
        assertThat(s.p1.board()).containsExactlyInAnyOrder("neutron-shark", "troll")
        assertThat(s.p2.board()).isEmpty()
    }

    @Test
    fun `the effect repeats with only one side to destroy`() {
        val s = scenario {
            player1 { house(House.LOGOS); hand("neutron-shark"); inPlay("reassembling-automaton"); deck("umbra", "dextre") }
            player2 { }
        }
        s.play("neutron-shark")
        assertThat(s.p1.discard).contains("umbra", "dextre")
        assertThat(s.p1.board()).containsExactlyInAnyOrder("neutron-shark", "reassembling-automaton")
    }
}
