package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/**
 * keyteki specs of 03-WC whose cards prompt for a choice. The choices are scripted through
 * `GameState.creaturePicker` / `confirmChooser`, which production leaves unset.
 */
class WcChoiceParityTest {
    private fun PlayerState.creature(id: String) = creatures.single { it.cardId == id }
    private fun Scenario.gone(p: PlayerState, id: String) = p.creatures.none { it.cardId == id }

    /** Answers the picks of one play in order (a card id of the options; the first match), and records the options. */
    private class Script(val picks: MutableList<String>, val confirms: MutableList<Boolean> = mutableListOf()) {
        val offered = mutableListOf<List<String>>()
    }

    private fun Scenario.script(picks: List<String>, confirms: List<Boolean> = emptyList()): Script {
        val s = Script(picks.toMutableList(), confirms.toMutableList())
        game.creaturePicker = { _, _, options: List<InPlayCard> ->
            s.offered += options.map { it.cardId }
            val want = s.picks.removeFirstOrNull()
            options.firstOrNull { it.cardId == want }
        }
        game.confirmChooser = { _, _ -> s.confirms.removeFirstOrNull() }
        return s
    }

    // quintrino-flux
    @Test
    fun `quintrino flux destroys the chosen pair and every creature with their powers`() {
        val s = scenario {
            player1 { house(House.STAR_ALLIANCE); hand("quintrino-flux"); inPlay("navigator-ali"); inPlay("nurse-soto"); inPlay("lieutenant-khrkhar") }
            player2 { inPlay("gamgee"); inPlay("silvertooth"); inPlay("yantzee-gang") }
        }
        val script = s.script(listOf("nurse-soto", "silvertooth"))
        s.play("quintrino-flux")
        assertThat(script.offered[0]).containsExactlyInAnyOrder("navigator-ali", "nurse-soto", "lieutenant-khrkhar")
        assertThat(script.offered[1]).containsExactlyInAnyOrder("gamgee", "silvertooth", "yantzee-gang")
        assertThat(s.p1.creatures.map { it.cardId }).containsExactly("lieutenant-khrkhar")
        assertThat(s.p2.creatures.map { it.cardId }).containsExactly("yantzee-gang")
    }

    @Test
    fun `quintrino flux works with a warded creature`() {
        val s = scenario {
            player1 { house(House.STAR_ALLIANCE); hand("quintrino-flux"); inPlay("thero-centurion"); inPlay("tricerian-legionary") }
            player2 { listOf("mogghunter", "ogopogo", "kaloch-stonefather", "cowfyne", "alaka").forEach { inPlay(it) } }
        }
        s.p1.creature("thero-centurion").ward = true
        s.script(listOf("thero-centurion", "alaka"))
        s.play("quintrino-flux")
        assertThat(s.p1.creature("thero-centurion").ward).isFalse()
        assertThat(s.p1.creatures.map { it.cardId }).containsExactlyInAnyOrder("thero-centurion", "tricerian-legionary")
        assertThat(s.p2.creatures.map { it.cardId }).containsExactly("cowfyne")
    }

    @Test
    fun `quintrino flux with the same power on both sides`() {
        val s = scenario {
            player1 { house(House.STAR_ALLIANCE); hand("quintrino-flux"); inPlay("thero-centurion"); inPlay("tricerian-legionary") }
            player2 { listOf("mogghunter", "ogopogo", "kaloch-stonefather", "cowfyne", "alaka").forEach { inPlay(it) } }
        }
        s.p1.creature("thero-centurion").ward = true
        s.script(listOf("thero-centurion", "mogghunter"))
        s.play("quintrino-flux")
        assertThat(s.p2.creatures.map { it.cardId }).containsExactlyInAnyOrder("cowfyne", "alaka")
        assertThat(s.p1.creatures).hasSize(2)
    }

    @Test
    fun `quintrino flux with creatures on one side or none`() {
        val friendly = scenario { player1 { house(House.STAR_ALLIANCE); hand("quintrino-flux"); inPlay("navigator-ali"); inPlay("nurse-soto") } }
        friendly.script(listOf("nurse-soto"))
        friendly.play("quintrino-flux")
        assertThat(friendly.p1.creatures).isEmpty()
        val enemy = scenario { player1 { house(House.STAR_ALLIANCE); hand("quintrino-flux") }; player2 { inPlay("gamgee"); inPlay("silvertooth"); inPlay("yantzee-gang") } }
        enemy.script(listOf("silvertooth"))
        enemy.play("quintrino-flux")
        assertThat(enemy.p2.creatures.map { it.cardId }).containsExactly("yantzee-gang")
        val none = scenario { player1 { house(House.STAR_ALLIANCE); hand("quintrino-flux") } }
        none.script(emptyList())
        none.play("quintrino-flux")
        assertThat(none.p1.hand).isEmpty()
    }

