package com.aember.analyzer.engine.cota

import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class BorrowedArtifactTest {

    @Test
    fun `an opponent's artifact used through Poltergeist aims at the opponent`() {
        val scenario = scenario {
            player1 {
                house(House.DIS)
                hand("poltergeist")
                inPlay("troll")
            }
            player2 {
                artifact("cannon")
                inPlay("bumpsy")
            }
        }
        scenario.run {
            play("poltergeist")
            assertThat(p2.creatures.single().damage).isEqualTo(2)
            assertThat(p1.creatures.single().damage).isZero()
            assertThat(p2.artifacts).isEmpty()
            assertThat(p2.discard).contains("cannon")
        }
    }

    @Test
    fun `an opponent's artifact used through Remote Access aims at the opponent and stays theirs`() {
        val scenario = scenario {
            player1 {
                house(House.LOGOS)
                hand("remote-access")
                inPlay("troll")
            }
            player2 {
                artifact("cannon")
                inPlay("bumpsy")
            }
        }
        scenario.run {
            play("remote-access")
            assertThat(p2.creatures.single().damage).isEqualTo(2)
            assertThat(p1.creatures.single().damage).isZero()
            assertThat(p2.artifacts.map { it.cardId }).containsExactly("cannon")
            assertThat(p2.artifacts.single().controllerIndex).isEqualTo(1)
            assertThat(p1.artifacts).isEmpty()
        }
    }

    @Test
    fun `Poltergeist uses an Omni ability`() {
        val scenario = scenario {
            player1 {
                house(House.DIS)
                hand("poltergeist")
                artifact("lifeward")
            }
            player2 {}
        }
        scenario.run {
            play("poltergeist")
            assertThat(p1.discard).contains("lifeward")
            assertThat(p2.deniedCardTypeNextTurn).isNotNull()
        }
    }

    @Test
    fun `Poltergeist destroys an artifact it cannot use`() {
        val scenario = scenario {
            player1 {
                house(House.DIS)
                hand("poltergeist")
            }
            player2 {
                artifact("iron-obelisk")
            }
        }
        scenario.run {
            play("poltergeist")
            assertThat(p2.artifacts).isEmpty()
            assertThat(p2.discard).contains("iron-obelisk")
        }
    }

    @Test
    fun `Poltergeist prefers destroying the opponent's artifact to spending its own`() {
        val scenario = scenario {
            player1 {
                house(House.DIS)
                hand("poltergeist")
                artifact("library-of-babble")
                deck("troll", "troll")
            }
            player2 {
                artifact("iron-obelisk")
            }
        }
        scenario.run {
            play("poltergeist")
            assertThat(p1.artifacts.map { it.cardId }).containsExactly("library-of-babble")
            assertThat(p2.artifacts).isEmpty()
        }
    }
}
