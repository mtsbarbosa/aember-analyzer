package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/**
 * keyteki specs of 03-WC, parity batch 11: Cloaking Dongle, Centurion Stenopius, Bramble Lynx, Whisper, Unsuspecting
 * Prey, Universal Translator, Tribune Pompitus and Stunner. The choice of the use in Universal Translator ("Reap with
 * this creature") is not scripted: ours takes the creature's best use.
 */
class WcParityBatch11Test {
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

    // ---- cloaking-dongle
    @Test
    fun `cloaking dongle gives its creature and the neighbors elusive`() {
        val s = scenario {
            player1 { house(House.STAR_ALLIANCE); hand("cloaking-dongle"); inPlay("bad-penny"); inPlay("umbra"); inPlay("redlock"); inPlay("yantzee-gang"); deck(*filler) }
            player2 { inPlay("snufflegator"); inPlay("halacor"); deck(*filler) }
        }
        s.play("cloaking-dongle", target = s.p1.creature("umbra").instanceId)
        fun elusive(id: String) = s.p1.creature(id).keywords["elusive"] ?: 0
        assertThat(elusive("bad-penny")).isEqualTo(1)
        assertThat(elusive("umbra")).isEqualTo(1)
        assertThat(elusive("redlock")).isEqualTo(1)
        assertThat(elusive("yantzee-gang")).isEqualTo(0)
    }

    // ---- centurion-stenopius
    private fun centurion(inPlay: Boolean) = scenario {
        player1 {
            house(House.SAURIAN); inPlay("questor-jarta"); deck(*filler)
            if (inPlay) inPlay("centurion-stenopius") else hand("centurion-stenopius")
        }
        player2 { amber(3); inPlay("groke"); inPlay("grovekeeper"); deck(*filler) }
    }

    @Test
    fun `centurion stenopius gets no power when it is not exalted on play`() {
        val s = centurion(false)
        s.confirms(false)
        s.play("centurion-stenopius")
        assertThat(s.p1.creature("centurion-stenopius").capturedAmber).isEqualTo(0)
        assertThat(s.p1.creature("centurion-stenopius").power).isEqualTo(3)
    }

    @Test
    fun `centurion stenopius gets 3 power per exalt on play`() {
        val s = centurion(false)
        s.confirms(true)
        s.play("centurion-stenopius")
        assertThat(s.p1.creature("centurion-stenopius").capturedAmber).isEqualTo(1)
        assertThat(s.p1.creature("centurion-stenopius").power).isEqualTo(6)
    }

    @Test
    fun `centurion stenopius declines the exalt on reap`() {
        val s = centurion(true)
        s.confirms(false)
        s.reap("centurion-stenopius")
        assertThat(s.p1.creature("centurion-stenopius").capturedAmber).isEqualTo(0)
    }

    @Test
    fun `centurion stenopius exalts again on reap`() {
        val s = centurion(true)
        s.p1.creature("centurion-stenopius").capturedAmber = 1
        s.confirms(true)
        s.reap("centurion-stenopius")
        assertThat(s.p1.creature("centurion-stenopius").capturedAmber).isEqualTo(2)
        assertThat(s.p1.creature("centurion-stenopius").power).isEqualTo(9)
    }

    @Test
    fun `centurion stenopius declines the exalt on fight`() {
        val s = centurion(true)
        s.confirms(false)
        s.fight("centurion-stenopius", "grovekeeper")
        assertThat(s.p1.creature("centurion-stenopius").capturedAmber).isEqualTo(0)
    }

    @Test
    fun `centurion stenopius exalts again on fight`() {
        val s = centurion(true)
        s.p1.creature("centurion-stenopius").capturedAmber = 2
        s.confirms(true)
        s.fight("centurion-stenopius", "grovekeeper")
        assertThat(s.p1.creature("centurion-stenopius").capturedAmber).isEqualTo(3)
        assertThat(s.p1.creature("centurion-stenopius").power).isEqualTo(12)
    }

    // ---- bramble-lynx
    private fun lynx() = scenario {
        player1 { house(House.UNTAMED); inPlay("flaxia"); hand("bramble-lynx"); deck(*filler) }
        player2 { inPlay("troll"); deck(*filler) }
    }

