package com.aember.analyzer.engine.cota

import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Nature's Call returns UP TO 3 creatures (it used to bounce the whole board); Nepenthe Seed prefers burst pieces. */
class NaturesCallTest {

    @Test
    fun `returns at most three creatures, enemy threats first, and keeps our healthy board`() {
        val s = scenario {
            player1 { house(House.UNTAMED); hand("nature-s-call"); inPlay("snufflegator"); inPlay("dust-pixie") }
            player2 {
                house(House.LOGOS)
                inPlay("yxilx-dominator"); inPlay("dextre"); inPlay("zorg"); inPlay("troll")
            }
        }
        s.run {
            play("nature-s-call")
            assertThat(p1.creatures).hasSize(2)
            assertThat(p2.creatures).hasSize(1)
            assertThat(p2.hand).hasSize(3)
        }
    }

    @Test
    fun `nepenthe seed takes a burst piece from the discard instead of the last discard`() {
        val s = scenario {
            player1 { house(House.UNTAMED); artifact("nepenthe-seed"); discard("battle-fleet", "dextre", "fogbank") }
            player2 { house(House.LOGOS) }
        }
        s.run {
            useAbility("nepenthe-seed", "Omni")
            assertThat(p1.hand).contains("battle-fleet")
        }
    }
}
