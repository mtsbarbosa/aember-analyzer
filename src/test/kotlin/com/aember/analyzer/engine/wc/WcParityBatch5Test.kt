package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/**
 * keyteki specs of 03-WC, parity batch 5: Information Exchange, Rhetor Gallim, Armsmaster Molina, Titan Guardian,
 * Berserker Slam, Thero Centurion, Senator Shrix and Hapsis. "May" choices are scripted through `confirmChooser`.
 * BLOCKED: Tachyon Manifold cases (later set), Hapsis with Garcia's Blaster (the blaster's mode prompt) and the
 * Information Exchange / Rhetor Gallim cases that make the opponent forge on the owner's own turn.
 */
class WcParityBatch5Test {
    private fun PlayerState.creature(id: String) = creatures.single { it.cardId == id }
    private val filler = List(10) { "dust-pixie" }.toTypedArray()
    private fun Scenario.confirms(vararg answers: Boolean) {
        val left = answers.toMutableList()
        game.confirmChooser = { _, _ -> left.removeFirstOrNull() }
    }
    private fun Scenario.pick(vararg ids: String) {
        val left = ids.toMutableList()
        game.creaturePicker = { _, _, options: List<InPlayCard> -> val want = left.removeFirstOrNull(); options.firstOrNull { it.cardId == want } }
    }

    // ---- information-exchange
    private fun exchange(oppHand: Array<String> = arrayOf("urchin")) = scenario {
        player1 { house(House.LOGOS); amber(2); hand("information-exchange"); deck(*filler) }
        player2 { amber(3); hand(*oppHand); deck(*filler) }
    }

    @Test
    fun `information exchange steals 1`() {
        val s = exchange()
        s.play("information-exchange")
        assertThat(s.p1.amber).isEqualTo(3)
        assertThat(s.p2.amber).isEqualTo(2)
    }

    @Test
    fun `information exchange steals 2 after the opponent stole on their turn`() {
        val s = exchange()
        s.p1.hand.add("information-exchange")
        s.endTurn()
        s.p1.amber = 4
        s.p2.amber = 4
        s.chooseHouse(House.SHADOWS)
        s.play("urchin")
        s.endTurn()
        s.chooseHouse(House.LOGOS)
        s.play("information-exchange")
        assertThat(s.p1.amber).isEqualTo(5)
        assertThat(s.p2.amber).isEqualTo(3)
    }

    @Test
    fun `information exchange steals 1 when the opponent stole nothing`() {
        val s = exchange()
        s.endTurn()
        s.p1.amber = 3
        s.p2.amber = 3
        s.chooseHouse(House.SHADOWS)
        s.endTurn()
        s.chooseHouse(House.LOGOS)
        s.play("information-exchange")
        assertThat(s.p1.amber).isEqualTo(4)
        assertThat(s.p2.amber).isEqualTo(2)
    }

    @Test
    fun `information exchange counts a steal by sci officer qincan on their turn`() {
        val s = exchange(arrayOf("urchin", "sci-officer-qincan"))
        s.endTurn()
        s.chooseHouse(House.STAR_ALLIANCE)
        s.play("sci-officer-qincan")
        s.endTurn()
        s.chooseHouse(House.LOGOS)
        assertThat(s.p2.amber).isEqualTo(4)
        assertThat(s.p1.amber).isEqualTo(1)
        s.play("information-exchange")
        assertThat(s.p1.amber).isEqualTo(2)
        assertThat(s.p2.amber).isEqualTo(3)
    }

    // ---- rhetor-gallim
    private fun gallim(inPlayGallim: Boolean) = scenario {
        player1 {
            house(House.SAURIAN); amber(0)
            if (inPlayGallim) inPlay("rhetor-gallim") else { hand("rhetor-gallim"); inPlay("senator-shrix") }
            deck(*filler)
        }
        player2 { amber(6); inPlay("dust-pixie"); hand("remote-access"); deck(*filler) }
    }

    @Test
    fun `rhetor gallim played stops a key being forged`() {
        val s = gallim(false)
        s.play("rhetor-gallim")
        s.endTurn()
        assertThat(s.p2.keys).isEqualTo(0)
        assertThat(s.p2.amber).isEqualTo(6)
    }

    @Test
    fun `rhetor gallim reaping is optional`() {
        val s = gallim(true)
        s.confirms(false)
        s.reap("rhetor-gallim")
        assertThat(s.p1.creature("rhetor-gallim").capturedAmber).isEqualTo(0)
        s.endTurn()
        assertThat(s.p2.keys).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(0)
    }

    @Test
    fun `rhetor gallim exalted on reap stops a key being forged`() {
        val s = gallim(true)
        s.confirms(true)
        s.reap("rhetor-gallim")
        assertThat(s.p1.amber).isEqualTo(1)
        s.endTurn()
        assertThat(s.p2.keys).isEqualTo(0)
        assertThat(s.p2.amber).isEqualTo(6)
    }