    @Test
    fun `bramble lynx enters exhausted when no creature reaped this turn`() {
        val s = lynx()
        s.play("bramble-lynx")
        assertThat(s.p1.creature("bramble-lynx").exhausted).isTrue()
    }

    @Test
    fun `bramble lynx enters ready after a creature reaps`() {
        val s = lynx()
        s.reap("flaxia")
        s.play("bramble-lynx")
        assertThat(s.p1.creature("bramble-lynx").exhausted).isFalse()
    }

    @Test
    fun `bramble lynx remembers a reap for one turn only`() {
        val s = lynx()
        s.reap("flaxia")
        s.endTurn(); s.chooseHouse(House.BROBNAR)
        s.reap("troll")
        s.endTurn(); s.chooseHouse(House.UNTAMED)
        s.play("bramble-lynx")
        assertThat(s.p1.creature("bramble-lynx").exhausted).isTrue()
    }

    // ---- whisper
    private fun whisper(amber: Int) = scenario {
        player1 { house(House.SHADOWS); amber(amber); inPlay("whisper"); inPlay("lamindra"); deck(*filler) }
        player2 { inPlay("bulwark"); deck(*filler) }
    }

    @Test
    fun `whisper destroys nothing when there is no amber to lose`() {
        val s = whisper(0)
        val offered = s.picks("bulwark")
        s.useAbility("whisper", "Lose 1A. If you do, destroy a creature")
        assertThat(offered).isEmpty()
        assertThat(s.p2.creatures.map { it.cardId }).containsExactly("bulwark")
    }

    @Test
    fun `whisper loses 1 and destroys any creature`() {
        val s = whisper(1)
        val offered = s.picks("bulwark")
        s.useAbility("whisper", "Lose 1A. If you do, destroy a creature")
        assertThat(s.p1.amber).isEqualTo(0)
        assertThat(offered.single()).containsExactlyInAnyOrder("whisper", "lamindra", "bulwark")
        assertThat(s.p2.discard).contains("bulwark")
        assertThat(s.p1.creatures.map { it.cardId }).containsExactlyInAnyOrder("whisper", "lamindra")
    }

    // ---- unsuspecting-prey
    private fun prey() = scenario {
        player1 { house(House.UNTAMED); inPlay("snufflegator"); hand("unsuspecting-prey"); deck(*filler) }
        player2 { inPlay("dust-imp"); inPlay("snudge"); inPlay("spyyyder"); deck(*filler) }
    }

    @Test
    fun `unsuspecting prey can choose no creature`() {
        val s = prey()
        val offered = mutableListOf<List<String>>()
        s.game.cardChooser = { _, options -> offered += options; emptyList() }
        s.play("unsuspecting-prey")
        assertThat(offered.single()).containsExactly("snufflegator", "dust-imp", "snudge", "spyyyder")
        assertThat((s.p1.creatures + s.p2.creatures).sumOf { it.damage }).isEqualTo(0)
    }

    @Test
    fun `unsuspecting prey deals 2 damage to up to 3 creatures of either side`() {
        val s = prey()
        s.game.cardChooser = { _, _ -> listOf(1, 2, 0) }
        s.play("unsuspecting-prey")
        assertThat(s.p2.discard).contains("dust-imp")
        assertThat(s.p2.creature("snudge").damage).isEqualTo(2)
        assertThat(s.p1.creature("snufflegator").damage).isEqualTo(2)
        assertThat(s.p2.creature("spyyyder").damage).isEqualTo(0)
    }

    @Test
    fun `unsuspecting prey offers only undamaged creatures`() {
        val s = prey()
        s.p2.creature("dust-imp").damage = 1
        s.p2.creature("snudge").damage = 1
        s.p1.creature("snufflegator").damage = 1
        val offered = mutableListOf<List<String>>()
        s.game.cardChooser = { _, options -> offered += options; emptyList() }
        s.play("unsuspecting-prey")
        assertThat(offered.single()).containsExactly("spyyyder")
    }

    // ---- universal-translator
    private fun translator() = scenario {
        player1 { house(House.STAR_ALLIANCE); inPlay("lieutenant-khrkhar"); inPlay("mother"); inPlay("tactical-officer-moon"); hand("universal-translator"); deck(*filler) }
        player2 { inPlay("nexus"); inPlay("bulwark"); inPlay("sequis"); deck(*filler) }
    }.also { it.play("universal-translator", target = it.p1.creature("lieutenant-khrkhar").instanceId) }

