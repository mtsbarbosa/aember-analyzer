package com.aember.analyzer.engine

import com.aember.analyzer.domain.engine.cards.*
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Sacrificing is destroying (keyteki `DestroyAction`), and so is an immediate destroy inside an effect. */
class SacrificeTest {

    @Test
    fun `a sacrificed Bad Penny returns to hand`() {
        scenario {
            player1 {
                house(House.DIS)
                hand("pawn-sacrifice")
                inPlay("bad-penny")
            }
            player2 { inPlay("troll") }
        }.run {
            play("pawn-sacrifice")

            assertThat(p1.hand).contains("bad-penny")
            assertThat(p1.discard).doesNotContain("bad-penny")
            assertThat(p2.creatures.single().damage).isEqualTo(3)
        }
    }

    @Test
    fun `a sacrifice sets off destroy reactions`() {
        scenario {
            player1 {
                house(House.DIS)
                hand("pawn-sacrifice")
                inPlay("urchin")
                artifact("soul-snatcher")
            }
            player2 { inPlay("troll") }
        }.run {
            play("pawn-sacrifice")

            // Pawn Sacrifice's own pip, plus 1 from Soul Snatcher for the destroyed Urchin.
            assertThat(p1.amber).isEqualTo(2)
            assertThat(p1.creaturesDestroyedThisTurn).isEqualTo(1)
        }
    }

    @Test
    fun `Armageddon Cloak stops the sacrifice, so nothing follows from it`() {
        scenario {
            player1 {
                house(House.DIS, House.SANCTUM)
                hand("armageddon-cloak", "pawn-sacrifice")
                inPlay("urchin")
            }
            player2 { inPlay("troll") }
        }.run {
            play("armageddon-cloak", target = p1.creatures.single().instanceId, house = House.SANCTUM)
            endTurn()
            endTurn()
            play("pawn-sacrifice", house = House.DIS)

            assertThat(p1.creatures.map { it.cardId }).containsExactly("urchin")
            assertThat(p1.creatures.single().upgrades).isEmpty()
            assertThat(p2.creatures.single().damage).isZero()
        }
    }
}