    // ---- armsmaster-molina
    @Test
    fun `molina gives its neighbors hazardous 3`() {
        val s = scenario {
            player1 { house(House.SHADOWS); inPlay("umbra"); deck(*filler) }
            player2 { inPlay("dust-pixie"); inPlay("armsmaster-molina"); inPlay("po-s-pixies"); deck(*filler) }
        }
        s.endTurn()
        assertThat(s.p2.creature("dust-pixie").keywords["hazardous"]).isEqualTo(3)
        assertThat(s.p2.creature("po-s-pixies").keywords["hazardous"]).isEqualTo(3)
    }

    // ---- titan-guardian
    private fun titan(flank: Boolean) = scenario {
        player1 {
            house(House.LOGOS); hand("dextre")
            if (flank) { inPlay("eyegor"); inPlay("doc-bookton"); inPlay("titan-guardian") } else { inPlay("eyegor"); inPlay("titan-guardian"); inPlay("doc-bookton") }
            deck(*filler)
        }
        player2 { amber(1); hand("life-for-a-life"); inPlay("bad-penny"); deck(*filler) }
    }

    @Test
    fun `titan guardian draws two when destroyed off a flank`() {
        val s = titan(false)
        s.endTurn(); s.chooseHouse(House.SHADOWS)
        s.pick("bad-penny", "titan-guardian")
        val before = s.p1.hand.size
        s.play("life-for-a-life")
        assertThat(s.p1.hand.size).isEqualTo(before + 2)
        assertThat(s.p1.discard).contains("titan-guardian")
    }

    @Test
    fun `titan guardian draws nothing when destroyed on a flank`() {
        val s = titan(true)
        s.endTurn(); s.chooseHouse(House.SHADOWS)
        s.pick("bad-penny", "titan-guardian")
        val before = s.p1.hand.size
        s.play("life-for-a-life")
        assertThat(s.p1.hand.size).isEqualTo(before)
        assertThat(s.p1.discard).contains("titan-guardian")
    }

    // ---- berserker-slam
    private fun slam() = scenario {
        player1 { house(House.BROBNAR); amber(4); hand("berserker-slam"); inPlay("forgemaster-og"); inPlay("bingle-bangbang"); inPlay("troll"); deck(*filler) }
        player2 { amber(4); inPlay("nexus"); inPlay("urchin"); inPlay("dodger"); deck(*filler) }
    }

    @Test
    fun `berserker slam can only target flank creatures`() {
        val s = slam()
        val offered = mutableListOf<String>()
        s.game.creaturePicker = { _, _, options -> offered += options.map { it.cardId }; null }
        s.play("berserker-slam")
        assertThat(offered).containsExactlyInAnyOrder("forgemaster-og", "troll", "nexus", "dodger")
    }

    @Test
    fun `berserker slam destroying an own flank creature costs its controller 1`() {
        val s = slam()
        s.pick("forgemaster-og")
        s.play("berserker-slam")
        assertThat(s.p1.discard).contains("forgemaster-og")
        assertThat(s.p1.amber).isEqualTo(4)
        assertThat(s.p2.amber).isEqualTo(4)
    }

    @Test
    fun `berserker slam destroying an enemy flank creature costs its controller 1`() {
        val s = slam()
        s.pick("nexus")
        s.play("berserker-slam")
        assertThat(s.p2.discard).contains("nexus")
        assertThat(s.p1.amber).isEqualTo(5)
        assertThat(s.p2.amber).isEqualTo(3)
    }

    @Test
    fun `berserker slam that does not destroy costs no amber`() {
        val own = slam()
        own.pick("troll")
        own.play("berserker-slam")
        assertThat(own.p1.amber).isEqualTo(5)
        assertThat(own.p2.amber).isEqualTo(4)
        assertThat(own.p1.creature("troll").damage).isEqualTo(4)
        val enemy = slam()
        enemy.pick("dodger")
        enemy.play("berserker-slam")
        assertThat(enemy.p1.amber).isEqualTo(5)
        assertThat(enemy.p2.amber).isEqualTo(4)
        assertThat(enemy.p2.creature("dodger").damage).isEqualTo(4)
    }

    // ---- thero-centurion
    @Test
    fun `thero centurion captures 1 when played and when it fights`() {
        val played = scenario {
            player1 { house(House.SAURIAN); inPlay("questor-jarta"); hand("thero-centurion"); deck(*filler) }
            player2 { amber(3); inPlay("groke"); inPlay("grovekeeper"); deck(*filler) }
        }
        played.play("thero-centurion")
        assertThat(played.p2.amber).isEqualTo(2)
        assertThat(played.p1.creature("thero-centurion").capturedAmber).isEqualTo(1)
        val fought = scenario {
            player1 { house(House.SAURIAN); inPlay("questor-jarta"); inPlay("thero-centurion"); deck(*filler) }
            player2 { amber(3); inPlay("groke"); inPlay("grovekeeper"); deck(*filler) }
        }
        fought.fight("thero-centurion", "grovekeeper")
        assertThat(fought.p2.amber).isEqualTo(2)
        assertThat(fought.p1.creature("thero-centurion").capturedAmber).isEqualTo(1)
    }