    @Test
    fun `universal translator uses a non star alliance creature on reap`() {
        val s = translator()
        val offered = s.picks("mother")
        s.reap("lieutenant-khrkhar")
        assertThat(offered.single()).containsExactly("mother")
        assertThat(s.p1.creature("mother").exhausted).isTrue()
    }

    @Test
    fun `universal translator uses a non star alliance creature on fight`() {
        val s = translator()
        val offered = s.picks("mother")
        s.fight("lieutenant-khrkhar", "nexus")
        assertThat(offered.single()).containsExactly("mother")
        assertThat(s.p1.creature("mother").exhausted).isTrue()
    }

    // ---- tribune-pompitus
    private fun tribune() = scenario {
        player1 { house(House.SAURIAN); inPlay("tribune-pompitus"); inPlay("questor-jarta"); inPlay("senator-shrix"); deck(*filler) }
        player2 { inPlay("troll"); inPlay("krump"); deck(*filler) }
    }

    @Test
    fun `tribune pompitus gives friendly creatures 2 power per amber on them`() {
        val s = tribune()
        assertThat(s.p1.creatures.map { it.power }).containsExactly(4, 3, 4)
        assertThat(s.p2.creatures.map { it.power }).containsExactly(8, 6)
        s.p1.creature("tribune-pompitus").capturedAmber = 1
        s.p1.creature("questor-jarta").capturedAmber = 2
        s.p1.creature("senator-shrix").capturedAmber = 3
        s.p2.creature("troll").capturedAmber = 4
        s.confirms(false)
        s.reap("tribune-pompitus")
        assertThat(s.p1.creatures.map { it.power }).containsExactly(6, 7, 10)
        assertThat(s.p2.creatures.map { it.power }).containsExactly(8, 6)
    }

    @Test
    fun `tribune pompitus can decline to exalt before a fight`() {
        val s = tribune()
        s.confirms(false)
        s.fight("tribune-pompitus", "krump")
        assertThat(s.p1.discard).contains("tribune-pompitus")
        assertThat(s.p2.creature("krump").damage).isEqualTo(4)
    }

    @Test
    fun `tribune pompitus exalts before a fight and survives on its extra power`() {
        val s = tribune()
        s.confirms(true)
        s.fight("tribune-pompitus", "krump")
        val tribune = s.p1.creature("tribune-pompitus")
        assertThat(tribune.power).isEqualTo(6)
        assertThat(tribune.damage).isEqualTo(4)
        assertThat(s.p2.discard).contains("krump")
    }

    // ---- stunner
    private fun stunner() = scenario {
        player1 { house(House.STAR_ALLIANCE); inPlay("lieutenant-khrkhar"); hand("stunner"); deck(*filler) }
        player2 { inPlay("commander-remiel"); inPlay("bulwark"); inPlay("sequis"); deck(*filler) }
    }.also { it.play("stunner", target = it.p1.creature("lieutenant-khrkhar").instanceId) }

    @Test
    fun `stunner stuns the chosen creature on reap`() {
        val s = stunner()
        val offered = s.picks("sequis")
        s.reap("lieutenant-khrkhar")
        assertThat(offered.single()).containsExactlyInAnyOrder("lieutenant-khrkhar", "commander-remiel", "bulwark", "sequis")
        assertThat(s.p2.creature("sequis").stun).isTrue()
        assertThat(s.p2.creature("commander-remiel").stun).isFalse()
        assertThat(s.p2.creature("bulwark").stun).isFalse()
        assertThat(s.p1.creature("lieutenant-khrkhar").stun).isFalse()
    }

    @Test
    fun `stunner stun is optional`() {
        val s = stunner()
        s.confirms(false)
        s.reap("lieutenant-khrkhar")
        assertThat((s.p1.creatures + s.p2.creatures).none { it.stun }).isTrue()
    }

    @Test
    fun `stunner also stuns on a fight`() {
        val s = stunner()
        s.picks("bulwark")
        s.fight("lieutenant-khrkhar", "sequis")
        assertThat(s.p2.creature("bulwark").stun).isTrue()
    }
}
