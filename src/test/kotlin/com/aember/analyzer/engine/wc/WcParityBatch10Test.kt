package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/**
 * keyteki specs of 03-WC, parity batch 10: Keyforgery, Hugger-Mugger, Harbinger of Doom, Groupthink Tank, Gron
 * Nine-Toes, Gleeful Mayhem, Dendrix and Daughter.
 * BLOCKED: Keyforgery's Keyfrog and Turnkey cases (neither card is in the catalog) and the order prompt of two
 * Keyforgeries (the first one in play asks first here).
 */
class WcParityBatch10Test {
    private fun PlayerState.creature(id: String) = creatures.single { it.cardId == id }
    private val filler = List(10) { "dust-pixie" }.toTypedArray()

    // ---- keyforgery
    private fun forgery(copies: Int = 1, p2Amber: Int = 6, hand: Array<String> = Array(6) { "lamindra" }) = scenario {
        player1 { house(House.SHADOWS); repeat(copies) { artifact("keyforgery") }; hand(*hand); deck(*filler) }
        player2 { amber(p2Amber); inPlay("troll"); deck(*filler) }
    }

    private fun Scenario.names(vararg houses: House) {
        val left = houses.toMutableList()
        game.keyforgeryChooser = { _, _ -> left.removeFirstOrNull() }
    }

    @Test
    fun `keyforgery does not ask when the opponent forges no key`() {
        val s = forgery(p2Amber = 0)
        var asked = 0
        s.game.keyforgeryChooser = { _, _ -> asked++; null }
        s.endTurn()
        assertThat(asked).isEqualTo(0)
    }

    @Test
    fun `keyforgery does not ask when its own controller forges`() {
        val s = forgery(p2Amber = 0)
        s.p1.amber = 6
        var asked = 0
        s.game.keyforgeryChooser = { _, _ -> asked++; null }
        s.endTurn(); s.chooseHouse(House.BROBNAR); s.endTurn()
        assertThat(asked).isEqualTo(0)
        assertThat(s.p1.keys).isEqualTo(1)
    }

    @Test
    fun `keyforgery lets the key forge when the named house matches the revealed card`() {
        val s = forgery()
        s.names(House.SHADOWS)
        s.endTurn()
        assertThat(s.p2.keys).isEqualTo(1)
        assertThat(s.p1.artifacts.map { it.cardId }).containsExactly("keyforgery")
    }

    @Test
    fun `keyforgery destroys itself and skips the forge when the named house is wrong`() {
        val s = forgery()
        s.names(House.DIS)
        s.endTurn()
        assertThat(s.p2.keys).isEqualTo(0)
        assertThat(s.p2.amber).isEqualTo(6)
        assertThat(s.p1.artifacts).isEmpty()
        assertThat(s.p1.discard).contains("keyforgery")
    }

    @Test
    fun `keyforgery accepts a named house outside the owner's deck and loses`() {
        val s = forgery()
        s.names(House.SKYBORN)
        s.endTurn()
        assertThat(s.p2.keys).isEqualTo(0)
        assertThat(s.p2.amber).isEqualTo(6)
        assertThat(s.p1.discard).contains("keyforgery")
    }

    @Test
    fun `keyforgery forges when its controller has no card to reveal`() {
        val s = forgery(hand = emptyArray())
        s.p1.library.clear(); s.p1.discard.clear()
        var asked = 0
        s.game.keyforgeryChooser = { _, _ -> asked++; House.SKYBORN }
        s.endTurn()
        assertThat(s.p2.keys).isEqualTo(1)
        assertThat(s.p1.artifacts.map { it.cardId }).containsExactly("keyforgery")
    }

    @Test
    fun `two keyforgeries cancel the forge at the first one and do not ask the second`() {
        val s = forgery(copies = 2)
        s.names(House.DIS)
        s.endTurn()
        assertThat(s.p2.keys).isEqualTo(0)
        assertThat(s.p1.artifacts).hasSize(1)
        assertThat(s.p1.discard.count { it == "keyforgery" }).isEqualTo(1)
    }

    @Test
    fun `two keyforgeries ask the second after a correct name and can cancel there`() {
        val s = forgery(copies = 2)
        s.names(House.SHADOWS, House.DIS)
        s.endTurn()
        assertThat(s.p2.keys).isEqualTo(0)
        assertThat(s.p1.artifacts).hasSize(1)
    }

