package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/**
 * keyteki specs of 03-WC, parity batch 8: Questor Jarta, Chant of Hubris, A Vinda, J Vinda, Xenotraining, Quadracorder,
 * Orator Hissaro, Nurse Soto and Molephin. BLOCKED: Quadracorder's Auto-Legionary case (the copy's house).
 */
class WcParityBatch8Test {
    private fun PlayerState.creature(id: String) = creatures.single { it.cardId == id }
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

    private fun Scenario.confirms(vararg answers: Boolean) {
        val left = answers.toMutableList()
        game.confirmChooser = { _, _ -> left.removeFirstOrNull() }
    }

    // ---- questor-jarta
    private fun jarta() = scenario {
        player1 { house(House.SAURIAN); inPlay("questor-jarta"); deck(*filler) }
        player2 { inPlay("lamindra"); deck(*filler) }
    }

    @Test
    fun `questor jarta exalts itself and gains 1`() {
        val s = jarta()
        s.confirms(true)
        s.reap("questor-jarta")
        assertThat(s.p1.creature("questor-jarta").capturedAmber).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(2)
    }

    @Test
    fun `questor jarta gains nothing when it is not exalted`() {
        val s = jarta()
        s.confirms(false)
        s.reap("questor-jarta")
        assertThat(s.p1.creature("questor-jarta").capturedAmber).isEqualTo(0)
        assertThat(s.p1.amber).isEqualTo(1)
    }

    // ---- chant-of-hubris
    private fun chant(vararg enemies: String) = scenario {
        player1 { house(House.SAURIAN); amber(1); inPlay("archimedes"); if (enemies.isNotEmpty()) inPlay("dextre"); hand("chant-of-hubris"); deck(*filler) }
        player2 { amber(4); enemies.forEach { inPlay(it) }; deck(*filler) }
    }

    @Test
    fun `chant of hubris does nothing with only one creature in play`() {
        val s = chant()
        s.p1.creature("archimedes").capturedAmber = 9
        val offered = s.picks()
        s.play("chant-of-hubris")
        assertThat(offered).isEmpty()
        assertThat(s.p1.creature("archimedes").capturedAmber).isEqualTo(9)
    }

    private fun chantBoard() = chant("gub", "shooler").also {
        it.p1.creature("archimedes").capturedAmber = 9
        it.p2.creature("shooler").capturedAmber = 1
    }

    @Test
    fun `chant of hubris moves amber from a friendly to a friendly creature`() {
        val s = chantBoard()
        val offered = s.picks("archimedes", "dextre")
        s.play("chant-of-hubris")
        assertThat(s.p1.amber).isEqualTo(2)
        assertThat(offered[0]).containsExactlyInAnyOrder("archimedes", "dextre", "gub", "shooler")
        assertThat(offered[1]).containsExactlyInAnyOrder("dextre", "gub", "shooler")
        assertThat(s.p1.creature("archimedes").capturedAmber).isEqualTo(8)
        assertThat(s.p1.creature("dextre").capturedAmber).isEqualTo(1)
    }

    @Test
    fun `chant of hubris moves amber from a friendly to an enemy creature`() {
        val s = chantBoard()
        s.picks("archimedes", "shooler")
        s.play("chant-of-hubris")
        assertThat(s.p1.creature("archimedes").capturedAmber).isEqualTo(8)
        assertThat(s.p2.creature("shooler").capturedAmber).isEqualTo(2)
    }

    @Test
    fun `chant of hubris moves amber from an enemy to a friendly creature`() {
        val s = chantBoard()
        val offered = s.picks("shooler", "archimedes")
        s.play("chant-of-hubris")
        assertThat(offered[1]).containsExactlyInAnyOrder("archimedes", "dextre", "gub")
        assertThat(s.p1.creature("archimedes").capturedAmber).isEqualTo(10)
        assertThat(s.p2.creature("shooler").capturedAmber).isEqualTo(0)
    }

    @Test
    fun `chant of hubris moves amber from an enemy to an enemy creature`() {
        val s = chantBoard()
        s.picks("shooler", "gub")
        s.play("chant-of-hubris")
        assertThat(s.p2.creature("gub").capturedAmber).isEqualTo(1)
        assertThat(s.p2.creature("shooler").capturedAmber).isEqualTo(0)
    }

    @Test
    fun `chant of hubris with an empty creature moves nothing`() {
        val s = chantBoard()
        s.picks("dextre")
        s.play("chant-of-hubris")
        assertThat(s.p1.creature("dextre").capturedAmber).isEqualTo(0)
        assertThat(s.p1.creature("archimedes").capturedAmber).isEqualTo(9)
    }

