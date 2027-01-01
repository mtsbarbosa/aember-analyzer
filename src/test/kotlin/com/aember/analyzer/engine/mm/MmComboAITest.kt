package com.aember.analyzer.engine.mm

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.TacticalAI
import com.aember.analyzer.domain.ai.tactical.AiContext
import com.aember.analyzer.domain.ai.tactical.house.HouseScorer
import com.aember.analyzer.domain.engine.action.Action
import com.aember.analyzer.domain.engine.action.ActionAbilityUse
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.PlayCardAction
import com.aember.analyzer.domain.engine.action.UseArtifactAction
import com.aember.analyzer.domain.engine.action.UseCreatureAction
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.model.BonusIcon
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** The AI's handling of the cards found in the Xuxa (batch 163) and Windvision (batch 164) reviews. */
class MmComboAITest {

    private val library = CoreCardLibrary.create()

    private fun best(game: GameState, house: House, settings: AISettings = AISettings.DEFAULT): Action {
        game.activePlayer().activeHouse = house
        return TacticalAI(library, settings).choose(game, ActionGenerator(library).generate(game))
    }

    private fun usesAction(action: Action) = action is UseCreatureAction && action.useType is ActionAbilityUse

    @Test
    fun `even ivan steals instead of reaping while the opponent's amber is even`() {
        val even = scenario {
            player1 { house(House.LOGOS); inPlay("even-ivan") }
            player2 { amber = 4 }
        }
        assertThat(usesAction(best(even.game, House.LOGOS))).isTrue()
        assertThat(usesAction(best(even.game, House.LOGOS, AISettings.DEFAULT.withOverrides("conditionalSteals=false")))).isFalse()

        val odd = scenario {
            player1 { house(House.LOGOS); inPlay("even-ivan") }
            player2 { amber = 3 }
        }
        assertThat(usesAction(best(odd.game, House.LOGOS))).isFalse()
    }

    @Test
    fun `fission bloom waits for a card with bonus icons and then goes first`() {
        val icons = scenario {
            player1 { house(House.LOGOS); artifact("fission-bloom"); hand("lethologica") }
        }
        assertThat(best(icons.game, House.LOGOS)).isInstanceOf(UseArtifactAction::class.java)

        val none = scenario {
            player1 { house(House.LOGOS); artifact("fission-bloom"); hand("causal-loop") }
        }
        assertThat(best(none.game, House.LOGOS)).isInstanceOf(PlayCardAction::class.java)
    }

    @Test
    fun `exile is not used to give away a creature for its amber`() {
        val s = scenario {
            player1 { house(House.SAURIAN); inPlay("galeatops"); hand("exile") }
        }
        assertThat(best(s.game, House.SAURIAN)).isNotInstanceOf(PlayCardAction::class.java)

        val forging = scenario {
            player1 { house(House.SAURIAN); amber = 5; inPlay("galeatops", exhausted = true); hand("exile") }
        }
        assertThat(best(forging.game, House.SAURIAN)).isInstanceOf(PlayCardAction::class.java)
    }

