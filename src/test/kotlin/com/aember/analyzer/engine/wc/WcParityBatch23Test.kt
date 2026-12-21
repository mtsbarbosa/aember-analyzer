package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/**
 * keyteki specs of 03-WC, parity batch 23: Discombobulator, Draining Touch, Gravelguts, Igon the Terrible, Information
 * Officer Gray, Instrument of Silence, Low Dawn, Mega Alaka, Mega Cowfyne and Mega Ganger Chieftain.
 */
class WcParityBatch23Test {
    private fun PlayerState.creature(id: String) = creatures.single { it.cardId == id }
    private fun PlayerState.board() = creatures.map { it.cardId }
    private val filler = List(10) { "dust-pixie" }.toTypedArray()

    private fun Scenario.picks(vararg ids: String): MutableList<List<String>> {
        val left = ids.toMutableList()
        val offered = mutableListOf<List<String>>()
        game.creaturePicker = { _, _, options: List<InPlayCard> ->
            offered += options.map { it.cardId }
            val want = left.removeFirstOrNull()
            options.firstOrNull { it.cardId == want }
        }
        return offered
    }

    private fun Scenario.chooses(vararg answers: List<String>): MutableList<List<String>> {
        val left = answers.toMutableList()
        val offered = mutableListOf<List<String>>()
        game.cardChooser = { _, options ->
            offered += options.toList()
            val want = left.removeFirstOrNull() ?: emptyList()
            want.map { options.indexOf(it) }
        }
        return offered
    }

    private fun Scenario.confirms(vararg answers: Boolean) {
        val left = answers.toMutableList()
        game.confirmChooser = { _, _ -> left.removeFirstOrNull() }
    }

    // Discombobulator

    private fun discombobulated(house: House, card: String): Scenario {
        val s = scenario {
            player1 { house(House.LOGOS); inPlay("eyegor"); hand("discombobulator"); deck(*filler) }
            player2 { amber(4); hand("urchin", "dextre"); deck(*filler) }
        }
        s.play("discombobulator", target = s.p1.creature("eyegor").instanceId)
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(4)
        s.endTurn()
        s.chooseHouse(house)
        s.play(card)
        return s
    }

    @Test
    fun `discombobulator stops amber from being stolen while it is in play`() {
        val s = discombobulated(House.SHADOWS, "urchin")
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(4)
    }

    @Test
    fun `discombobulator still lets amber be captured`() {
        val s = discombobulated(House.LOGOS, "dextre")
        assertThat(s.p1.amber).isEqualTo(0)
        assertThat(s.p2.amber).isEqualTo(4)
        assertThat(s.p2.creature("dextre").capturedAmber).isEqualTo(1)
    }

    // Draining Touch