    @Test
    fun `two keyforgeries with two correct names let the key forge`() {
        val s = forgery(copies = 2)
        s.names(House.SHADOWS, House.SHADOWS)
        s.endTurn()
        assertThat(s.p2.keys).isEqualTo(1)
        assertThat(s.p1.artifacts).hasSize(2)
    }

    // ---- hugger-mugger
    private fun hugger(p1Keys: Int = 0, p2Keys: Int = 0, p2Amber: Int = 6) = scenario {
        player1 { house(House.SHADOWS); keys(p1Keys); inPlay("flaxia"); hand("hugger-mugger"); deck(*filler) }
        player2 { amber(p2Amber); keys(p2Keys); inPlay("lamindra"); deck(*filler) }
    }.also { it.play("hugger-mugger") }

    @Test
    fun `hugger mugger captures 1 and steals 1 when the opponent has more keys`() {
        val s = hugger(p2Keys = 2)
        assertThat(s.p1.creature("hugger-mugger").capturedAmber).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(4)
    }

    @Test
    fun `hugger mugger does not steal when the opponent's keys are not greater`() {
        val s = hugger(p1Keys = 2, p2Keys = 2)
        assertThat(s.p1.creature("hugger-mugger").capturedAmber).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(0)
        assertThat(s.p2.amber).isEqualTo(5)
    }

    @Test
    fun `hugger mugger with the opponent on 1 amber captures it and steals nothing`() {
        val s = hugger(p2Amber = 1)
        assertThat(s.p1.creature("hugger-mugger").capturedAmber).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(0)
        assertThat(s.p2.amber).isEqualTo(0)
    }

    @Test
    fun `hugger mugger with the opponent on 0 amber does nothing`() {
        val s = hugger(p2Amber = 0)
        assertThat(s.p1.creature("hugger-mugger").capturedAmber).isEqualTo(0)
        assertThat(s.p1.amber).isEqualTo(0)
        assertThat(s.p2.amber).isEqualTo(0)
    }