    @Test
    fun `painmail goes on the enemy creature, not our own`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("shooler"); hand("painmail") }
            player2 { inPlay("troll") }
        }
        val action = best(s.game, House.DIS)
        val plays = ActionGenerator(library).generate(s.game).filterIsInstance<PlayCardAction>()
        assertThat(plays.map { it.targetCreatureId }).containsExactlyInAnyOrder(
            s.p1.creatures.single().instanceId, s.p2.creatures.single().instanceId
        )
        assertThat((action as PlayCardAction).targetCreatureId).isEqualTo(s.p2.creatures.single().instanceId)
    }

    @Test
    fun `the sting is kept out while we can forge and destroyed once we can`() {
        val poor = scenario { player1 { house(House.SHADOWS); artifact("the-sting") }; player2 { amber = 2 } }
        assertThat(best(poor.game, House.SHADOWS)).isNotInstanceOf(UseArtifactAction::class.java)

        val rich = scenario { player1 { house(House.SHADOWS); amber = 6; artifact("the-sting") } }
        assertThat(best(rich.game, House.SHADOWS)).isInstanceOf(UseArtifactAction::class.java)

        // 6 of the 12 pay for a key as the turn starts.
        val holding = scenario { player1 { house(House.SHADOWS); amber = 12; hand("the-sting") } }
        assertThat(best(holding.game, House.SHADOWS)).isNotInstanceOf(PlayCardAction::class.java)
    }

    @Test
    fun `groupthink tank fires when it kills only their creatures`() {
        val s = scenario {
            player1 { house(House.LOGOS); inPlay("groupthink-tank") }
            player2 { inPlay("troll", damage = 5); inPlay("krump", damage = 3) }
        }
        assertThat(usesAction(best(s.game, House.LOGOS))).isTrue()
        assertThat(usesAction(best(s.game, House.LOGOS, AISettings.DEFAULT.withOverrides("areaActionByKills=false")))).isFalse()
    }

    @Test
    fun `a house is credited for freeing our forge and for setting off painmail`() {
        val s = scenario {
            player1 { house(House.SHADOWS); amber = 6; artifact("the-sting"); inPlay("shooler"); hand("painmail") }
            player2 { inPlay("troll") }
        }
        val scorer = HouseScorer(AiContext(library, AISettings.DEFAULT))
        assertThat(scorer.score(s.game, House.SHADOWS).situation).contains("freeForge")

        s.p2.creatures.single().upgrades.add(s.p2.creatures.single().copy(instanceId = "mail", cardId = "painmail"))
        assertThat(scorer.score(s.game, House.DIS).situation).contains("harmUpgrade+")
    }

    @Test
    fun `bouncing deathquark repeats while it trades up`() {
        val s = scenario {
            player1 { house(House.LOGOS); inPlay("dextre"); inPlay("shooler"); inPlay("troll"); hand("bouncing-deathquark") }
            player2 { inPlay("krump"); inPlay("valdr") }
        }
        s.play("bouncing-deathquark")
        assertThat(s.p2.creatures).isEmpty()
        // two trades, both out of our smallest
        assertThat(s.p1.creatures.map { it.cardId }).containsExactly("troll")
    }

    @Test
    fun `chant of hubris moves our amber onto their weakest creature`() {
        val s = scenario {
            player1 { house(House.SAURIAN); inPlay("galeatops", capturedAmber = 1) }
            player2 { inPlay("troll", capturedAmber = 1); inPlay("dextre") }
        }
        val ai = TacticalAI(library, AISettings.DEFAULT)
        val all = s.p1.creatures + s.p2.creatures
        val from = ai.chooseCreature(s.game, s.p1, "chant-of-hubris-from", all)
        assertThat(from).isEqualTo(s.p1.creatures.single())
        assertThat(ai.chooseCreature(s.game, s.p1, "chant-of-hubris-to", all - from!!)).isEqualTo(s.p2.creatures.last())
    }

    @Test
    fun `amphora captura is used to stop a forge, not otherwise`() {
        val icons = listOf(BonusIcon.CAPTURE)
        val s = scenario {
            player1 { house(House.SAURIAN); inPlay("galeatops") }
            player2 { amber = 6 }
        }
        val ai = TacticalAI(library, AISettings.DEFAULT)
        assertThat(ai.chooseBonusIcon(s.game, s.p1, BonusIcon.AMBER, icons)).isEqualTo(BonusIcon.CAPTURE)
        s.p2.amber = 3
        assertThat(ai.chooseBonusIcon(s.game, s.p1, BonusIcon.AMBER, icons)).isNull()
    }

    @Test
    fun `mutagenic serum waits for a mutant it would unlock`() {
        val none = scenario { player1 { house(House.STAR_ALLIANCE); artifact("mutagenic-serum") } }
        assertThat(best(none.game, House.STAR_ALLIANCE)).isNotInstanceOf(UseArtifactAction::class.java)

        val one = scenario { player1 { house(House.STAR_ALLIANCE); artifact("mutagenic-serum"); inPlay("chronus") } }
        assertThat(best(one.game, House.STAR_ALLIANCE)).isInstanceOf(UseArtifactAction::class.java)
    }
}
