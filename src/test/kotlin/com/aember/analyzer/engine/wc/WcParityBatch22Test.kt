package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/**
 * keyteki specs of 03-WC, parity batch 22: the eight brews, the seven banes, Creed of Nature, Good of the Many and
 * Grimlocus Dux.
 */
class WcParityBatch22Test {
    private fun PlayerState.creature(id: String) = creatures.single { it.cardId == id }
    private fun PlayerState.board() = creatures.map { it.cardId }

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

    private fun brew(card: String, choose: String, expect: Map<String, Int>) {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("ancient-bear"); inPlay("troll"); hand(card) }
            player2 { inPlay("mighty-tiger"); inPlay("hunting-witch") }
        }
        val offered = s.picks(choose)
        s.play(card)
        assertThat(offered.single()).containsExactlyInAnyOrder("ancient-bear", "troll", "mighty-tiger", "hunting-witch")
        val all = s.p1.creatures + s.p2.creatures
        for (c in all) assertThat(c.powerCounters).describedAs(c.cardId).isEqualTo(expect[c.cardId] ?: 0)
    }

    @Test fun `alaka's brew gives the chosen creature 2 power counters`() = brew("alaka-s-brew", "ancient-bear", mapOf("ancient-bear" to 2))
    @Test fun `chieftain's brew can target either side`() = brew("chieftain-s-brew", "ancient-bear", mapOf("ancient-bear" to 2))
    @Test fun `cowfyne's brew can target an enemy creature`() = brew("cowfyne-s-brew", "hunting-witch", mapOf("hunting-witch" to 2))
    @Test fun `groke's brew gives the troll 2 power counters`() = brew("groke-s-brew", "troll", mapOf("troll" to 2))
    @Test fun `gron's brew can target an enemy creature`() = brew("gron-s-brew", "mighty-tiger", mapOf("mighty-tiger" to 2))
    @Test fun `mogghunter's brew gives the chosen creature 2 power counters`() = brew("mogghunter-s-brew", "ancient-bear", mapOf("ancient-bear" to 2))
    @Test fun `narp's brew can target an enemy creature`() = brew("narp-s-brew", "hunting-witch", mapOf("hunting-witch" to 2))
    @Test fun `shorty's brew gives the troll 2 power counters`() = brew("shorty-s-brew", "troll", mapOf("troll" to 2))

    private fun bane(card: String, own: String, enemy: String, other: String, chooseEnemy: Boolean = false) {
        val s = scenario {
            player1 { house(House.DIS); amber(4); inPlay(own); hand(card) }
            player2 { amber(4); inPlay(enemy); inPlay(other) }
        }
        val pick = if (chooseEnemy) enemy else own
        val offered = s.picks(pick)
        s.play(card)
        assertThat(offered.single()).containsExactlyInAnyOrder(own, enemy)
        assertThat(s.p1.discard).contains(card)
        if (chooseEnemy) {
            assertThat(s.p2.board()).containsExactly(other)
            assertThat(s.p1.board()).containsExactly(own)
        } else {
            assertThat(s.p1.board()).isEmpty()
            assertThat(s.p2.board()).containsExactlyInAnyOrder(enemy, other)
        }
    }

    @Test fun `beasts' bane prompts for a beast, either side`() = bane("beasts--bane", "rotgrub", "code-monkey", "dust-pixie")
    @Test fun `demons' bane prompts for a demon`() = bane("demons--bane", "dendrix", "etaromme", "dust-pixie")
    @Test fun `dinosaurs' bane prompts for a dinosaur`() = bane("dinosaurs--bane", "legatus-raptor", "odoac-the-patrician", "dust-pixie")
    @Test fun `giants' bane can destroy the enemy giant`() = bane("giants--bane", "drummernaut", "brammo", "dust-pixie", chooseEnemy = true)
    @Test fun `humans' bane prompts for a human`() = bane("humans--bane", "manchego", "chief-engineer-walls", "dust-pixie")
    @Test fun `scientists' bane prompts for a scientist`() = bane("scientists--bane", "nogi-smartfist", "old-boomy", "dust-pixie")
    @Test fun `thieves' bane prompts for a thief`() = bane("thieves--bane", "a-vinda", "breaker-hill", "dust-pixie")

    @Test
    fun `a bane with no creature of its trait in play does nothing`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("troll"); hand("beasts--bane") }
            player2 { inPlay("dust-pixie") }
        }
        s.play("beasts--bane")
        assertThat(s.p1.board()).containsExactly("troll")
        assertThat(s.p2.board()).containsExactly("dust-pixie")
    }

    @Test
    fun `creed of nature gives a creature skirmish and assault equal to its power before it is sacrificed`() {
        val s = scenario {
            player1 { house(House.UNTAMED); artifact("creed-of-nature"); inPlay("mighty-tiger"); inPlay("duskwitch"); hand("dew-faerie") }
            player2 { inPlay("snufflegator"); inPlay("grabber-jammer") }
        }
        val offered = s.picks("mighty-tiger")
        s.useAbility("creed-of-nature", "Omni")
        assertThat(offered.single()).containsExactlyInAnyOrder("mighty-tiger", "duskwitch", "snufflegator", "grabber-jammer")
        assertThat(s.p1.creature("mighty-tiger").grantedKeywordsThisTurn["assault"]).isEqualTo(4)
        s.fight("mighty-tiger", "grabber-jammer")
        assertThat(s.p2.board()).containsExactly("snufflegator")
        assertThat(s.p1.creature("mighty-tiger").damage).isEqualTo(0)
        assertThat(s.p1.artifacts).isEmpty()
        assertThat(s.p1.discard).contains("creed-of-nature")
    }

    @Test
    fun `good of the many destroys creatures that share no trait with another creature in their battleline`() {
        val s = scenario {
            player1 {
                house(House.SAURIAN)
                inPlay("mindwarper"); inPlay("blypyp"); inPlay("philophosaurus"); inPlay("orator-hissaro"); inPlay("terrordactyl")
                hand("good-of-the-many")
            }
            player2 { inPlay("lamindra"); inPlay("gamgee"); inPlay("bad-penny"); inPlay("plague-rat") }
        }
        s.play("good-of-the-many")
        assertThat(s.p1.board()).containsExactlyInAnyOrder("mindwarper", "blypyp", "philophosaurus", "orator-hissaro")
        assertThat(s.p1.discard).contains("terrordactyl")
        assertThat(s.p2.board()).containsExactlyInAnyOrder("lamindra", "gamgee", "bad-penny")
        assertThat(s.p2.discard).contains("plague-rat")
    }

    @Test
    fun `grimlocus dux is exalted twice`() {
        val s = scenario {
            player1 { house(House.SAURIAN); hand("grimlocus-dux") }
            player2 { inPlay("groke") }
        }
        s.play("grimlocus-dux")
        assertThat(s.p1.creature("grimlocus-dux").capturedAmber).isEqualTo(2)
    }
}
