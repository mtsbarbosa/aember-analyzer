package com.aember.analyzer.engine.cota

import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** A destroyed card is tracked per instance: another copy elsewhere must not make it vanish. */
class DuplicateCardZoneTest {

    @Test
    fun `destroyed creature reaches the discard while a copy is in hand, deck, archives and purged`() {
        val s = scenario {
            player1 {
                house(House.UNTAMED)
                inPlay("dust-pixie")
                hand("dust-pixie")
                deck("dust-pixie")
                archives("dust-pixie")
                purged("dust-pixie")
            }
            player2 { house(House.BROBNAR); inPlay("troll") }
        }
        s.run { fight("dust-pixie", "troll") }
        assertThat(s.p1.discard).containsExactly("dust-pixie")
        assertThat(s.p1.library).containsExactly("dust-pixie")
        assertThat(s.p1.hand).containsExactly("dust-pixie")
    }

    @Test
    fun `destroyed Bad Penny returns to hand and leaves the copy in the discard`() {
        val s = scenario {
            player1 { house(House.SHADOWS); inPlay("bad-penny"); discard("bad-penny") }
            player2 { house(House.BROBNAR); inPlay("troll") }
        }
        s.run { fight("bad-penny", "troll") }
        assertThat(s.p1.hand).containsExactly("bad-penny")
        assertThat(s.p1.discard).containsExactly("bad-penny")
    }

    @Test
    fun `destroyed Dextre goes to the deck once, even with a copy in the discard`() {
        val s = scenario {
            player1 { house(House.LOGOS); inPlay("dextre"); discard("dextre") }
            player2 { house(House.BROBNAR); inPlay("troll") }
        }
        s.run { fight("dextre", "troll") }
        assertThat(s.p1.library).containsExactly("dextre")
        assertThat(s.p1.discard).containsExactly("dextre")
    }
}
