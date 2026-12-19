package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.engine.ForgeRules
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** keyteki specs of `test/server/cards/03-WC` for the Untamed cards (batch B8). */
class WcUntamedTest {
    private fun PlayerState.creature(id: String) = creatures.single { it.cardId == id }
    private fun PlayerState.board() = creatures.map { it.cardId }
    private val filler = List(10) { "dust-pixie" }.toTypedArray()

    @Test
    fun `bramble lynx enters ready after a creature reaped this turn`() {
        val s = scenario { player1 { house(House.UNTAMED); inPlay("dew-faerie"); hand("bramble-lynx", "bramble-lynx") }; player2 { } }
        s.play("bramble-lynx")
        assertThat(s.p1.creatures.last().exhausted).isTrue()
        s.reap("dew-faerie")
        s.play("bramble-lynx")
        assertThat(s.p1.creatures.last().exhausted).isFalse()
    }

    @Test
    fun `imprinted murmook lowers our key cost and musthic murmook raises both`() {
        val s = scenario { player1 { house(House.UNTAMED); inPlay("imprinted-murmook"); inPlay("musthic-murmook") }; player2 { } }
        s.chooseHouse(House.UNTAMED)
        val lib = CoreCardLibrary.create()
        assertThat(ForgeRules.keyCost(lib, s.game, s.p1)).isEqualTo(6)
        assertThat(ForgeRules.keyCost(lib, s.game, s.p2)).isEqualTo(7)
    }

    @Test
    fun `unsuspecting prey damages up to 3 undamaged enemy creatures`() {
        val s = scenario { player1 { house(House.UNTAMED); hand("unsuspecting-prey") }; player2 { inPlay("dust-pixie"); inPlay("troll"); inPlay("krump"); inPlay("dextre") } }
        s.play("unsuspecting-prey")
        assertThat(s.p2.creatures.count { it.damage > 0 }).isEqualTo(2)
        assertThat(s.p2.board()).doesNotContain("dust-pixie")
    }

    @Test
    fun `cauldron boil doubles the damage on damaged creatures`() {
        val s = scenario { player1 { house(House.UNTAMED); hand("cauldron-boil") }; player2 { inPlay("troll", damage = 3); inPlay("krump") } }
        s.play("cauldron-boil")
        assertThat(s.p2.creature("troll").damage).isEqualTo(6)
        assertThat(s.p2.creature("krump").damage).isEqualTo(0)
    }

    @Test
    fun `fangtooth cavern destroys the least powerful creature at the end of the turn`() {
        val s = scenario { player1 { house(House.UNTAMED); artifact("fangtooth-cavern"); inPlay("troll"); deck(*filler) }; player2 { inPlay("dust-pixie") } }
        s.endTurn()
        assertThat(s.p2.creatures).isEmpty()
        assertThat(s.p1.board()).containsExactly("troll")
    }

    @Test
    fun `ghosthawk reaps with each neighbor`() {
        val s = scenario { player1 { house(House.UNTAMED); inPlay("dew-faerie"); inPlay("snufflegator"); hand("ghosthawk") }; player2 { } }
        s.play("ghosthawk", flank = 1)
        assertThat(s.p1.amber).isEqualTo(3)
    }

    @Test
    fun `harmonia gains 1A when we have fewer creatures than the enemy`() {
        val s = scenario { player1 { house(House.UNTAMED); inPlay("harmonia"); hand("troll") }; player2 { inPlay("troll"); inPlay("krump"); inPlay("dextre") } }
        s.play("troll")
        assertThat(s.p1.amber).isEqualTo(1)
    }

    @Test
    fun `kangaphant destroys each creature that reaps`() {
        val s = scenario { player1 { house(House.UNTAMED); inPlay("kangaphant"); inPlay("dew-faerie") }; player2 { } }
        s.reap("dew-faerie")
        assertThat(s.p1.board()).containsExactly("kangaphant")
    }

    @Test
    fun `mab the mad shuffles itself into the deck when it reaps`() {
        val s = scenario { player1 { house(House.UNTAMED); inPlay("mab-the-mad"); deck(*filler) }; player2 { } }
        s.reap("mab-the-mad")
        assertThat(s.p1.creatures).isEmpty()
        assertThat(s.p1.library).contains("mab-the-mad")
    }

    @Test
    fun `molephin damages each enemy creature when amber is stolen from its controller`() {
        val s = scenario { player1 { house(House.SHADOWS); hand("urchin"); inPlay("troll") }; player2 { amber(5); inPlay("molephin") } }
        s.play("urchin")
        assertThat(s.p1.creature("troll").damage).isEqualTo(1)
        assertThat(s.p1.board()).containsExactly("troll")
    }

    @Test
    fun `unnatural selection keeps our best three and their weakest three`() {
        val s = scenario { player1 { house(House.UNTAMED); hand("unnatural-selection"); inPlay("troll"); inPlay("krump"); inPlay("dextre"); inPlay("dust-pixie") }; player2 { inPlay("troll"); inPlay("krump"); inPlay("dextre"); inPlay("dust-pixie") } }
        s.play("unnatural-selection")
        assertThat(s.p1.creatures).hasSize(3)
        assertThat(s.p2.creatures).hasSize(3)
        assertThat(s.p2.board()).contains("dust-pixie")
        assertThat(s.p1.board()).doesNotContain("dust-pixie")
    }