    @Test
    fun `draining touch lets a creature without amber be selected`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("dendrix", capturedAmber = 4); hand("draining-touch") }
            player2 { inPlay("dust-imp"); inPlay("spyyyder", capturedAmber = 1) }
        }
        val offered = s.picks("dust-imp")
        s.play("draining-touch")
        assertThat(offered.single()).containsExactly("dust-imp")
        assertThat(s.p2.board()).containsExactly("spyyyder")
        assertThat(s.p2.discard).contains("dust-imp")
    }

    @Test
    fun `draining touch fizzles when every creature has amber`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("dendrix", capturedAmber = 4); hand("draining-touch") }
            player2 { inPlay("dust-imp", capturedAmber = 1); inPlay("spyyyder", capturedAmber = 1) }
        }
        s.play("draining-touch")
        assertThat(s.p1.board()).containsExactly("dendrix")
        assertThat(s.p2.board()).containsExactlyInAnyOrder("dust-imp", "spyyyder")
    }

    // Gravelguts

    @Test
    fun `gravelguts gets 2 power counters when it destroys a creature in a fight`() {
        val s = scenario {
            player1 { house(House.BROBNAR); amber(1); inPlay("mugwump"); inPlay("gravelguts"); inPlay("foozle"); inPlay("troll") }
            player2 { amber(1); artifact("nexus"); inPlay("brend-the-fanatic"); inPlay("silvertooth") }
        }
        s.fight("gravelguts", "silvertooth")
        assertThat(s.p2.board()).doesNotContain("silvertooth")
        assertThat(s.p1.creature("gravelguts").damage).isEqualTo(2)
        assertThat(s.p1.creature("gravelguts").powerCounters).isEqualTo(2)
    }

    @Test
    fun `gravelguts gets 2 power counters when it destroys the attacker while defending`() {
        val s = scenario {
            player1 { house(House.BROBNAR); amber(1); inPlay("mugwump"); inPlay("gravelguts"); inPlay("foozle"); inPlay("troll"); deck(*filler) }
            player2 { amber(1); artifact("nexus"); inPlay("brend-the-fanatic"); inPlay("silvertooth"); deck(*filler) }
        }
        s.endTurn()
        s.chooseHouse(House.SHADOWS)
        s.fight("silvertooth", "gravelguts")
        assertThat(s.p2.board()).doesNotContain("silvertooth")
        assertThat(s.p1.creature("gravelguts").damage).isEqualTo(2)
        assertThat(s.p1.creature("gravelguts").powerCounters).isEqualTo(2)
    }

    // Igon the Terrible

    @Test
    fun `igon the terrible is destroyed at once when igon the green has not been purged`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("overlord-greking"); hand("igon-the-terrible", "igon-the-green") }
            player2 { inPlay("mother"); inPlay("troll"); inPlay("dextre") }
        }
        s.play("igon-the-terrible")
        assertThat(s.p1.discard).contains("igon-the-terrible")
        assertThat(s.p1.board()).doesNotContain("igon-the-terrible")
    }

    @Test
    fun `igon the terrible plays as normal when igon the green is purged`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("overlord-greking"); hand("igon-the-terrible") }
            player2 { inPlay("mother"); inPlay("troll"); inPlay("dextre") }
        }
        s.p1.purged.add("igon-the-green")
        s.play("igon-the-terrible")
        assertThat(s.p1.board()).contains("igon-the-terrible")
    }

    // Information Officer Gray

    private fun gray(): Scenario = scenario {
        player1 {
            house(House.STAR_ALLIANCE)
            inPlay("mindwarper")
            hand("information-officer-gray", "zorg", "combat-pheromones", "soft-landing", "dextre", "lieutenant-khrkhar")
        }
        player2 { inPlay("troll") }
    }

    @Test
    fun `information officer gray archives the selected non star alliance card`() {
        val s = gray()
        val offered = s.chooses(listOf("dextre"))
        s.play("information-officer-gray")
        assertThat(offered.single()).containsExactlyInAnyOrder("zorg", "combat-pheromones", "soft-landing", "dextre")
        assertThat(s.p1.archives).containsExactly("dextre")
    }

    @Test
    fun `information officer gray may select no card`() {
        val s = gray()
        s.chooses(emptyList())
        s.play("information-officer-gray")
        assertThat(s.p1.archives).isEmpty()
    }

    // Instrument of Silence

    @Test
    fun `instrument of silence gains an amber when the host fights an elusive creature`() {
        val s = scenario {
            player1 { house(House.UNTAMED); inPlay("dust-pixie"); hand("instrument-of-silence") }
            player2 { amber(1); artifact("nexus"); inPlay("yantzee-gang") }
        }
        s.play("instrument-of-silence", target = s.p1.creature("dust-pixie").instanceId)
        s.fight("dust-pixie", "yantzee-gang")
        assertThat(s.p1.board()).contains("dust-pixie")
        assertThat(s.p1.amber).isEqualTo(1)
    }

    @Test
    fun `instrument of silence gives skirmish`() {
        val s = scenario {
            player1 { house(House.UNTAMED); inPlay("dust-pixie"); hand("instrument-of-silence") }
            player2 { amber(1); inPlay("yantzee-gang") }
        }
        s.play("instrument-of-silence", target = s.p1.creature("dust-pixie").instanceId)
        s.fight("dust-pixie", "yantzee-gang")
        assertThat(s.p1.board()).contains("dust-pixie")
        assertThat(s.p2.creature("yantzee-gang").damage).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(1)
    }

    // Low Dawn

    @Test
    fun `low dawn gives 2 amber with 3 or more untamed creatures in the discard and shuffles them into the deck`() {
        val s = scenario {
            player1 {
                house(House.UNTAMED); hand("low-dawn", "dew-faerie"); deck(*filler)
                discard("dust-pixie", "kangaphant", "snufflegator", "duskwitch")
            }
            player2 { inPlay("mighty-tiger"); inPlay("grabber-jammer") }
        }
        s.play("low-dawn")
        assertThat(s.p1.amber).isEqualTo(3)
        assertThat(s.p1.discard).doesNotContain("dust-pixie", "kangaphant", "snufflegator", "duskwitch")
        assertThat(s.p1.library).contains("kangaphant", "snufflegator", "duskwitch")
    }

    @Test
    fun `low dawn gives nothing extra with 2 or fewer untamed creatures in the discard`() {
        val s = scenario {
            player1 {
                house(House.UNTAMED); hand("low-dawn", "dew-faerie"); deck(*filler)
                discard("snufflegator", "duskwitch")
            }
            player2 { inPlay("mighty-tiger"); inPlay("grabber-jammer") }
        }
        s.play("low-dawn")
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p1.library).contains("snufflegator", "duskwitch")
    }

    // Mega Alaka

    @Test
    fun `mega alaka enters play exhausted when no creature has fought this turn`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("troll"); hand("mega-alaka") }
            player2 { artifact("nexus") }
        }
        s.play("mega-alaka")
        assertThat(s.p1.creature("mega-alaka").exhausted).isTrue()
    }

    @Test
    fun `mega alaka enters play ready when a friendly creature has fought this turn`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("troll"); hand("mega-alaka") }
            player2 { inPlay("dust-pixie") }
        }
        s.fight("troll", "dust-pixie")
        s.play("mega-alaka")
        assertThat(s.p1.creature("mega-alaka").exhausted).isFalse()
    }

    // Mega Cowfyne

    @Test
    fun `mega cowfyne deals 2 damage to each neighbor of the creature it fights`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("mega-cowfyne") }
            player2 { inPlay("troll"); inPlay("nexus"); inPlay("dodger") }
        }
        s.fight("mega-cowfyne", "nexus")
        assertThat(s.p2.creature("troll").damage).isEqualTo(2)
        assertThat(s.p2.creature("dodger").damage).isEqualTo(2)
    }

    @Test
    fun `mega cowfyne only hurts existing neighbors when fighting a flank creature`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("mega-cowfyne") }
            player2 { inPlay("troll"); inPlay("nexus"); inPlay("dodger") }
        }
        s.fight("mega-cowfyne", "troll")
        assertThat(s.p2.creature("nexus").damage).isEqualTo(2)
        assertThat(s.p2.creature("dodger").damage).isEqualTo(0)
    }

    // Mega Ganger Chieftain

    @Test
    fun `mega ganger chieftain readies and fights with a chosen friendly neighbor`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("ancient-bear"); inPlay("troll", exhausted = true); hand("mega-ganger-chieftain") }
            player2 { inPlay("bumpsy") }
        }
        val offered = s.picks("troll")
        s.play("mega-ganger-chieftain")
        assertThat(offered.single()).containsExactly("troll")
        assertThat(s.p1.creature("troll").exhausted).isTrue()
        assertThat(s.p2.board()).isEmpty()
        assertThat(s.p2.discard).contains("bumpsy")
    }

    @Test
    fun `mega ganger chieftain can be skipped`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("ancient-bear"); inPlay("troll", exhausted = true); hand("mega-ganger-chieftain") }
            player2 { inPlay("bumpsy") }
        }
        s.confirms(false)
        s.play("mega-ganger-chieftain")
        assertThat(s.p1.creature("troll").exhausted).isTrue()
        assertThat(s.p2.board()).containsExactly("bumpsy")
    }
}