    // ---- senator-shrix
    private fun shrix() = scenario {
        player1 { house(House.SAURIAN); amber(5); hand("senator-shrix"); deck(*filler) }
        player2 { amber(4); inPlay("troll"); deck(*filler) }
    }

    @Test
    fun `senator shrix may be exalted when played`() {
        val yes = shrix()
        yes.confirms(true)
        yes.play("senator-shrix")
        assertThat(yes.p1.creature("senator-shrix").capturedAmber).isEqualTo(1)
        val no = shrix()
        no.confirms(false)
        no.play("senator-shrix")
        assertThat(no.p1.creature("senator-shrix").capturedAmber).isEqualTo(0)
    }

    @Test
    fun `senator shrix may be exalted again when it reaps`() {
        val exalt = shrix()
        exalt.confirms(true, true)
        exalt.play("senator-shrix")
        exalt.endTurn(); exalt.p1.amber = 4; exalt.chooseHouse(House.BROBNAR); exalt.endTurn(); exalt.chooseHouse(House.SAURIAN)
        exalt.reap("senator-shrix")
        assertThat(exalt.p1.creature("senator-shrix").capturedAmber).isEqualTo(2)
        val skip = shrix()
        skip.confirms(true, false)
        skip.play("senator-shrix")
        skip.endTurn(); skip.p1.amber = 4; skip.chooseHouse(House.BROBNAR); skip.endTurn(); skip.chooseHouse(House.SAURIAN)
        skip.reap("senator-shrix")
        assertThat(skip.p1.creature("senator-shrix").capturedAmber).isEqualTo(1)
    }

    @Test
    fun `senator shrix amber pays for the next key`() {
        val s = shrix()
        s.confirms(true)
        s.play("senator-shrix")
        s.endTurn(); s.chooseHouse(House.BROBNAR); s.endTurn()
        assertThat(s.p1.keys).isEqualTo(1)
        assertThat(s.p1.creature("senator-shrix").capturedAmber).isEqualTo(0)
    }

    // ---- hapsis (the keyteki spec uses cards of a later set, so Murmook (power 3) stands in for Chronus and Hapsis is not
    // registered as verified)
    private fun hapsis() = scenario {
        player1 { house(House.LOGOS); inPlay("hapsis"); hand("armageddon-cloak"); deck(*filler) }
        player2 { inPlay("murmook"); inPlay("harbinger-of-doom"); inPlay("zenzizenzizenzic"); deck(*filler) }
    }

    @Test
    fun `hapsis attacking and destroying a creature draws and wards`() {
        val s = hapsis()
        val hand = s.p1.hand.size
        s.fight("hapsis", "murmook")
        assertThat(s.p2.discard).contains("murmook")
        assertThat(s.p1.creature("hapsis").damage).isEqualTo(3)
        assertThat(s.p1.hand.size).isEqualTo(hand + 1)
        assertThat(s.p1.creature("hapsis").ward).isTrue()
    }

    @Test
    fun `hapsis attacked by a creature that dies draws and wards`() {
        val s = hapsis()
        s.endTurn(); s.chooseHouse(House.LOGOS)
        val hand = s.p1.hand.size
        s.fight("murmook", "hapsis")
        assertThat(s.p2.discard).contains("murmook")
        assertThat(s.p1.creature("hapsis").ward).isTrue()
        assertThat(s.p1.hand.size).isEqualTo(hand + 1)
    }

    @Test
    fun `hapsis does not draw when it does not kill`() {
        val s = hapsis()
        val hand = s.p1.hand.size
        s.fight("hapsis", "zenzizenzizenzic")
        assertThat(s.p2.creature("zenzizenzizenzic").damage).isEqualTo(3)
        assertThat(s.p1.creature("hapsis").damage).isEqualTo(4)
        assertThat(s.p1.hand.size).isEqualTo(hand)
        assertThat(s.p1.creature("hapsis").ward).isFalse()
    }

    @Test
    fun `hapsis does not draw when a ward stops the kill`() {
        val s = hapsis()
        s.p2.creature("murmook").ward = true
        val hand = s.p1.hand.size
        s.fight("hapsis", "murmook")
        assertThat(s.p2.creature("murmook").damage).isEqualTo(0)
        assertThat(s.p1.creature("hapsis").damage).isEqualTo(3)
        assertThat(s.p1.hand.size).isEqualTo(hand)
        assertThat(s.p1.creature("hapsis").ward).isFalse()
    }

    @Test
    fun `hapsis dies fighting harbinger of doom`() {
        val s = hapsis()
        val hand = s.p1.hand.size
        s.fight("hapsis", "harbinger-of-doom")
        assertThat(s.p2.discard).contains("harbinger-of-doom")
        assertThat(s.p1.discard).contains("hapsis")
        assertThat(s.p1.hand.size).isEqualTo(hand)
    }
}