    // ---- a-vinda / j-vinda
    private fun vinda(id: String, amber: Int = 0) = scenario {
        player1 { house(House.SHADOWS); amber(amber); inPlay(id); inPlay("mooncurser"); inPlay("tantadlin"); hand(*Array(6) { "knoxx" }); deck(*filler) }
        player2 { amber(if (amber > 0) 2 else 0); inPlay("lamindra"); inPlay("krump"); hand("troll", "groggins", "groggins", "groggins", "groggins", "groggins"); deck(*filler) }
    }

    @Test
    fun `a vinda destroys a 1 power friendly creature and the opponent discards`() {
        val s = vinda("a-vinda")
        val offered = s.picks("mooncurser")
        s.reap("a-vinda")
        assertThat(offered[0]).containsExactlyInAnyOrder("a-vinda", "mooncurser", "tantadlin", "lamindra", "krump")
        assertThat(s.p1.discard).contains("mooncurser")
        assertThat(s.p1.hand).hasSize(6)
        assertThat(s.p2.hand).hasSize(5)
    }

    @Test
    fun `a vinda destroying an enemy creature makes the opponent discard`() {
        val s = vinda("a-vinda")
        s.p2.creature("krump").damage = 5
        s.picks("krump")
        s.reap("a-vinda")
        assertThat(s.p2.discard).contains("krump")
        assertThat(s.p2.hand).hasSize(5)
    }

    @Test
    fun `a vinda that only damages makes nobody discard`() {
        val s = vinda("a-vinda")
        s.picks("a-vinda")
        s.reap("a-vinda")
        assertThat(s.p1.creature("a-vinda").damage).isEqualTo(1)
        assertThat(s.p2.hand).hasSize(6)
    }

    @Test
    fun `j vinda destroying a friendly 1 power creature steals 1`() {
        val s = vinda("j-vinda", amber = 3)
        s.picks("mooncurser")
        s.reap("j-vinda")
        assertThat(s.p1.discard).contains("mooncurser")
        assertThat(s.p1.amber).isEqualTo(5)
        assertThat(s.p2.amber).isEqualTo(1)
    }

    @Test
    fun `j vinda destroying an enemy creature steals 1`() {
        val s = vinda("j-vinda", amber = 3)
        s.p2.creature("krump").damage = 5
        s.picks("krump")
        s.reap("j-vinda")
        assertThat(s.p1.amber).isEqualTo(5)
        assertThat(s.p2.amber).isEqualTo(1)
    }

    @Test
    fun `j vinda destroying an enemy creature steals nothing when the opponent has no amber`() {
        val s = vinda("j-vinda", amber = 3)
        s.p2.amber = 0
        s.p2.creature("krump").damage = 5
        s.picks("krump")
        s.reap("j-vinda")
        assertThat(s.p2.discard).contains("krump")
        assertThat(s.p1.amber).isEqualTo(4)
    }

    @Test
    fun `j vinda that only damages steals nothing`() {
        val s = vinda("j-vinda", amber = 3)
        s.picks("j-vinda")
        s.reap("j-vinda")
        assertThat(s.p1.creature("j-vinda").damage).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(4)
        assertThat(s.p2.amber).isEqualTo(2)
    }

    // ---- xenotraining
    private fun xeno(vararg extra: String) = scenario {
        player1 { house(House.STAR_ALLIANCE); amber(6); hand("xenotraining"); inPlay("lieutenant-khrkhar"); extra.forEach { inPlay(it) }; deck(*filler) }
        player2 { amber(6); hand("remote-access"); deck(*filler) }
    }

    @Test
    fun `xenotraining captures 1 per house represented`() {
        val one = xeno()
        one.picks("lieutenant-khrkhar")
        one.play("xenotraining")
        assertThat(one.p2.amber).isEqualTo(5)
        assertThat(one.p1.creature("lieutenant-khrkhar").capturedAmber).isEqualTo(1)
        val two = xeno("mother")
        two.picks("lieutenant-khrkhar", "mother")
        two.play("xenotraining")
        assertThat(two.p2.amber).isEqualTo(4)
        assertThat(two.p1.creature("mother").capturedAmber).isEqualTo(1)
        val three = xeno("mother", "rustgnawer")
        val offered = three.picks("lieutenant-khrkhar", "mother", "rustgnawer")
        three.play("xenotraining")
        assertThat(offered[0]).containsExactlyInAnyOrder("lieutenant-khrkhar", "mother", "rustgnawer")
        assertThat(three.p2.amber).isEqualTo(3)
        listOf("lieutenant-khrkhar", "mother", "rustgnawer").forEach { assertThat(three.p1.creature(it).capturedAmber).isEqualTo(1) }
    }

