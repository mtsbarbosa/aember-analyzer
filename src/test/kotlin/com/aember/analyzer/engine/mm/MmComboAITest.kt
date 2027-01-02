package com.aember.analyzer.engine.mm

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.TacticalAI
import com.aember.analyzer.domain.ai.tactical.AiContext
import com.aember.analyzer.domain.ai.tactical.house.HouseScorer
import com.aember.analyzer.domain.engine.action.Action
import com.aember.analyzer.domain.engine.action.ActionAbilityUse
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.FightUse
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

/** The AI's handling of the cards found in the Mass Mutation deck reviews (batches 163 to 166). */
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
    fun `faust the great exalts only while the opponent is in check`() {
        fun exalted(opponentAmber: Int, overrides: String = "", taxedAlready: Boolean = false): Int {
            val s = scenario {
                player1 {
                    house(House.SAURIAN)
                    inPlay("mother")
                    inPlay("bad-penny", capturedAmber = if (taxedAlready) 1 else 0)
                    hand("faust-the-great")
                }
                player2 { amber = opponentAmber }
            }
            val ai = TacticalAI(library, AISettings.DEFAULT.let { if (overrides.isEmpty()) it else it.withOverrides(overrides) })
            s.game.keyTaxExaltDecliner = { p -> ai.declinesKeyTaxExalt(s.game, p) }
            s.play("faust-the-great")
            return s.p1.creatures.count { it.capturedAmber > 0 } - if (taxedAlready) 1 else 0
        }

        assertThat(exalted(opponentAmber = 5)).isZero()
        assertThat(exalted(opponentAmber = 6)).isEqualTo(1)
        assertThat(exalted(opponentAmber = 0, overrides = "keyTaxExaltInCheck=false")).isEqualTo(1)
        // Faust taxes the creature that already holds amber, so 6 is no longer enough to forge
        assertThat(exalted(opponentAmber = 6, taxedAlready = true)).isZero()
        assertThat(exalted(opponentAmber = 7, taxedAlready = true)).isEqualTo(1)
    }

    @Test
    fun `edie is a bigger threat the more its controller has archived`() {
        fun fightNote(settings: AISettings, archived: Int): String {
            val s = scenario {
                player1 { house(House.BROBNAR); inPlay("troll") }
                player2 { inPlay("edai-edie-4x4"); repeat(archived) { archives("dust-pixie") } }
            }
            assertThat(best(s.game, House.BROBNAR, settings)).isInstanceOf(UseCreatureAction::class.java)
            return s.game.log.last { "fight troll" in it.message }.message
        }
        val fixed = AISettings.DEFAULT.withOverrides("archiveTaxWorthPerCard=0")

        assertThat(fightNote(AISettings.DEFAULT, 0)).contains("threat=1.80")
        assertThat(fightNote(AISettings.DEFAULT, 6)).contains("threat=5.40")
        assertThat(fightNote(fixed, 6)).contains("threat=1.80")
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

    private fun platform(opponentAmber: Int, creature: String, capturedAmber: Int = 0) = scenario {
        player1 {
            house(House.STAR_ALLIANCE); artifact("transporter-platform")
            inPlay(creature, exhausted = true, capturedAmber = capturedAmber)
        }
        player2 { amber = opponentAmber }
    }

    @Test
    fun `transporter platform returns a creature only when playing it again pays`() {
        // No Play: effect, nothing to heal
        assertThat(best(platform(0, "umbra-alien").game, House.STAR_ALLIANCE)).isNotInstanceOf(UseArtifactAction::class.java)
        // Keys cost 2 more again puts their key out of reach
        assertThat(best(platform(6, "sensor-chief-garcia").game, House.STAR_ALLIANCE)).isInstanceOf(UseArtifactAction::class.java)
        assertThat(best(platform(0, "sensor-chief-garcia").game, House.STAR_ALLIANCE))
            .isNotInstanceOf(UseArtifactAction::class.java)
        // The amber on it would go to them, and that is not worth one steal
        assertThat(best(platform(4, "citizen-shrix", capturedAmber = 3).game, House.STAR_ALLIANCE))
            .isNotInstanceOf(UseArtifactAction::class.java)

        val before = AISettings.DEFAULT.withOverrides("returnByWorth=false")
        assertThat(best(platform(0, "umbra-alien").game, House.STAR_ALLIANCE, before)).isInstanceOf(UseArtifactAction::class.java)
    }

    @Test
    fun `transporter platform takes back the creature worth playing again`() {
        val s = scenario {
            player1 {
                house(House.STAR_ALLIANCE); artifact("transporter-platform")
                inPlay("umbra-alien", exhausted = true); inPlay("sensor-chief-garcia", exhausted = true)
            }
            player2 { amber = 6 }
        }
        s.p1.activeHouse = House.STAR_ALLIANCE
        val ai = TacticalAI(library, AISettings.DEFAULT)
        assertThat(ai.chooseCreature(s.game, s.p1, "transporter-platform", s.p1.creatures.toList())?.cardId)
            .isEqualTo("sensor-chief-garcia")
    }

    @Test
    fun `a creature takes the flank that puts captain val jericho in the center`() {
        fun placement(jerichoFirst: Boolean): Int {
            val s = scenario {
                player1 {
                    house(House.UNTAMED)
                    if (jerichoFirst) inPlay("captain-val-jericho", exhausted = true)
                    inPlay("umbra-alien", exhausted = true)
                    if (!jerichoFirst) inPlay("captain-val-jericho", exhausted = true)
                    hand("niffle-ape")
                }
            }
            return (best(s.game, House.UNTAMED) as PlayCardAction).placementIndex
        }
        assertThat(placement(jerichoFirst = true)).isEqualTo(0)
        assertThat(placement(jerichoFirst = false)).isEqualTo(2)
    }

    private val anySides = AISettings.DEFAULT.withOverrides("ownTargetsByCandidates=false")

    @Test
    fun `fangs of gizelhart waits while our creature is the most powerful`() {
        val ours = scenario {
            player1 { house(House.SANCTUM); inPlay("general-xalvador", exhausted = true); hand("fangs-of-gizelhart") }
            player2 { inPlay("dust-imp") }
        }
        assertThat(best(ours.game, House.SANCTUM)).isNotInstanceOf(PlayCardAction::class.java)
        assertThat(best(ours.game, House.SANCTUM, anySides)).isInstanceOf(PlayCardAction::class.java)

        val theirs = scenario {
            player1 { house(House.SANCTUM); inPlay("general-xalvador", exhausted = true); hand("fangs-of-gizelhart") }
            player2 { inPlay("troll") }
        }
        assertThat(best(theirs.game, House.SANCTUM)).isInstanceOf(PlayCardAction::class.java)
    }

    @Test
    fun `beware the ides waits while only our creature is in a center`() {
        val ours = scenario {
            player1 { house(House.SAURIAN); inPlay("galeatops", exhausted = true); hand("beware-the-ides") }
            player2 { inPlay("dust-imp"); inPlay("troll") }
        }
        assertThat(best(ours.game, House.SAURIAN)).isNotInstanceOf(PlayCardAction::class.java)

        val theirs = scenario {
            player1 { house(House.SAURIAN); inPlay("galeatops", exhausted = true); hand("beware-the-ides") }
            player2 { inPlay("troll") }
        }
        assertThat(best(theirs.game, House.SAURIAN)).isInstanceOf(PlayCardAction::class.java)
    }

    @Test
    fun `soul fiddle is not used to enrage our own creature`() {
        val none = scenario { player1 { house(House.DIS); artifact("soul-fiddle"); inPlay("shooler", exhausted = true) } }
        assertThat(best(none.game, House.DIS)).isNotInstanceOf(UseArtifactAction::class.java)

        val one = scenario {
            player1 { house(House.DIS); artifact("soul-fiddle") }
            player2 { inPlay("troll") }
        }
        assertThat(best(one.game, House.DIS)).isInstanceOf(UseArtifactAction::class.java)
    }

    @Test
    fun `rapid evolution goes to an enemy when we have no creature, so it is not played then`() {
        val alone = scenario {
            player1 { house(House.UNTAMED); hand("rapid-evolution"); amber = 4 }
            player2 { inPlay("troll") }
        }
        assertThat(best(alone.game, House.UNTAMED)).isNotInstanceOf(PlayCardAction::class.java)
        alone.play("rapid-evolution")
        assertThat(alone.p2.creatures.single().power).isGreaterThan(8)

        val ours = scenario {
            player1 { house(House.UNTAMED); hand("rapid-evolution"); amber = 4; inPlay("niffle-ape", exhausted = true) }
            player2 { inPlay("troll") }
        }
        assertThat(best(ours.game, House.UNTAMED)).isInstanceOf(PlayCardAction::class.java)
    }

    @Test
    fun `a creature whose death pays its owner is a worse target`() {
        val board = scenario {
            player1 { house(House.DIS); inPlay("pitlord") }
            player2 { inPlay("brabble"); inPlay("ember-imp") }
        }
        val fight = (best(board.game, House.DIS) as UseCreatureAction).useType as FightUse
        assertThat(board.p2.creatures.first { it.instanceId == fight.targetInstanceId }.cardId).isEqualTo("ember-imp")
    }
}
