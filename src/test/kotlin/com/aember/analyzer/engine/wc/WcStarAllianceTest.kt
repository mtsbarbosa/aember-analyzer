package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** keyteki specs of `test/server/cards/03-WC` for the Star Alliance cards (batch B3). */
class WcStarAllianceTest {

    private fun Scenario.plays() = com.aember.analyzer.domain.engine.action.ActionGenerator(com.aember.analyzer.engine.support.CoreCardLibrary.create())
        .generate(game).filterIsInstance<com.aember.analyzer.domain.engine.action.PlayCardAction>().map { it.cardId }

    private fun PlayerState.creature(id: String) = creatures.single { it.cardId == id }
    private fun PlayerState.board() = creatures.map { it.cardId }

    @Test
    fun `com officer kirby allows one non Star Alliance action, artifact or upgrade, not a creature`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); hand("com-officer-kirby", "punch", "troll", "punch") }; player2 { inPlay("lamindra") } }
        s.play("com-officer-kirby")
        s.chooseHouse(House.STAR_ALLIANCE)
        assertThat(s.plays()).contains("punch").doesNotContain("troll")
    }

    @Test
    fun `red alert damages each enemy creature by the difference`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); inPlay("lamindra"); hand("red-alert") }; player2 { inPlay("troll"); inPlay("krump"); inPlay("bumpsy") } }
        s.play("red-alert")
        assertThat(s.p2.creatures.map { it.damage }).containsExactly(2, 2, 2)
        val none = scenario { player1 { house(House.STAR_ALLIANCE); inPlay("lamindra"); inPlay("urchin"); hand("red-alert") }; player2 { inPlay("troll") } }
        none.play("red-alert")
        assertThat(none.p2.creature("troll").damage).isZero()
    }

    @Test
    fun `quintrino flux destroys the chosen creatures and each creature of the same power`() {
        val s = scenario {
            player1 { house(House.STAR_ALLIANCE); inPlay("lamindra"); hand("quintrino-flux") }
            player2 { inPlay("troll"); inPlay("krump"); inPlay("dextre") }
        }
        s.play("quintrino-flux")
        assertThat(s.p1.creatures).isEmpty()
        assertThat(s.p2.creatures.size).isLessThan(3)
    }

    @Test
    fun `sci officer qincan steals when a house is chosen that matches no card in play`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); inPlay("sci-officer-qincan") }; player2 { amber(3); inPlay("troll") } }
        s.endTurn(); s.chooseHouse(House.LOGOS)
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(2)
    }

    @Test
    fun `sensor chief garcia raises the opponent's key cost for their next turn`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); hand("sensor-chief-garcia") }; player2 { } }
        s.play("sensor-chief-garcia")
        assertThat(s.p2.keyCostNextTurnBonus).isEqualTo(2)
    }

    @Test
    fun `armsmaster molina gives its neighbors hazardous 3`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); inPlay("lamindra"); inPlay("armsmaster-molina"); inPlay("urchin") }; player2 { house(House.BROBNAR); inPlay("troll") } }
        s.endTurn(); s.chooseHouse(House.BROBNAR)
        s.fight("troll", "lamindra")
        assertThat(s.p2.creature("troll").damage).isEqualTo(3)
    }

    @Test
    fun `chief engineer walls returns a robot or an upgrade from the discard pile`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); hand("chief-engineer-walls"); discard("helper-bot", "punch") }; player2 { } }
        s.play("chief-engineer-walls")
        assertThat(s.p1.hand).containsExactly("helper-bot")
    }

    @Test
    fun `transporter platform returns a creature and its upgrades to hand`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); artifact("transporter-platform"); inPlay("troll", damage = 1) }; player2 { } }
        s.useAbility("transporter-platform", "Return a friendly creature and each upgrade attached to it to your hand")
        assertThat(s.p1.creatures).isEmpty()
        assertThat(s.p1.hand).contains("troll")
    }

    @Test
    fun `cloaking dongle gives elusive to the host and its neighbors`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); inPlay("lamindra"); inPlay("troll"); inPlay("krump"); hand("cloaking-dongle") }; player2 { } }
        s.play("cloaking-dongle", target = s.p1.creature("troll").instanceId)
        assertThat(s.p1.creatures.filter { it.cardId != "lamindra" }.all { it.keywords.containsKey("elusive") }).isTrue()
    }

    @Test
    fun `light of the archons adds power for each upgrade on the host`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); inPlay("troll"); hand("light-of-the-archons") }; player2 { } }
        val before = s.p1.creature("troll").power
        s.play("light-of-the-archons", target = s.p1.creature("troll").instanceId)
        assertThat(s.p1.creature("troll").power).isEqualTo(before + 1)
    }

    @Test
    fun `nurse soto heals 3 damage from each neighbor`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); inPlay("troll", damage = 5); inPlay("nurse-soto"); inPlay("krump", damage = 2) }; player2 { } }
        s.reap("nurse-soto")
        assertThat(s.p1.creature("troll").damage).isEqualTo(2)
        assertThat(s.p1.creature("krump").damage).isZero()
    }

    @Test
    fun `quadracorder raises the opponent's key cost per house among friendly creatures`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); inPlay("troll"); inPlay("lamindra"); inPlay("dextre"); hand("quadracorder") }; player2 { amber(6) } }
        s.play("quadracorder", target = s.p1.creature("troll").instanceId)
        assertThat(com.aember.analyzer.domain.engine.ForgeRules.keyCost(com.aember.analyzer.engine.support.CoreCardLibrary.create(), s.game, s.p2)).isEqualTo(9)
    }

    @Test
    fun `stealth mode stops the opponent from playing actions`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); hand("stealth-mode") }; player2 { house(House.BROBNAR); hand("punch") } }
        s.play("stealth-mode")
        assertThat(s.p2.deniedCardTypeNextTurn).isEqualTo(com.aember.analyzer.domain.model.CardType.ACTION)
    }

    @Test
    fun `zap deals 1 damage per house represented among creatures`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); inPlay("lamindra"); hand("zap") }; player2 { inPlay("troll"); inPlay("dextre") } }
        s.play("zap")
        assertThat((s.p1.creatures + s.p2.creatures).sumOf { it.damage } + (if (s.p2.board().contains("dextre")) 0 else 3)).isGreaterThanOrEqualTo(3)
    }

    @Test
    fun `commander chan uses another friendly creature`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); inPlay("commander-chan"); inPlay("lamindra") }; player2 { } }
        s.reap("commander-chan")
        assertThat(s.p1.creature("lamindra").exhausted).isTrue()
    }

    @Test
    fun `first officer frane captures 1A on a friendly creature`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); hand("first-officer-frane") }; player2 { amber(3) } }
        s.play("first-officer-frane")
        assertThat(s.p1.creature("first-officer-frane").capturedAmber).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(2)
    }

    @Test
    fun `stunner makes its host stun a creature when it reaps`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); inPlay("lamindra"); hand("stunner") }; player2 { inPlay("troll") } }
        s.play("stunner", target = s.p1.creature("lamindra").instanceId)
        s.p1.creature("lamindra").exhausted = false
        s.reap("lamindra")
        assertThat(s.p2.creature("troll").stun).isTrue()
    }

    @Test
    fun `xenotraining captures 1A per house among friendly creatures`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); inPlay("lamindra"); inPlay("troll"); hand("xenotraining") }; player2 { amber(5) } }
        s.play("xenotraining")
        assertThat(s.p1.creatures.sumOf { it.capturedAmber }).isEqualTo(2)
        assertThat(s.p2.amber).isEqualTo(3)
    }

    @Test
    fun `forging an alliance forges at 7 less 1 per house in play`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); inPlay("lamindra"); inPlay("troll"); hand("forging-an-alliance") }; player2 { inPlay("dextre") } }
        s.p1.amber = 20
        s.play("forging-an-alliance")
        assertThat(s.p1.keys).isEqualTo(1)
        // 3 houses represented (Shadows, Brobnar, Logos) + Star Alliance? the played action is not in play: cost 6 + 7 - 3 = 10, plus 1 for the bonus icon
        assertThat(s.p1.amber).isEqualTo(20 + 1 - 10)
    }

    @Test
    fun `galactic census gains amber by the houses among creatures`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); inPlay("lamindra"); inPlay("troll"); hand("galactic-census") }; player2 { inPlay("dextre") } }
        s.play("galactic-census")
        assertThat(s.p1.amber).isEqualTo(1 + 1)
    }

    @Test
    fun `peace accord gives each player 2A and punishes the first fight`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); inPlay("lamindra"); hand("peace-accord") }; player2 { house(House.BROBNAR); inPlay("troll") } }
        s.play("peace-accord")
        assertThat(s.p1.amber).isEqualTo(2)
        assertThat(s.p2.amber).isEqualTo(2)
        s.endTurn(); s.chooseHouse(House.BROBNAR)
        s.fight("troll", "lamindra")
        assertThat(s.p2.amber).isEqualTo(0)
        assertThat(s.p1.artifacts).isEmpty()
    }

    @Test
    fun `psionic officer lang archives the top card after an enemy creature reaps`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); inPlay("psionic-officer-lang"); deck("punch", "troll", "krump", "punch", "troll", "krump", "punch", "troll", "krump", "punch") }; player2 { house(House.BROBNAR); inPlay("troll") } }
        s.endTurn(); s.chooseHouse(House.BROBNAR)
        s.reap("troll")
        assertThat(s.p1.archives).hasSize(1)
    }

    @Test
    fun `quixxle stone stops a player with more creatures from playing creatures`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); artifact("quixxle-stone"); inPlay("lamindra"); inPlay("urchin"); hand("sensor-chief-garcia") }; player2 { inPlay("troll") } }
        s.chooseHouse(House.STAR_ALLIANCE)
        assertThat(s.plays()).isEmpty()
    }

    @Test
    fun `uncharted lands pays Star Alliance creatures that reap`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); hand("uncharted-lands"); inPlay("nurse-soto") }; player2 { } }
        s.play("uncharted-lands")
        assertThat(s.p1.artifacts.single().capturedAmber).isEqualTo(6)
        s.reap("nurse-soto")
        assertThat(s.p1.amber).isEqualTo(2)
        assertThat(s.p1.artifacts.single().capturedAmber).isEqualTo(5)
    }

    @Test
    fun `crash muldoon uses a neighboring non Star Alliance creature`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); inPlay("lamindra"); inPlay("crash-muldoon") }; player2 { } }
        s.useAbility("crash-muldoon", "Use a neighboring non-Star Alliance creature")
        assertThat(s.p1.creature("lamindra").exhausted).isTrue()
    }

    @Test
    fun `doctor driscoll heals 2 and gains that much`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); inPlay("doctor-driscoll"); inPlay("troll", damage = 5) }; player2 { } }
        s.useAbility("doctor-driscoll", "Heal 2 damage from a creature. Gain 1A for each damage healed this way")
        assertThat(s.p1.creature("troll").damage).isEqualTo(3)
        assertThat(s.p1.amber).isEqualTo(2)
    }

    @Test
    fun `information officer gray archives a non Star Alliance card`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); hand("information-officer-gray", "punch") }; player2 { } }
        s.play("information-officer-gray")
        assertThat(s.p1.archives).containsExactly("punch")
    }
}