    @Test
    fun `xenotraining may capture everything onto one creature`() {
        val s = xeno("mother", "rustgnawer")
        s.picks("mother", "mother", "mother")
        s.play("xenotraining")
        assertThat(s.p2.amber).isEqualTo(3)
        assertThat(s.p1.creature("mother").capturedAmber).isEqualTo(3)
    }

    // ---- quadracorder
    private fun quad(vararg friends: String, enemyHost: Boolean = false, p2Amber: Int = 6) = scenario {
        player1 { house(House.STAR_ALLIANCE); hand("quadracorder"); inPlay("lieutenant-khrkhar"); friends.forEach { inPlay(it) }; deck(*filler) }
        player2 { amber(p2Amber); inPlay("bad-penny"); deck(*filler) }
    }.also {
        val host = if (enemyHost) "bad-penny" else "lieutenant-khrkhar"
        val id = it.game.players.flatMap { pl -> pl.creatures }.first { c -> c.cardId == host }.instanceId
        it.play("quadracorder", target = id)
    }

    @Test
    fun `quadracorder raises the opponent key cost by the houses among friendly creatures`() {
        for ((friends, amber) in listOf(emptyList<String>() to 6, listOf("mother") to 7, listOf("mother", "rustgnawer") to 8)) {
            val s = quad(*friends.toTypedArray(), p2Amber = amber)
            s.endTurn()
            assertThat(s.p2.keys).isEqualTo(0)
            assertThat(s.p2.amber).isEqualTo(amber)
        }
    }

    @Test
    fun `quadracorder on an enemy creature still taxes its opponent only`() {
        val s = quad("mother", "rustgnawer", enemyHost = true, p2Amber = 8)
        s.endTurn()
        assertThat(s.p2.keys).isEqualTo(0)
        assertThat(s.p2.amber).isEqualTo(8)
    }

    @Test
    fun `quadracorder on an enemy creature does not tax its own player`() {
        val s = quad("mother", "rustgnawer", enemyHost = true, p2Amber = 8)
        s.p1.amber = 6
        s.endTurn(); s.chooseHouse(House.SHADOWS); s.endTurn()
        assertThat(s.p1.keys).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(0)
        assertThat(s.p2.keys).isEqualTo(0)
    }

    // ---- orator-hissaro
    @Test
    fun `orator hissaro readies and exalts its neighbors who are Saurian until the end of the turn`() {
        val s = scenario {
            player1 { house(House.SAURIAN); inPlay("troll"); inPlay("flaxia"); hand("orator-hissaro"); deck(*filler) }
            player2 { inPlay("lamindra"); deck(*filler) }
        }
        s.p1.creature("troll").exhausted = true
        s.p1.creature("flaxia").exhausted = true
        s.play("orator-hissaro", flank = 1)
        assertThat(s.p1.creature("orator-hissaro").capturedAmber).isEqualTo(0)
        assertThat(s.p1.creature("troll").capturedAmber).isEqualTo(1)
        assertThat(s.p1.creature("flaxia").capturedAmber).isEqualTo(1)
        assertThat(s.p1.creature("troll").exhausted).isFalse()
        assertThat(s.p1.creature("flaxia").exhausted).isFalse()
        assertThat(s.p1.creature("orator-hissaro").exhausted).isTrue()
        assertThat(s.p1.creature("troll").house).isEqualTo(House.SAURIAN)
        assertThat(s.p1.creature("flaxia").house).isEqualTo(House.SAURIAN)
        s.endTurn()
        assertThat(s.p1.creature("troll").house).isEqualTo(House.BROBNAR)
        assertThat(s.p1.creature("flaxia").house).isNotEqualTo(House.SAURIAN)
    }

    // ---- nurse-soto
    private fun soto(inPlaySoto: Boolean) = scenario {
        player1 { house(House.SHADOWS); inPlay("nexus"); hand("urchin", "poison-wave"); deck(*filler) }
        player2 {
            amber(1)
            if (inPlaySoto) { inPlay("lieutenant-khrkhar"); inPlay("nurse-soto"); inPlay("medic-ingram") } else { hand("nurse-soto"); inPlay("lieutenant-khrkhar"); inPlay("medic-ingram") }
            deck(*filler)
        }
    }

