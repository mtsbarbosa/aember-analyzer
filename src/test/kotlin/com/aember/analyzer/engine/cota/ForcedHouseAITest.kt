package com.aember.analyzer.engine.cota

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.TacticalAI
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.PlayerSpec
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class ForcedHouseAITest {

    private val library = CoreCardLibrary.create()

    private fun named(lastCalled: House?, smart: Boolean = true, opponent: PlayerSpec.() -> Unit): House? {
        val s = scenario {
            player1 { house(House.DIS); hand("control-the-weak") }
            player2 {
                house(House.BROBNAR, House.LOGOS, House.SHADOWS)
                hand("troll", "troll", "troll", "troll", "troll", "troll")
                opponent()
            }
        }
        val ai = TacticalAI(library, AISettings().withOverrides("forcedHouseSmart=$smart"))
        s.game.forcedHouseChooser = { p -> ai.chooseForcedHouse(s.game, p) }
        s.p2.lastChosenHouse = lastCalled
        s.play("control-the-weak")
        return s.p2.forcedHouseNextTurn
    }

    private val brobnar = listOf("troll", "bumpsy", "headhunter", "valdr", "smaaash", "ganger-chieftain", "rogue-ogre", "wardrummer")
    private val logos = listOf("mother", "doc-bookton", "batdrone", "dextre", "titan-librarian", "neutron-shark", "brain-eater", "timetraveller")
    private val shadows = listOf("urchin", "dodger", "noddy-the-thief", "silvertooth", "umbra", "nexus", "old-bruno", "macis-asp")
    private val threeHouses = (brobnar + logos + shadows).toTypedArray()

    private fun PlayerSpec.discarded(logosGone: Int, shadowsGone: Int = 0) {
        val gone = logos.take(logosGone) + shadows.take(shadowsGone)
        deck(*threeHouses.filter { it !in gone }.toTypedArray())
        discard(*gone.toTypedArray())
    }

    @Test
    fun `with nothing on the table it names the house they just called`() {
        for (house in listOf(House.BROBNAR, House.LOGOS, House.SHADOWS)) {
            assertThat(named(house) { deck(*threeHouses) }).isEqualTo(house)
        }
    }

    @Test
    fun `it does not name the house they just called when that house has a board to reap with`() {
        val name = named(House.BROBNAR) {
            deck(*threeHouses)
            repeat(4) { inPlay("troll") }
        }
        assertThat(name).isNotEqualTo(House.BROBNAR)
    }

    @Test
    fun `stunned creatures are no reason to avoid a house`() {
        val name = named(House.BROBNAR) {
            deck(*threeHouses)
            repeat(4) { inPlay("troll", stunned = true) }
        }
        assertThat(name).isEqualTo(House.BROBNAR)
    }

    @Test
    fun `a house that is mostly discarded is one they hold little of`() {
        assertThat(named(null) { discarded(logosGone = 0, shadowsGone = 7) }).isEqualTo(House.SHADOWS)
    }

    @Test
    fun `the discard pile is only read roughly`() {
        // Three and six cards gone both look like "some", so it is a tie and the first such house is named.
        // An exact count would name Shadows.
        assertThat(named(null) { discarded(logosGone = 3, shadowsGone = 6) }).isEqualTo(House.LOGOS)
    }

    @Test
    fun `switched off, the card keeps its own rule`() {
        val name = named(House.SHADOWS, smart = false) {
            deck(*threeHouses)
            discard("troll", "urchin")
        }
        assertThat(name).isEqualTo(House.LOGOS)
    }
}