    @Test
    fun `vineapple tree raises key costs until a key is forged`() {
        val s = scenario { player1 { house(House.UNTAMED); artifact("vineapple-tree") }; player2 { } }
        s.useAbility("vineapple-tree", "Put a growth counter on Vineapple Tree")
        assertThat(ForgeRules.keyCost(CoreCardLibrary.create(), s.game, s.p2)).isEqualTo(7)
    }

    @Test
    fun `deepwood druid fully heals a neighbor`() {
        val s = scenario { player1 { house(House.UNTAMED); inPlay("troll", damage = 5); hand("deepwood-druid") }; player2 { } }
        s.play("deepwood-druid", flank = 1)
        assertThat(s.p1.creature("troll").damage).isEqualTo(0)
    }

    @Test
    fun `eldest bear gains 2A before fighting from the center`() {
        val s = scenario { player1 { house(House.UNTAMED); inPlay("dust-pixie"); inPlay("eldest-bear"); inPlay("dust-pixie") }; player2 { inPlay("dextre") } }
        s.fight("eldest-bear", "dextre")
        assertThat(s.p1.amber).isEqualTo(2)
    }

    @Test
    fun `instrument of silence gives skirmish and fight amber`() {
        val s = scenario { player1 { house(House.UNTAMED); inPlay("dust-pixie"); hand("instrument-of-silence") }; player2 { inPlay("dextre") } }
        s.play("instrument-of-silence", target = s.p1.creature("dust-pixie").instanceId)
        assertThat(s.p1.creature("dust-pixie").keywords.containsKey("skirmish")).isTrue()
        s.fight("dust-pixie", "dextre")
        assertThat(s.p1.amber).isEqualTo(1)
    }

    @Test
    fun `low dawn shuffles Untamed creatures back and gains 2A with three`() {
        val s = scenario { player1 { house(House.UNTAMED); hand("low-dawn"); discard("dew-faerie", "snufflegator", "ancient-bear", "troll"); deck(*filler) }; player2 { } }
        s.play("low-dawn")
        assertThat(s.p1.amber).isEqualTo(3)
        assertThat(s.p1.discard).contains("troll")
    }

    @Test
    fun `song of the wild gives reaps one amber`() {
        val s = scenario { player1 { house(House.UNTAMED); hand("song-of-the-wild"); inPlay("dew-faerie") }; player2 { } }
        s.play("song-of-the-wild")
        s.reap("dew-faerie")
        assertThat(s.p1.amber).isEqualTo(3)
    }

    @Test
    fun `the fittest gives each friendly creature a counter`() {
        val s = scenario { player1 { house(House.UNTAMED); hand("the-fittest"); inPlay("dust-pixie"); inPlay("troll") }; player2 { } }
        s.play("the-fittest")
        assertThat(s.p1.creature("dust-pixie").power).isEqualTo(2)
        assertThat(s.p1.creature("troll").power).isEqualTo(9)
    }

    @Test
    fun `creed of nature gives skirmish and assault equal to power`() {
        val s = scenario { player1 { house(House.UNTAMED); artifact("creed-of-nature"); inPlay("troll") }; player2 { } }
        s.useAbility("creed-of-nature", "Omni")
        assertThat(s.p1.artifacts).isEmpty()
        assertThat(s.p1.creature("troll").keywords["assault"]).isEqualTo(8)
    }

    @Test
    fun `giant gnawbill destroys an artifact of the chosen house`() {
        val s = scenario { player1 { house(House.UNTAMED); inPlay("giant-gnawbill") }; player2 { artifact("lash-of-broken-dreams") } }
        s.chooseHouse(House.DIS)
        assertThat(s.p2.artifacts).isEmpty()
    }

    @Test
    fun `moor wolf readies each other wolf`() {
        val s = scenario { player1 { house(House.UNTAMED); hand("moor-wolf"); inPlay("moor-wolf") }; player2 { } }
        s.p1.creature("moor-wolf").exhausted = true
        s.play("moor-wolf")
        assertThat(s.p1.creatures.first().exhausted).isFalse()
    }

    @Test
    fun `nepeta gigantica stuns a creature with power 5 or more`() {
        val s = scenario { player1 { house(House.UNTAMED); artifact("nepeta-gigantica") }; player2 { inPlay("dust-pixie"); inPlay("troll") } }
        s.useAbility("nepeta-gigantica", "Stun a creature with power 5 or higher, or stun a Giant creature")
        assertThat(s.p2.creature("troll").stun).isTrue()
        assertThat(s.p2.creature("dust-pixie").stun).isFalse()
    }

    @Test
    fun `wild spirit captures on reap`() {
        val s = scenario { player1 { house(House.UNTAMED); inPlay("dew-faerie"); hand("wild-spirit") }; player2 { amber(3) } }
        s.play("wild-spirit", target = s.p1.creature("dew-faerie").instanceId)
        s.reap("dew-faerie")
        assertThat(s.p1.creature("dew-faerie").capturedAmber).isEqualTo(1)
    }
}