    // ---- harbinger-of-doom
    @Test
    fun `harbinger of doom clears the board when it is destroyed`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("harbinger-of-doom"); inPlay("spyyyder"); inPlay("rustgnawer"); deck(*filler) }
            player2 { amber(2); inPlay("brain-eater"); inPlay("batdrone"); inPlay("mother"); hand("remote-access"); deck(*filler) }
        }
        s.fight("harbinger-of-doom", "mother")
        assertThat(s.p1.creatures).isEmpty()
        assertThat(s.p2.creatures).isEmpty()
        assertThat(s.p1.discard).contains("harbinger-of-doom", "spyyyder", "rustgnawer")
        assertThat(s.p2.discard).contains("brain-eater", "batdrone", "mother")
    }

    @Test
    fun `two harbingers destroyed by a wipe destroy a warded creature that kept its ward`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("mindwarper"); hand("gateway-to-dis"); deck(*filler) }
            player2 { inPlay("harbinger-of-doom"); inPlay("harbinger-of-doom"); deck(*filler) }
        }
        s.p1.creature("mindwarper").ward = true
        s.play("gateway-to-dis")
        assertThat(s.p1.creatures).isEmpty()
        assertThat(s.p2.creatures).isEmpty()
        assertThat(s.p1.discard).contains("mindwarper")
        assertThat(s.p2.discard.count { it == "harbinger-of-doom" }).isEqualTo(2)
    }

    // ---- groupthink-tank
    @Test
    fun `groupthink tank damages each creature that shares a house with a neighbor`() {
        val s = scenario {
            player1 { house(House.LOGOS); inPlay("groupthink-tank"); inPlay("yxilx-dominator"); inPlay("troll"); deck(*filler) }
            player2 { amber(3); inPlay("shooler"); inPlay("gub"); inPlay("skullion"); inPlay("zorg"); inPlay("archimedes"); deck(*filler) }
        }
        s.useAbility("groupthink-tank", "Deal 4D to each creature that shares a house with at least 1 of its neighbors")
        assertThat(s.p1.creature("groupthink-tank").damage).isEqualTo(0)
        assertThat(s.p2.creature("zorg").damage).isEqualTo(0)
        assertThat(s.p2.creature("archimedes").damage).isEqualTo(0)
        assertThat(s.p2.creature("shooler").damage).isEqualTo(4)
        assertThat(s.p2.creature("gub").damage).isEqualTo(4)
        assertThat(s.p2.creature("skullion").damage).isEqualTo(2)
    }

    // ---- gron-nine-toes
    @Test
    fun `gron nine-toes gets 4 power while it is damaged`() {
        val s = scenario {
            player1 { house(House.BROBNAR); amber(1); hand("ballcano"); inPlay("gron-nine-toes"); deck(*filler) }
            player2 { amber(4); hand("poison-wave"); deck(*filler) }
        }
        assertThat(s.p1.creature("gron-nine-toes").power).isEqualTo(5)
        s.play("ballcano")
        val gron = s.p1.creature("gron-nine-toes")
        assertThat(gron.damage).isEqualTo(4)
        assertThat(gron.power).isEqualTo(9)
        s.endTurn(); s.chooseHouse(House.SHADOWS)
        s.play("poison-wave")
        assertThat(gron.damage).isEqualTo(6)
        assertThat(gron.power).isEqualTo(9)
    }

    // ---- gleeful-mayhem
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

    @Test
    fun `gleeful mayhem deals 5 damage to the creature of each house in play and offers only houses in play`() {
        val s = scenario {
            player1 { house(House.DIS); amber(1); hand("gleeful-mayhem", "troll"); deck(*filler) }
            player2 { inPlay("shadow-self"); deck(*filler) }
        }
        val offered = s.picks("shadow-self")
        s.play("gleeful-mayhem")
        assertThat(offered.flatten()).containsExactly("shadow-self")
        assertThat(s.p2.creature("shadow-self").damage).isEqualTo(5)
    }

    @Test
    fun `gleeful mayhem hits one creature for each house`() {
        val s = scenario {
            player1 { house(House.DIS); hand("gleeful-mayhem"); inPlay("troll"); deck(*filler) }
            player2 { inPlay("shadow-self"); deck(*filler) }
        }
        val offered = s.picks("troll", "shadow-self")
        s.play("gleeful-mayhem")
        assertThat(offered.map { it.toSet() }).containsExactlyInAnyOrder(setOf("troll"), setOf("shadow-self"))
        assertThat(s.p1.creature("troll").damage).isEqualTo(5)
        assertThat(s.p2.creature("shadow-self").damage).isEqualTo(5)
    }

    @Test
    fun `gleeful mayhem chooses among several creatures of one house`() {
        val s = scenario {
            player1 { house(House.DIS); hand("gleeful-mayhem"); inPlay("troll"); deck(*filler) }
            player2 { inPlay("bumpsy"); deck(*filler) }
        }
        val offered = s.picks("troll")
        s.play("gleeful-mayhem")
        assertThat(offered.single()).containsExactlyInAnyOrder("troll", "bumpsy")
        assertThat(s.p1.creature("troll").damage).isEqualTo(5)
        assertThat(s.p2.creature("bumpsy").damage).isEqualTo(0)
    }

    // ---- dendrix
    @Test
    fun `dendrix makes the opponent discard a random card on a fight`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("dendrix"); deck(*filler) }
            player2 { hand("mind-barb"); inPlay("dust-imp"); deck(*filler) }
        }
        s.fight("dendrix", "dust-imp")
        assertThat(s.p2.hand).isEmpty()
        assertThat(s.p2.discard).contains("mind-barb")
    }

    // ---- daughter
    private fun daughter(chains: Int = 0) = scenario {
        player1 { house(House.LOGOS); amber(4); chains(chains); inPlay("daughter"); inPlay("troll"); deck(*filler) }
        player2 { inPlay("umbra"); inPlay("nexus"); deck(*filler) }
    }

    @Test
    fun `daughter refills the hand to 7`() {
        val s = daughter()
        s.endTurn()
        assertThat(s.p1.hand).hasSize(7)
    }

    @Test
    fun `daughter with 1 chain refills to 6`() {
        val s = daughter(chains = 1)
        s.endTurn()
        assertThat(s.p1.hand).hasSize(6)
    }

    @Test
    fun `daughter with 7 chains refills to 5`() {
        val s = daughter(chains = 7)
        s.endTurn()
        assertThat(s.p1.hand).hasSize(5)
    }
}