    // tribute
    private fun tribute(enemyAmber: Int = 12) = scenario {
        player1 { house(House.SAURIAN); amber(1); hand("tribute"); inPlay("shooler"); inPlay("gub"); inPlay("krump") }
        player2 { amber(enemyAmber); inPlay("tunk") }
    }

    @Test
    fun `tribute offers the most powerful friendly creatures and may decline to exalt`() {
        val s = tribute()
        val script = s.script(listOf("krump"), listOf(false))
        s.play("tribute")
        assertThat(script.offered[0]).containsExactlyInAnyOrder("gub", "krump")
        assertThat(s.p1.creature("krump").capturedAmber).isEqualTo(2)
        assertThat(s.p2.amber).isEqualTo(10)
    }

    @Test
    fun `tribute repeats once after exalting`() {
        val s = tribute()
        s.script(listOf("krump", "gub"), listOf(true))
        s.play("tribute")
        assertThat(s.p1.creature("krump").capturedAmber).isEqualTo(3)
        assertThat(s.p1.creature("gub").capturedAmber).isEqualTo(2)
        assertThat(s.p2.amber).isEqualTo(8)
    }

    @Test
    fun `tribute allows exalting even when no amber was captured`() {
        val s = tribute(enemyAmber = 0)
        s.script(listOf("krump", "gub"), listOf(true))
        s.play("tribute")
        assertThat(s.p1.creature("krump").capturedAmber).isEqualTo(1)
        assertThat(s.p1.creature("gub").capturedAmber).isEqualTo(0)
        assertThat(s.p2.amber).isEqualTo(0)
    }

    @Test
    fun `tribute can be played twice on the same creature`() {
        val s = tribute()
        s.script(listOf("krump", "krump", "krump", "krump"), listOf(true, true))
        s.play("tribute")
        assertThat(s.p1.creature("krump").capturedAmber).isEqualTo(5)
        assertThat(s.p2.amber).isEqualTo(8)
        s.p1.hand.add("tribute")
        s.play("tribute")
        assertThat(s.p1.creature("krump").capturedAmber).isEqualTo(10)
        assertThat(s.p2.amber).isEqualTo(4)
    }

    // zap
    private fun zap() = scenario {
        player1 { house(House.STAR_ALLIANCE); hand("zap"); inPlay("spyyyder") }
        player2 { inPlay("troll"); inPlay("snufflegator") }
    }

    @Test
    fun `zap deals a point per house in play, all on one creature`() {
        val s = zap()
        s.script(listOf("troll", "troll", "troll"))
        s.play("zap")
        assertThat(s.p2.creature("troll").damage).isEqualTo(3)
    }

    @Test
    fun `zap can spread its damage`() {
        val s = zap()
        s.script(listOf("troll", "spyyyder", "snufflegator"))
        s.play("zap")
        assertThat(s.p2.creature("troll").damage).isEqualTo(1)
        assertThat(s.p1.creature("spyyyder").damage).isEqualTo(1)
        assertThat(s.p2.creature("snufflegator").damage).isEqualTo(1)
    }

    @Test
    fun `zap may deal more damage than a creature has power`() {
        val s = zap()
        s.script(listOf("spyyyder", "spyyyder", "spyyyder"))
        s.play("zap")
        assertThat(s.gone(s.p1, "spyyyder")).isTrue()
        assertThat(s.p2.creature("troll").damage).isEqualTo(0)
    }

    // phalanx-strike
    private fun phalanx() = scenario {
        player1 { house(House.SAURIAN); hand("batdrone", "doc-bookton", "phalanx-strike", "twin-bolt-emission"); inPlay("mother"); inPlay("brain-eater") }
        player2 { inPlay("macis-asp"); inPlay("silvertooth"); inPlay("urchin") }
    }

    @Test
    fun `phalanx strike deals a point per friendly creature to the chosen creature`() {
        val s = phalanx()
        val script = s.script(listOf("mother"), listOf(false))
        s.play("phalanx-strike")
        assertThat(script.offered[0]).containsExactlyInAnyOrder("mother", "brain-eater", "macis-asp", "silvertooth", "urchin")
        assertThat(s.p1.creature("mother").damage).isEqualTo(2)
    }

    @Test
    fun `phalanx strike repeats after exalting a friendly creature`() {
        val s = phalanx()
        val script = s.script(listOf("mother", "mother", "urchin"), listOf(true))
        s.play("phalanx-strike")
        assertThat(script.offered[1]).containsExactlyInAnyOrder("mother", "brain-eater")
        assertThat(s.p1.creature("mother").capturedAmber).isEqualTo(1)
        assertThat(s.p2.creatures.map { it.cardId }).doesNotContain("urchin")
    }
}