    @Test
    fun `nurse soto heals its neighbors when it reaps`() {
        val s = soto(true)
        s.play("poison-wave")
        assertThat(s.p2.creature("lieutenant-khrkhar").damage).isEqualTo(2)
        assertThat(s.p2.creature("nurse-soto").damage).isEqualTo(2)
        s.endTurn(); s.chooseHouse(House.STAR_ALLIANCE)
        s.reap("nurse-soto")
        assertThat(s.p2.amber).isEqualTo(2)
        assertThat(s.p2.creature("medic-ingram").damage).isEqualTo(0)
        assertThat(s.p2.creature("lieutenant-khrkhar").damage).isEqualTo(0)
        assertThat(s.p2.creature("nurse-soto").damage).isEqualTo(2)
    }

    @Test
    fun `nurse soto heals its neighbors when it fights`() {
        val s = soto(true)
        s.play("poison-wave")
        s.endTurn(); s.chooseHouse(House.STAR_ALLIANCE)
        s.fight("nurse-soto", "nexus")
        assertThat(s.p2.amber).isEqualTo(1)
        assertThat(s.p2.creature("medic-ingram").damage).isEqualTo(0)
        assertThat(s.p2.creature("lieutenant-khrkhar").damage).isEqualTo(0)
    }

    @Test
    fun `nurse soto heals its neighbors when it is played`() {
        val s = soto(false)
        s.play("poison-wave")
        s.endTurn(); s.chooseHouse(House.STAR_ALLIANCE)
        s.play("nurse-soto")
        assertThat(s.p2.creature("medic-ingram").damage).isEqualTo(0)
        assertThat(s.p2.creature("nurse-soto").damage).isEqualTo(0)
        assertThat(s.p2.creature("lieutenant-khrkhar").damage).isEqualTo(2)
    }

    // ---- molephin
    private fun molephin() = scenario {
        player1 { house(House.SHADOWS); amber(5); inPlay("molephin"); artifact("spike-trap"); hand("ronnie-wristclocks"); deck(*filler) }
        player2 { amber(5); inPlay("bad-penny"); inPlay("tentacus"); inPlay("brain-eater"); hand("urchin", "swindle"); deck(*filler) }
    }

    @Test
    fun `molephin deals damage to the enemy board for each amber stolen`() {
        val s = molephin()
        s.endTurn(); s.chooseHouse(House.SHADOWS)
        s.play("urchin")
        assertThat(s.p1.amber).isEqualTo(4)
        assertThat(s.p2.amber).isEqualTo(6)
        assertThat(s.p2.hand).contains("bad-penny")
        assertThat(s.p2.discard).contains("urchin")
        assertThat(s.p2.creature("brain-eater").damage).isEqualTo(1)
        assertThat(s.p1.creature("molephin").damage).isEqualTo(0)
    }

    @Test
    fun `molephin deals nothing when its controller steals`() {
        val s = molephin()
        s.play("ronnie-wristclocks")
        assertThat(s.p1.amber).isEqualTo(6)
        assertThat(s.p2.amber).isEqualTo(4)
        assertThat(s.p2.creatures.map { it.cardId }).contains("bad-penny")
        assertThat(s.p2.creature("brain-eater").damage).isEqualTo(0)
    }

    @Test
    fun `molephin deals nothing when amber is paid and not stolen`() {
        val s = molephin()
        s.useAbility("spike-trap", "Omni")
        // Spike Trap hits every flank creature, Molephin included; Tentacus charged for the artifact use (paid, not stolen).
        assertThat(s.p2.hand).contains("bad-penny")
        assertThat(s.p1.discard).contains("molephin")
        assertThat(s.p2.creature("tentacus").damage).isEqualTo(0)
        assertThat(s.p2.creature("brain-eater").damage).isEqualTo(3)
        assertThat(s.p1.amber).isEqualTo(4)
        assertThat(s.p2.amber).isEqualTo(6)
    }

    @Test
    fun `molephin deals damage equal to the amount of amber stolen`() {
        val s = molephin()
        s.endTurn(); s.chooseHouse(House.SHADOWS)
        s.play("urchin")
        assertThat(s.p2.creature("brain-eater").damage).isEqualTo(1)
        s.endTurn(); s.chooseHouse(House.UNTAMED); s.endTurn()
        assertThat(s.p2.keys).isEqualTo(1)
        s.chooseHouse(House.SHADOWS)
        s.play("swindle")
        assertThat(s.p2.creature("brain-eater").damage).isEqualTo(4)
        assertThat(s.p2.creature("tentacus").damage).isEqualTo(4)
        assertThat(s.p1.creature("molephin").damage).isEqualTo(0)
    }
}
