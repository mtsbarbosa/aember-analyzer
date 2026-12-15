package com.aember.analyzer.engine.aoa

import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/**
 * keyteki destroys the creatures that died in a fight before Fight abilities resolve. Neffru cases from
 * `test/server/cards/02-AoA/Neffru.spec.js`, "should trigger after Neffru" from `01-Core/Dodger.spec.js`.
 */
class AoaFightOrderTest {

    private fun board() = scenario {
        player1 {
            house(House.DIS)
            inPlay("ancient-yurk")
            inPlay("neffru")
            inPlay("ember-imp")
        }
        player2 {
            amber(3)
            inPlay("doc-bookton")
            inPlay("brain-eater")
            inPlay("dysania")
            inPlay("helper-bot")
            inPlay("dodger")
        }
    }

    @Test
    fun `should cause the controller of a destroyed creature (opponent) to gain an amber`() {
        board().run {
            fight("ancient-yurk", "doc-bookton")
            assertThat(p2.discard).contains("doc-bookton")
            assertThat(p1.amber to p2.amber).isEqualTo(0 to 4)
        }
    }

    @Test
    fun `should cause the controller of a destroyed creature (self) to gain an amber`() {
        board().run {
            fight("ember-imp", "doc-bookton")
            assertThat(p1.discard).contains("ember-imp")
            assertThat(p1.amber to p2.amber).isEqualTo(1 to 3)
        }
    }

    @Test
    fun `should not cause anyone to gain an amber when Neffru attacks and they both die`() {
        board().run {
            fight("neffru", "dysania")
            assertThat(p1.discard).contains("neffru")
            assertThat(p2.discard).contains("dysania")
            assertThat(p1.amber to p2.amber).isEqualTo(0 to 3)
        }
    }

    @Test
    fun `should not cause anyone to gain an amber when Neffru is attacked and they both die`() {
        board().run {
            endTurn()
            game.activePlayer().activeHouse = House.LOGOS
            fight("dysania", "neffru")
            assertThat(p1.discard).contains("neffru")
            assertThat(p1.amber to p2.amber).isEqualTo(0 to 3)
        }
    }

    @Test
    fun `should cause the owner of a destroyed creature to gain an amber when Neffru attacks and kills it`() {
        board().run {
            fight("neffru", "helper-bot")
            assertThat(p2.discard).contains("helper-bot")
            assertThat(p1.amber to p2.amber).isEqualTo(0 to 4)
        }
    }

    @Test
    fun `should not cause Neffru's owner to gain an amber when Neffru is destroyed`() {
        board().run {
            endTurn()
            game.activePlayer().activeHouse = House.LOGOS
            fight("brain-eater", "neffru")
            assertThat(p1.discard).contains("neffru")
            assertThat(p1.amber to p2.amber).isEqualTo(0 to 3)
        }
    }

    @Test
    fun `should happen before a fight effect`() {
        board().run {
            endTurn()
            game.activePlayer().activeHouse = House.SHADOWS
            fight("dodger", "ember-imp")
            assertThat(p1.amber to p2.amber).isEqualTo(0 to 4)
        }
    }

    @Test
    fun `should trigger after Neffru`() {
        scenario {
            player1 {
                house(House.SHADOWS)
                inPlay("dodger")
            }
            player2 {
                inPlay("bad-penny")
                inPlay("neffru")
            }
        }.run {
            fight("dodger", "bad-penny")
            assertThat(p2.hand).contains("bad-penny")
            assertThat(p1.amber to p2.amber).isEqualTo(1 to 0)
        }
    }

    @Test
    fun `a Fight ability cannot pick the creature that just died`() {
        scenario {
            player1 {
                house(House.BROBNAR)
                inPlay("kelifi-dragon")
            }
            player2 {
                inPlay("troll")
                inPlay("dust-imp")
            }
        }.run {
            fight("kelifi-dragon", "troll")
            assertThat(p2.creatures).isEmpty()
        }
    }

    @Test
    fun `Krump takes no amber when it dies in the same fight`() {
        scenario {
            player1 {
                house(House.BROBNAR)
                inPlay("krump")
            }
            player2 {
                amber(3)
                inPlay("troll", power = 6)
            }
        }.run {
            fight("krump", "troll")
            assertThat(p1.creatures).isEmpty()
            assertThat(p2.creatures).isEmpty()
            assertThat(p2.amber).isEqualTo(3)
        }
    }

    @Test
    fun `Overlord Greking cannot claim a creature whose Destroyed ability took it elsewhere`() {
        scenario {
            player1 {
                house(House.DIS)
                inPlay("overlord-greking")
            }
            player2 {
                inPlay("bad-penny")
            }
        }.run {
            fight("overlord-greking", "bad-penny")
            assertThat(p2.hand).containsExactly("bad-penny")
            assertThat(p1.creatures.map { it.cardId }).containsExactly("overlord-greking")
        }
    }

    @Test
    fun `should cause the owner of a creature that changed controller and dies in a fight to gain an aember`() {
        scenario {
            player1 {
                house(House.DIS)
                inPlay("ember-imp")
                inPlay("neffru")
            }
            player2 {
                amber(3)
            }
        }.run {
            endTurn()
            game.activePlayer().activeHouse = House.DIS
            // The spec takes the creature with Harland Mindlock; only the control change matters here.
            val taken = p1.creatures.removeAt(0).apply { controllerIndex = 1 }
            p2.creatures.add(taken)
            fight("ember-imp", "neffru")
            assertThat(p1.discard).contains("ember-imp")
            assertThat(p1.amber to p2.amber).isEqualTo(1 to 3)
        }
    }

    @Test
    fun `should not trigger if creature is warded`() {
        board().run {
            p2.creatures.single { it.cardId == "helper-bot" }.ward = true
            fight("neffru", "helper-bot")
            assertThat(p2.creatures.map { it.cardId }).contains("helper-bot")
            assertThat(p1.amber to p2.amber).isEqualTo(0 to 3)
        }
    }
}
