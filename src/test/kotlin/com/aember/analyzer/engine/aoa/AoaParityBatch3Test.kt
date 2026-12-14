package com.aember.analyzer.engine.aoa

import com.aember.analyzer.domain.engine.ForgeRules
import com.aember.analyzer.domain.engine.action.ActionAbilityUse
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.FightUse
import com.aember.analyzer.domain.engine.action.PlayCardAction
import com.aember.analyzer.domain.engine.action.ReapUse
import com.aember.analyzer.domain.engine.action.UseArtifactAction
import com.aember.analyzer.domain.engine.action.UseCreatureAction
import com.aember.analyzer.domain.engine.effects.EffectRegistry
import com.aember.analyzer.domain.engine.model.Keyword
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/**
 * keyteki specs of `test/server/cards/02-AoA`, parity batch 3 (the last `aoa` pool cards that have specs).
 * Where keyteki prompts for a choice, the case is ported only if our fixed choice can make the same one.
 */
class AoaParityBatch3Test {

    private fun PlayerState.creature(id: String) = creatures.single { it.cardId == id }
    private fun PlayerState.board() = creatures.map { it.cardId }
    private fun Scenario.keyCost(p: PlayerState) = ForgeRules.keyCost(CoreCardLibrary.create(), game, p)
    private fun Scenario.actions() = ActionGenerator(CoreCardLibrary.create()).generate(game)

    private fun Scenario.action(id: String) = useAbility(id, CoreCardLibrary.create().scriptFor(id).actionAbilities().single())

    /** What the generator lets the creature [id] of the active player do now. */
    private fun Scenario.uses(id: String): List<Any> {
        val instance = game.activePlayer().creature(id).instanceId
        return actions().filterIsInstance<UseCreatureAction>().filter { it.instanceId == instance }.map { it.useType }
    }

    private fun Scenario.canPlay(cardId: String) = actions().filterIsInstance<PlayCardAction>().any { it.cardId == cardId }

    private fun Scenario.upgrade(upgrade: String, host: String) =
        play(upgrade, target = (p1.creatures + p2.creatures).single { it.cardId == host }.instanceId)

    // old-yurk
    @Test
    fun `old yurk discards two cards from hand`() {
        val s = scenario {
            player1 { house(House.DIS); hand("old-yurk", "dust-pixie", "flaxia", "niffle-ape") }
            player2 { hand("batdrone") }
        }
        s.play("old-yurk")
        assertThat(s.p1.hand).hasSize(1)
        assertThat(s.p1.discard).hasSize(2)
        assertThat(s.p2.hand).containsExactly("batdrone")
    }

    // pain-reaction
    @Test
    fun `pain reaction damages the neighbors of the creature it destroys`() {
        val s = scenario {
            player1 { house(House.DIS); hand("pain-reaction") }
            player2 { inPlay("shooler"); inPlay("urchin"); inPlay("groggins") }
        }
        s.play("pain-reaction")
        assertThat(s.p2.discard).contains("urchin")
        assertThat(s.p2.creature("shooler").damage).isEqualTo(2)
        assertThat(s.p2.creature("groggins").damage).isEqualTo(2)
    }

    @Test
    fun `pain reaction spares the neighbors when the creature survives`() {
        val s = scenario { player1 { house(House.DIS); hand("pain-reaction") }; player2 { inPlay("troll") } }
        s.play("pain-reaction")
        assertThat(s.p2.creature("troll").damage).isEqualTo(2)
    }

    // prince-derric-unifier
    @Test
    fun `prince derric gains amber only with creatures from three houses`() {
        listOf(listOf<String>() to 0, listOf("gub", "shooler") to 0, listOf("helper-bot", "gub", "shooler") to 3).forEach { (board, amber) ->
            val s = scenario { player1 { house(House.SANCTUM); hand("prince-derric-unifier"); board.forEach { inPlay(it) } } }
            s.play("prince-derric-unifier")
            assertThat(s.p1.amber).describedAs("$board").isEqualTo(amber)
        }
    }

    // soldiers-to-flowers
    @Test
    fun `soldiers to flowers purges untamed creatures and pays their owners`() {
        val s = scenario {
            player1 { house(House.UNTAMED); hand("soldiers-to-flowers"); discard("hunting-witch", "troll") }
            player2 { discard("dust-pixie", "krump") }
        }
        s.play("soldiers-to-flowers")
        assertThat(s.p1.purged).containsExactly("hunting-witch")
        // Dust Pixie is Untamed and belongs to the other side.
        assertThat(s.p2.purged).containsExactly("dust-pixie")
        assertThat(s.p1.amber).isEqualTo(2)
        assertThat(s.p2.amber).isEqualTo(1)
    }

    @Test
    fun `soldiers to flowers without untamed creatures only gives its pip`() {
        val s = scenario {
            player1 { house(House.UNTAMED); hand("soldiers-to-flowers"); discard("troll") }
            player2 { discard("krump") }
        }
        s.play("soldiers-to-flowers")
        assertThat(s.p1.discard).contains("troll")
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p2.amber).isZero()
    }

    // tantadlin
    @Test
    fun `tantadlin deals only two damage and discards a card from the opponent's archives`() {
        val s = scenario {
            player1 { house(House.UNTAMED); inPlay("tantadlin") }
            player2 { inPlay("troll"); archives("krump", "bumpsy") }
        }
        s.fight("tantadlin", "troll")
        assertThat(s.p2.creature("troll").damage).isEqualTo(2)
        assertThat(s.p1.creature("tantadlin").damage).isEqualTo(8)
        assertThat(s.p2.archives).hasSize(1)
        assertThat(s.p2.discard).hasSize(1)
    }

    @Test
    fun `tantadlin fights with empty opposing archives`() {
        val s = scenario { player1 { house(House.UNTAMED); inPlay("tantadlin") }; player2 { inPlay("troll") } }
        s.fight("tantadlin", "troll")
        assertThat(s.p2.creature("troll").damage).isEqualTo(2)
        assertThat(s.p2.discard).isEmpty()
    }

    @Test
    fun `tantadlin sends an abducted creature back to its owner's discard pile`() {
        val s = scenario {
            player1 { house(House.UNTAMED); inPlay("tantadlin") }
            player2 { inPlay("troll"); archives("krump") }
        }
        s.p2.abductedCardIds.add("krump")
        s.fight("tantadlin", "troll")
        assertThat(s.p1.discard).containsExactly("krump")
        assertThat(s.p2.discard).isEmpty()
    }

    // they-re-everywhere
    @Test
    fun `they're everywhere hits flank creatures harder`() {
        val s = scenario {
            player1 { house(House.UNTAMED); hand("they-re-everywhere") }
            player2 { inPlay("troll"); inPlay("krump"); inPlay("groggins") }
        }
        s.play("they-re-everywhere")
        assertThat(s.p2.creatures.map { it.damage }).containsExactly(2, 1, 2)
    }

    // titan-librarian
    @Test
    fun `titan librarian archives at the end of the turn when not on a flank`() {
        val s = scenario {
            player1 { house(House.LOGOS); hand("troll"); inPlay("lamindra"); inPlay("titan-librarian"); inPlay("urchin") }
        }
        s.endTurn()
        assertThat(s.p1.archives).containsExactly("troll")
    }

    @Test
    fun `titan librarian on a flank archives nothing`() {
        val s = scenario { player1 { house(House.LOGOS); hand("troll"); inPlay("titan-librarian"); inPlay("lamindra") } }
        s.endTurn()
        assertThat(s.p1.archives).isEmpty()
    }

    // agent-hoo-man
    @Test
    fun `agent hoo-man stuns one friendly and one enemy non-mars creature`() {
        val s = scenario {
            player1 { house(House.MARS); inPlay("agent-hoo-man"); inPlay("tunk"); inPlay("lamindra") }
            player2 { inPlay("john-smyth"); inPlay("batdrone") }
        }
        s.reap("agent-hoo-man")
        assertThat(s.p1.creatures.filter { it.stun }.map { it.cardId }).containsExactly("lamindra")
        assertThat(s.p2.creatures.filter { it.stun }.map { it.cardId }).containsExactly("batdrone")
    }

    // bellowing-patrizate
    @Test
    fun `bellowing patrizate damages creatures entering play only while it is ready`() {
        listOf(false to 1, true to 0).forEach { (exhausted, damage) ->
            val s = scenario {
                player1 { house(House.BROBNAR); inPlay("bellowing-patrizate", exhausted = exhausted); hand("groggins") }
            }
            s.play("groggins")
            assertThat(s.p1.creature("groggins").damage).isEqualTo(damage)
            assertThat(s.p1.creature("bellowing-patrizate").damage).isZero()
        }
    }

    @Test
    fun `bellowing patrizate damages enemy creatures entering play on their turn`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("bellowing-patrizate") }
            player2 { house(House.UNTAMED); hand("tantadlin") }
        }
        s.endTurn()
        s.play("tantadlin", house = House.UNTAMED)
        assertThat(s.p2.creature("tantadlin").damage).isEqualTo(1)
    }

    // bonerot-venom
    @Test
    fun `bonerot venom damages its creature after it reaps or removes a stun`() {
        listOf(false to 2, true to 1).forEach { (stunned, amber) ->
            val s = scenario { player1 { house(House.SHADOWS); hand("bonerot-venom"); inPlay("mack-the-knife", stunned = stunned) } }
            s.upgrade("bonerot-venom", "mack-the-knife")
            if (stunned) s.unstun("mack-the-knife") else s.reap("mack-the-knife")
            assertThat(s.p1.creature("mack-the-knife").damage).isEqualTo(2)
            assertThat(s.p1.amber).describedAs("stunned=$stunned").isEqualTo(amber)
        }
    }

    @Test
    fun `bonerot venom damages its creature after it fights`() {
        val s = scenario {
            player1 { house(House.SHADOWS); hand("bonerot-venom"); inPlay("mack-the-knife") }
            player2 { inPlay("mindwarper"); inPlay("blypyp") }
        }
        s.upgrade("bonerot-venom", "mack-the-knife")
        // Mindwarper is elusive: no fight damage, only the venom.
        s.fight("mack-the-knife", "mindwarper")
        assertThat(s.p1.creature("mack-the-knife").damage).isEqualTo(2)
    }

    @Test
    fun `bonerot venom ignores a creature exhausted by another effect`() {
        val s = scenario { player1 { house(House.SHADOWS); hand("bonerot-venom", "nocturnal-maneuver"); inPlay("mack-the-knife") } }
        s.upgrade("bonerot-venom", "mack-the-knife")
        s.play("nocturnal-maneuver")
        assertThat(s.p1.creature("mack-the-knife").damage).isZero()
    }

    // camouflage
    @Test
    fun `camouflage can only be attacked from a flank`() {
        val s = scenario {
            player1 { house(House.UNTAMED); hand("camouflage"); inPlay("troll"); inPlay("mighty-tiger"); inPlay("dextre") }
            player2 { house(House.SANCTUM); inPlay("commander-remiel"); inPlay("bulwark"); inPlay("sequis") }
        }
        s.upgrade("camouflage", "troll")
        s.endTurn()
        s.chooseHouse(House.SANCTUM)
        val troll = s.p1.creature("troll").instanceId
        assertThat(s.uses("bulwark").filterIsInstance<FightUse>().map { it.targetInstanceId }).hasSize(2).doesNotContain(troll)
        assertThat(s.uses("sequis").filterIsInstance<FightUse>().map { it.targetInstanceId }).contains(troll)
    }

    // collector-worm
    @Test
    fun `collector worm archives the creature it fought when both survive`() {
        val s = scenario { player1 { house(House.MARS); inPlay("collector-worm") }; player2 { inPlay("mother") } }
        s.fight("collector-worm", "mother")
        assertThat(s.p1.archives).containsExactly("mother")
        assertThat(s.p2.creatures).isEmpty()
        assertThat(s.p2.archives).isEmpty()
    }

    @Test
    fun `collector worm archives nothing when either creature dies`() {
        listOf("helper-bot", "troll").forEach { target ->
            val s = scenario { player1 { house(House.MARS); inPlay("collector-worm") }; player2 { inPlay(target) } }
            s.fight("collector-worm", target)
            assertThat(s.p1.archives).describedAs(target).isEmpty()
        }
    }

    // equalize
    @Test
    fun `equalize leaves creatures without amber alone`() {
        val s = scenario { player1 { house(House.SANCTUM); hand("equalize"); inPlay("bulwark") }; player2 { inPlay("troll") } }
        s.play("equalize")
        assertThat(s.p1.creature("bulwark").capturedAmber).isZero()
        assertThat(s.p1.amber).isEqualTo(1)
    }

    @Test
    fun `equalize redistributes each side's amber on that side`() {
        val s = scenario {
            player1 { house(House.SANCTUM); hand("equalize"); inPlay("bulwark", capturedAmber = 2); inPlay("sequis", capturedAmber = 1) }
            player2 { inPlay("troll", capturedAmber = 3); inPlay("urchin", capturedAmber = 4) }
        }
        s.play("equalize")
        assertThat(s.p1.creatures.sumOf { it.capturedAmber }).isEqualTo(3)
        assertThat(s.p1.creatures.map { it.capturedAmber }).containsExactlyInAnyOrder(3, 0)
        assertThat(s.p2.creature("urchin").capturedAmber).isEqualTo(7)
        assertThat(s.p1.amber).isEqualTo(1)
    }

    // fila-the-researcher
    @Test
    fun `fila draws for creatures played next to it`() {
        val s = scenario {
            player1 { house(House.LOGOS); inPlay("fila-the-researcher"); hand("professor-sutterkin", "titan-mechanic"); deck("troll", "krump") }
        }
        s.play("professor-sutterkin", flank = 0)
        assertThat(s.p1.hand).contains("troll")
        s.play("titan-mechanic")
        assertThat(s.p1.hand).contains("troll", "krump")
    }

    @Test
    fun `fila does not draw for artifacts or creatures further away`() {
        val s = scenario {
            player1 { house(House.LOGOS); inPlay("fila-the-researcher"); inPlay("lamindra"); hand("titan-mechanic", "library-of-babble"); deck("troll") }
        }
        s.play("library-of-babble")
        s.play("titan-mechanic")
        assertThat(s.p1.hand).isEmpty()
    }

    // flamethrower
    @Test
    fun `flamethrower damages a creature and its neighbors`() {
        val s = scenario {
            player1 { house(House.BROBNAR); artifact("flamethrower") }
            player2 { inPlay("zorg"); inPlay("troll"); inPlay("dextre") }
        }
        s.action("flamethrower")
        assertThat(s.p2.creatures.map { it.damage }).containsExactly(1, 1, 1)
    }

    // flamewake-shaman
    @Test
    fun `flamewake shaman deals two damage to a creature`() {
        val s = scenario { player1 { house(House.BROBNAR); hand("flamewake-shaman"); inPlay("troll") }; player2 { inPlay("zorg") } }
        s.play("flamewake-shaman")
        assertThat(s.p2.creature("zorg").damage).isEqualTo(2)
    }

    @Test
    fun `flamewake shaman must damage itself when it is alone`() {
        val s = scenario { player1 { house(House.BROBNAR); hand("flamewake-shaman") } }
        s.play("flamewake-shaman")
        assertThat(s.p1.creature("flamewake-shaman").damage).isEqualTo(2)
    }

    // free-markets
    @Test
    fun `free markets counts the houses in play except sanctum`() {
        val s = scenario {
            player1 { house(House.SANCTUM); hand("free-markets"); inPlay("troll"); inPlay("helper-bot"); inPlay("gub") }
            player2 { inPlay("lamindra"); inPlay("flaxia"); inPlay("bulwark") }
        }
        s.play("free-markets")
        assertThat(s.p1.amber).isEqualTo(5)
    }

    @Test
    fun `free markets counts upgrades`() {
        val s = scenario {
            player1 { house(House.DIS); hand("soulkeeper"); inPlay("troll"); inPlay("helper-bot") }
            player2 { house(House.SANCTUM); inPlay("lamindra"); inPlay("flaxia"); inPlay("bulwark"); hand("free-markets") }
        }
        s.upgrade("soulkeeper", "troll")
        s.endTurn()
        s.play("free-markets", house = House.SANCTUM)
        assertThat(s.p2.amber).isEqualTo(5)
    }

    // gargantes-scrapper
    @Test
    fun `gargantes scrapper damages only with three amber`() {
        listOf(1 to 0, 3 to 3).forEach { (amber, damage) ->
            val s = scenario {
                player1 { house(House.BROBNAR); amber(amber); inPlay("troll"); hand("gargantes-scrapper") }
                player2 { inPlay("groggins") }
            }
            s.play("gargantes-scrapper")
            assertThat(s.p2.creature("groggins").damage).isEqualTo(damage)
            assertThat(s.p1.creature("troll").damage).isZero()
        }
    }

    // glimmer
    @Test
    fun `glimmer returns a card from the discard pile`() {
        val s = scenario { player1 { house(House.UNTAMED); hand("glimmer"); discard("dust-pixie", "flaxia") } }
        s.play("glimmer")
        assertThat(s.p1.hand).hasSize(1)
    }

    // gravid-cycle
    @Test
    fun `gravid cycle returns a card and ends the turn`() {
        val s = scenario { player1 { house(House.UNTAMED); hand("gravid-cycle", "dust-pixie"); discard("flaxia", "niffle-ape") } }
        s.play("gravid-cycle")
        assertThat(s.p1.hand).hasSize(2)
        assertThat(s.game.endPhaseRightNow).isTrue()
    }

    // golden-aura
    @Test
    fun `golden aura heals, changes the house and prevents damage`() {
        val s = scenario {
            player1 { house(House.SANCTUM); hand("golden-aura", "mighty-lance"); inPlay("zorg", damage = 5) }
            player2 { inPlay("bumpsy") }
        }
        s.play("golden-aura")
        assertThat(s.p1.creature("zorg").damage).isZero()
        assertThat(s.p1.creature("zorg").house).isEqualTo(House.SANCTUM)
        s.p1.creature("zorg").apply { exhausted = false; stun = false }
        s.play("mighty-lance")
        s.fight("zorg", "bumpsy")
        assertThat(s.p1.creature("zorg").damage).isZero()
    }

    @Test
    fun `golden aura only lasts until the end of the turn`() {
        val s = scenario {
            player1 { house(House.SANCTUM); hand("golden-aura"); inPlay("zorg", damage = 5) }
            player2 { house(House.BROBNAR); inPlay("bumpsy") }
        }
        s.play("golden-aura")
        s.endTurn()
        assertThat(s.p1.creature("zorg").house).isEqualTo(House.MARS)
        s.fight("bumpsy", "zorg", house = House.BROBNAR)
        assertThat(s.p1.creature("zorg").damage).isEqualTo(5)
    }

    // guard-disguise
    @Test
    fun `guard disguise is destroyed and steals only from a small pool`() {
        listOf(6 to 0, 3 to 3).forEach { (bank, stolen) ->
            val s = scenario { player1 { house(House.SHADOWS); artifact("guard-disguise") }; player2 { amber(bank) } }
            s.action("guard-disguise")
            assertThat(s.p1.discard).contains("guard-disguise")
            assertThat(s.p1.amber).isEqualTo(stolen)
            assertThat(s.p2.amber).isEqualTo(bank - stolen)
        }
    }

    @Test
    fun `guard disguise used by the opponent steals for them and returns to its owner`() {
        val s = scenario {
            player1 { house(House.SHADOWS); amber(3); artifact("guard-disguise"); inPlay("murmook") }
            player2 { house(House.LOGOS); amber(6); hand("remote-access") }
        }
        s.endTurn()
        s.play("remote-access", house = House.LOGOS)
        assertThat(s.p1.discard).contains("guard-disguise")
        assertThat(s.p1.amber).isZero()
        assertThat(s.p2.amber).isEqualTo(10)
    }

    // haedroth-s-wall
    @Test
    fun `haedroth's wall gives friendly flank creatures two power`() {
        val s = scenario {
            player1 { house(House.SANCTUM); artifact("haedroth-s-wall"); inPlay("baron-mengevin"); hand("bulwark", "protectrix") }
            player2 { inPlay("dextre") }
        }
        s.play("bulwark")
        assertThat(s.p1.creature("bulwark").power).isEqualTo(6)
        s.play("protectrix")
        assertThat(s.p1.creature("bulwark").power).isEqualTo(4)
        assertThat(s.p1.creature("protectrix").power).isEqualTo(7)
        assertThat(s.p1.creature("baron-mengevin").power).isEqualTo(8)
        assertThat(s.p2.creature("dextre").power).isEqualTo(3)
    }

    // hideaway-hole
    @Test
    fun `hideaway hole makes friendly creatures elusive, including later ones`() {
        val s = scenario {
            player1 { house(House.SHADOWS); artifact("hideaway-hole"); inPlay("murkens"); hand("dodger") }
            player2 { house(House.UNTAMED); inPlay("teliga") }
        }
        s.action("hideaway-hole")
        assertThat(s.p1.discard).contains("hideaway-hole")
        s.play("dodger")
        s.endTurn()
        s.fight("teliga", "dodger", house = House.UNTAMED)
        assertThat(s.p1.creature("dodger").damage).isZero()
        assertThat(s.p2.creature("teliga").damage).isZero()
    }

    @Test
    fun `hideaway hole wears off at the start of your next turn`() {
        val s = scenario {
            player1 { house(House.SHADOWS); artifact("hideaway-hole"); inPlay("murkens") }
            player2 { house(House.UNTAMED); inPlay("teliga") }
        }
        s.action("hideaway-hole")
        s.endTurn()
        s.chooseHouse(House.UNTAMED)
        s.endTurn()
        s.chooseHouse(House.SHADOWS)
        s.endTurn()
        s.fight("teliga", "murkens", house = House.UNTAMED)
        assertThat(s.p2.creature("teliga").damage).isEqualTo(2)
    }

    // lethal-distraction
    @Test
    fun `lethal distraction adds two damage to fight and ability damage`() {
        val s = scenario {
            player1 { house(House.SHADOWS); hand("lethal-distraction", "whistling-darts"); inPlay("umbra") }
            player2 { inPlay("troll"); inPlay("groggins", damage = 0) }
        }
        s.p2.creature("groggins").power = 1
        s.play("lethal-distraction")
        s.play("whistling-darts")
        assertThat(s.p2.creature("troll").damage).isEqualTo(3)
    }

    @Test
    fun `lethal distraction must take your own creature when the opponent has none`() {
        val s = scenario { player1 { house(House.SHADOWS); hand("lethal-distraction"); inPlay("urchin") } }
        s.play("lethal-distraction")
        assertThat(s.p1.creature("urchin").bonusDamageThisTurn).isEqualTo(2)
    }

    // little-niff
    @Test
    fun `little niff steals when a neighbor fights, even a dying one`() {
        listOf("lamindra" to 1, "briar-grubbling" to 1).forEach { (target, stolen) ->
            val s = scenario {
                player1 { house(House.SHADOWS); inPlay("urchin"); inPlay("little-niff") }
                player2 { amber(3); inPlay(target) }
            }
            s.fight("urchin", target)
            assertThat(s.p1.amber).describedAs(target).isEqualTo(stolen)
            assertThat(s.p2.amber).isEqualTo(3 - stolen)
        }
    }

    @Test
    fun `little niff does not steal for itself or a creature further away`() {
        listOf("little-niff", "bad-penny").forEach { attacker ->
            val s = scenario {
                player1 { house(House.SHADOWS); inPlay("little-niff"); inPlay("urchin"); inPlay("bad-penny") }
                player2 { amber(3); inPlay("lamindra") }
            }
            s.fight(attacker, "lamindra")
            assertThat(s.p2.amber).describedAs(attacker).isEqualTo(3)
        }
    }

    // logos-ambassador, shadows-ambassador
    @Test
    fun `an ambassador allows one card of its house after reaping or fighting`() {
        listOf(
            Triple("logos-ambassador", "library-of-babble", "titan-mechanic"),
            Triple("shadows-ambassador", "skeleton-key", "bad-penny")
        ).forEach { (ambassador, first, second) ->
            listOf(false, true).forEach { fights ->
                val s = scenario {
                    player1 { house(House.SANCTUM); inPlay(ambassador); hand(first, second) }
                    player2 { inPlay("lamindra") }
                }
                s.chooseHouse(House.SANCTUM)
                assertThat(s.canPlay(first)).isFalse()
                if (fights) s.fight(ambassador, "lamindra") else s.reap(ambassador)
                assertThat(s.canPlay(first)).describedAs("$ambassador fight=$fights").isTrue()
                s.play(first)
                assertThat(s.canPlay(second)).isFalse()
            }
        }
    }

    @Test
    fun `an ambassador allows using a creature of its house`() {
        val s = scenario {
            player1 { house(House.SANCTUM); inPlay("logos-ambassador"); inPlay("helper-bot"); inPlay("titan-mechanic") }
        }
        s.reap("logos-ambassador")
        assertThat(s.uses("helper-bot")).contains(ReapUse)
        s.reap("helper-bot")
        assertThat(s.uses("titan-mechanic")).isEmpty()
    }

    // maruck-the-marked
    @Test
    fun `maruck captures the damage its armor prevents, until the armor is used up`() {
        val s = scenario {
            player1 { house(House.LOGOS); amber(2); inPlay("professor-sutterkin"); inPlay("zyx-researcher") }
            player2 { inPlay("maruck-the-marked") }
        }
        s.fight("professor-sutterkin", "maruck-the-marked")
        assertThat(s.p1.amber).isEqualTo(1)
        s.fight("zyx-researcher", "maruck-the-marked")
        assertThat(s.p1.amber).isEqualTo(1)
    }

    @Test
    fun `maruck captures two when two damage is prevented`() {
        val s = scenario {
            player1 { house(House.LOGOS); amber(2); inPlay("professor-sutterkin") }
            player2 { house(House.SANCTUM); inPlay("maruck-the-marked"); hand("bulwark") }
        }
        s.endTurn()
        s.play("bulwark", house = House.SANCTUM)
        s.endTurn()
        s.fight("professor-sutterkin", "maruck-the-marked", house = House.LOGOS)
        assertThat(s.p1.amber).isZero()
    }

    @Test
    fun `maruck captures while it attacks`() {
        val s = scenario {
            player1 { house(House.LOGOS); amber(2); inPlay("professor-sutterkin") }
            player2 { house(House.SANCTUM); inPlay("maruck-the-marked") }
        }
        s.endTurn()
        s.fight("maruck-the-marked", "professor-sutterkin", house = House.SANCTUM)
        assertThat(s.p1.amber).isEqualTo(1)
    }

    @Test
    fun `maruck captures nothing when red hot armor strips it`() {
        val s = scenario {
            player1 { house(House.DIS); amber(2); hand("red-hot-armor") }
            player2 { inPlay("maruck-the-marked") }
        }
        s.play("red-hot-armor")
        assertThat(s.p2.creature("maruck-the-marked").armorLeft).isZero()
        assertThat(s.p2.creature("maruck-the-marked").damage).isEqualTo(1)
        assertThat(s.p2.creature("maruck-the-marked").capturedAmber).isZero()
    }

    // nightforge
    @Test
    fun `nightforge forges at four over the current cost`() {
        val s = scenario { player1 { house(House.SHADOWS); hand("nightforge") } }
        s.chooseHouse(House.SHADOWS)
        s.p1.amber = 10
        s.play("nightforge")
        assertThat(s.p1.keys).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(1)
    }

    @Test
    fun `nightforge does not forge after a key was forged this turn`() {
        val s = scenario { player1 { house(House.SHADOWS); hand("nightforge") } }
        s.chooseHouse(House.SHADOWS)
        s.p1.amber = 10
        s.p1.forgedKeyThisTurn = true
        s.play("nightforge")
        assertThat(s.p1.keys).isZero()
        assertThat(s.p1.amber).isEqualTo(11)
    }

    // nyzyk-resonator
    @Test
    fun `nyzyk resonator raises the opponent's key cost by two per neighbor`() {
        listOf(0, 1, 2).forEach { neighbors ->
            val s = scenario {
                player1 {
                    house(House.MARS)
                    if (neighbors > 0) inPlay("mindworm")
                    inPlay("nyzyk-resonator")
                    if (neighbors > 1) inPlay("lamindra")
                }
            }
            assertThat(s.keyCost(s.p2)).isEqualTo(6 + 2 * neighbors)
            assertThat(s.keyCost(s.p1)).isEqualTo(6)
        }
    }

    // opal-knight
    @Test
    fun `opal knight destroys each creature with even power`() {
        val s = scenario {
            player1 { house(House.SANCTUM); hand("opal-knight"); inPlay("troll"); inPlay("lamindra") }
            player2 { inPlay("krump"); inPlay("bumpsy"); inPlay("urchin") }
        }
        s.play("opal-knight")
        assertThat(s.p1.board()).containsExactlyInAnyOrder("lamindra", "opal-knight")
        assertThat(s.p2.board()).containsExactly("bumpsy", "urchin")
    }

    // ortannu-s-binding
    @Test
    fun `ortannu's binding damages a friendly creature only`() {
        val s = scenario {
            player1 { house(House.DIS); hand("ortannu-s-binding"); inPlay("troll"); inPlay("lamindra") }
            player2 { inPlay("krump") }
        }
        s.play("ortannu-s-binding")
        assertThat(s.p1.creature("troll").damage).isEqualTo(2)
        assertThat(s.p2.creature("krump").damage).isZero()
    }

    // panpaca-jaga
    @Test
    fun `panpaca jaga gives skirmish to the creatures on its left`() {
        val s = scenario {
            player1 { house(House.UNTAMED); inPlay("ancient-bear"); inPlay("urchin"); inPlay("panpaca-jaga"); inPlay("lamindra") }
            player2 { inPlay("krump") }
        }
        EffectRegistry.recalculate(CoreCardLibrary.create(), s.game)
        assertThat(s.p1.creatures.filter { (it.keywords[Keyword.SKIRMISH.name.lowercase()] ?: 0) > 0 }.map { it.cardId }).containsExactly("ancient-bear", "urchin", "panpaca-jaga")
        s.fight("ancient-bear", "krump")
        assertThat(s.p1.creature("ancient-bear").damage).isZero()
    }

    // perplexing-sophistry
    @Test
    fun `perplexing sophistry draws and discards only when you have more amber`() {
        val s = scenario {
            player1 { house(House.SHADOWS); hand("perplexing-sophistry"); deck("troll", "krump"); amber(3) }
            player2 { hand("lamindra"); amber(1) }
        }
        s.play("perplexing-sophistry")
        assertThat(s.p2.discard).contains("lamindra")
        assertThat(s.p1.hand).hasSize(1)

        val level = scenario {
            player1 { house(House.SHADOWS); hand("perplexing-sophistry"); deck("troll"); amber(4) }
            player2 { hand("lamindra"); amber(5) }
        }
        level.play("perplexing-sophistry")
        assertThat(level.p2.hand).containsExactly("lamindra")
        assertThat(level.p1.hand).isEmpty()
    }

    // persistence-hunting
    @Test
    fun `persistence hunting exhausts the enemy creatures of one house`() {
        val s = scenario {
            player1 { house(House.UNTAMED); hand("persistence-hunting"); inPlay("lamindra") }
            player2 { inPlay("troll"); inPlay("krump"); inPlay("urchin") }
        }
        s.play("persistence-hunting")
        assertThat(s.p2.creatures.filter { it.exhausted }.map { it.cardId }).containsExactly("troll", "krump")
        assertThat(s.p1.creature("lamindra").exhausted).isFalse()
    }

    // phloxem-spike
    @Test
    fun `phloxem spike destroys non-flank creatures when you have none`() {
        val s = scenario {
            player1 { house(House.MARS); hand("phloxem-spike") }
            player2 { inPlay("troll"); inPlay("krump"); inPlay("bumpsy") }
        }
        s.play("phloxem-spike")
        assertThat(s.p2.board()).containsExactly("troll", "bumpsy")
    }

    @Test
    fun `phloxem spike does nothing while you control a creature`() {
        val s = scenario {
            player1 { house(House.MARS); hand("phloxem-spike"); inPlay("lamindra") }
            player2 { inPlay("troll"); inPlay("krump"); inPlay("bumpsy") }
        }
        s.play("phloxem-spike")
        assertThat(s.p2.board()).hasSize(3)
    }

    // po-s-pixies
    @Test
    fun `po's pixies pays steals from the common supply`() {
        listOf(1 to 1, 0 to 0).forEach { (bank, gained) ->
            val s = scenario {
                player1 { house(House.SHADOWS); inPlay("umbra") }
                player2 { amber(bank); inPlay("po-s-pixies") }
            }
            s.fight("umbra", "po-s-pixies")
            assertThat(s.p1.amber).isEqualTo(gained)
            assertThat(s.p2.amber).isEqualTo(bank)
        }
    }

    @Test
    fun `po's pixies does not protect the opponent of its controller`() {
        val s = scenario {
            player1 { house(House.SHADOWS); amber(1); inPlay("umbra") }
            player2 { house(House.LOGOS); amber(1); inPlay("po-s-pixies"); inPlay("batdrone") }
        }
        s.endTurn()
        s.fight("batdrone", "umbra", house = House.LOGOS)
        assertThat(s.p1.amber).isZero()
        assertThat(s.p2.amber).isEqualTo(2)
    }

    // punctuated-equilibrium
    @Test
    fun `punctuated equilibrium discards both hands and refills them`() {
        val deck = Array(12) { "troll" }
        val s = scenario {
            player1 { house(House.UNTAMED); hand("punctuated-equilibrium", "bad-penny", "urchin"); deck(*deck) }
            player2 { hand("timetraveller", "dextre"); deck(*deck) }
        }
        s.play("punctuated-equilibrium")
        assertThat(s.p1.discard).contains("bad-penny", "urchin", "punctuated-equilibrium")
        assertThat(s.p2.discard).containsExactlyInAnyOrder("timetraveller", "dextre")
        assertThat(s.p1.hand).hasSize(6)
        assertThat(s.p2.hand).hasSize(6)
    }

    @Test
    fun `punctuated equilibrium refills less under chains`() {
        val deck = Array(12) { "troll" }
        val s = scenario {
            player1 { house(House.UNTAMED); hand("punctuated-equilibrium"); deck(*deck); chains(1) }
            player2 { hand("dextre"); deck(*deck); chains(7) }
        }
        s.play("punctuated-equilibrium")
        assertThat(s.p1.hand).hasSize(5)
        assertThat(s.p2.hand).hasSize(4)
        assertThat(s.p1.chains).isZero()
        assertThat(s.p2.chains).isEqualTo(6)
    }

    // sack-of-coins
    @Test
    fun `sack of coins divides damage equal to your amber`() {
        listOf(2 to 3, 0 to 1).forEach { (bank, total) ->
            val s = scenario {
                player1 { house(House.SHADOWS); hand("sack-of-coins"); amber(bank) }
                player2 { inPlay("troll"); inPlay("krump") }
            }
            s.play("sack-of-coins")
            assertThat(s.p2.creatures.sumOf { it.damage }).isEqualTo(total)
        }
    }

    // scientifical-hack
    @Test
    fun `scientifical hack makes friendly artifacts of other houses usable`() {
        val s = scenario {
            player1 { house(House.UNTAMED); artifact("scientifical-hack"); artifact("flamethrower") }
            player2 { inPlay("troll"); artifact("signal-fire") }
        }
        s.action("scientifical-hack")
        assertThat(s.p1.discard).contains("scientifical-hack")
        val flamethrower = s.p1.artifacts.single().instanceId
        assertThat(s.actions().filterIsInstance<UseArtifactAction>().map { it.instanceId }).containsExactly(flamethrower)
    }

    // scowly-caper
    @Test
    fun `scowly caper enters the opponent's battleline and destroys a neighbor at the end of their turn`() {
        val s = scenario {
            player1 { house(House.SHADOWS); hand("scowly-caper") }
            player2 { house(House.LOGOS); inPlay("faygin") }
        }
        s.play("scowly-caper")
        assertThat(s.p1.creatures).isEmpty()
        assertThat(s.p2.board()).contains("scowly-caper", "faygin")
        s.endTurn()
        assertThat(s.p2.board()).contains("faygin")
        s.chooseHouse(House.LOGOS)
        s.endTurn()
        assertThat(s.p2.board()).containsExactly("scowly-caper")
    }

    @Test
    fun `scowly caper can be used by its controller in any house and returns to its owner`() {
        val s = scenario {
            player1 { house(House.SHADOWS); hand("scowly-caper"); inPlay("yantzee-gang") }
            player2 { house(House.LOGOS) }
        }
        s.play("scowly-caper")
        s.endTurn()
        s.chooseHouse(House.LOGOS)
        s.p2.creature("scowly-caper").exhausted = false
        assertThat(s.uses("scowly-caper")).isNotEmpty()
        s.p2.creature("scowly-caper").damage = 1
        s.fight("scowly-caper", "yantzee-gang")
        // Skirmish: no damage back.
        assertThat(s.p2.creature("scowly-caper").damage).isEqualTo(1)
        assertThat(s.p1.creature("yantzee-gang").damage).isEqualTo(2)
    }

    // shard-of-pain, shard-of-strength
    @Test
    fun `shard of pain divides one damage per friendly shard among enemies`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("shooler"); listOf("shard-of-pain", "shard-of-greed", "shard-of-hope").forEach { artifact(it) } }
            player2 { inPlay("mother"); inPlay("dextre"); artifact("shard-of-knowledge") }
        }
        s.action("shard-of-pain")
        // All three points go into Dextre (power 3); destroyed, it goes on top of the deck.
        assertThat(s.p2.board()).containsExactly("mother")
        assertThat(s.p2.creature("mother").damage).isZero()
        assertThat(s.p1.creature("shooler").damage).isZero()
    }

    @Test
    fun `shard of strength gives one counter per friendly shard`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("troll"); listOf("shard-of-strength", "shard-of-greed", "shard-of-hope").forEach { artifact(it) } }
            player2 { artifact("shard-of-knowledge") }
        }
        s.action("shard-of-strength")
        assertThat(s.p1.creature("troll").powerCounters).isEqualTo(3)
    }

    @Test
    fun `a shard used by the opponent counts itself and their other shards`() {
        val s = scenario {
            player1 { house(House.BROBNAR); artifact("shard-of-strength"); artifact("shard-of-greed") }
            player2 { house(House.LOGOS); inPlay("mother"); artifact("shard-of-knowledge"); hand("remote-access") }
        }
        s.endTurn()
        s.play("remote-access", house = House.LOGOS)
        assertThat(s.p2.creature("mother").powerCounters).isEqualTo(2)
    }

    // signal-fire
    @Test
    fun `signal fire lets brobnar creatures fight but do nothing else`() {
        listOf(House.LOGOS, House.BROBNAR).forEach { house ->
            val s = scenario {
                player1 { house(house); inPlay("bumpsy"); inPlay("troll"); artifact("signal-fire"); artifact("the-warchest") }
                player2 { inPlay("troll") }
            }
            s.chooseHouse(house)
            s.action("signal-fire")
            assertThat(s.p1.discard).contains("signal-fire")
            listOf("bumpsy", "troll").forEach { id ->
                assertThat(s.uses(id)).describedAs("$house $id").isNotEmpty().allMatch { it is FightUse }
            }
            if (house == House.LOGOS) assertThat(s.actions().filterIsInstance<UseArtifactAction>()).isEmpty()
        }
    }

    @Test
    fun `signal fire does not affect creatures of other houses`() {
        val s = scenario { player1 { house(House.LOGOS); inPlay("dextre"); artifact("signal-fire") }; player2 { inPlay("troll") } }
        s.chooseHouse(House.LOGOS)
        s.action("signal-fire")
        assertThat(s.uses("dextre")).contains(ReapUse)
    }

    // silver-key-imp
    @Test
    fun `silver key imp stops both players from forging a second key`() {
        val s = scenario {
            player1 { house(House.DIS); amber(12); keys(1); inPlay("silver-key-imp") }
            player2 { amber(6); keys(1) }
        }
        s.endTurn()
        assertThat(s.p2.keys).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(6)
        s.chooseHouse(House.DIS)
        s.endTurn()
        assertThat(s.p1.keys).isEqualTo(1)
    }

    @Test
    fun `silver key imp allows forging once it is gone`() {
        val s = scenario { player1 { house(House.DIS); inPlay("silver-key-imp") }; player2 { amber(6); keys(1) } }
        s.p1.creatures.clear()
        s.endTurn()
        assertThat(s.p2.keys).isEqualTo(2)
    }

    // skybooster-squadron
    @Test
    fun `skybooster squadron returns to hand when it reaps`() {
        val s = scenario { player1 { house(House.MARS); inPlay("skybooster-squadron"); inPlay("mindworm") }; player2 { inPlay("troll") } }
        s.reap("skybooster-squadron")
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p1.hand).containsExactly("skybooster-squadron")
        assertThat(s.p1.board()).containsExactly("mindworm")
    }

    // soulkeeper
    @Test
    fun `soulkeeper destroys the most powerful enemy when its creature dies`() {
        val s = scenario {
            player1 { house(House.DIS); hand("soulkeeper"); inPlay("old-yurk") }
            player2 { inPlay("nexus"); inPlay("troll"); inPlay("dodger") }
        }
        s.upgrade("soulkeeper", "old-yurk")
        s.fight("old-yurk", "troll")
        assertThat(s.p1.discard).contains("old-yurk", "soulkeeper")
        assertThat(s.p2.board()).containsExactly("nexus", "dodger")
    }

    // the-curator
    @Test
    fun `the curator readies your artifacts as they enter play`() {
        val s = scenario { player1 { house(House.SHADOWS); inPlay("the-curator"); hand("skeleton-key", "subtle-maul") } }
        s.play("skeleton-key")
        s.play("subtle-maul")
        assertThat(s.p1.artifacts.map { it.exhausted }).containsExactly(false, false)
    }

    @Test
    fun `the curator does not ready the opponent's artifacts`() {
        val s = scenario {
            player1 { house(House.UNTAMED); inPlay("the-curator") }
            player2 { house(House.SHADOWS); hand("skeleton-key") }
        }
        s.endTurn()
        s.play("skeleton-key", house = House.SHADOWS)
        assertThat(s.p2.artifacts.single().exhausted).isTrue()
    }

    // way-of-the-porcupine
    @Test
    fun `way of the porcupine gives only its creature hazardous three`() {
        val s = scenario {
            player1 { house(House.UNTAMED); hand("way-of-the-porcupine"); inPlay("snufflegator"); inPlay("troll") }
            player2 { house(House.BROBNAR); inPlay("krump"); inPlay("bumpsy") }
        }
        s.upgrade("way-of-the-porcupine", "troll")
        s.endTurn()
        s.fight("krump", "troll", house = House.BROBNAR)
        assertThat(s.p2.discard).contains("krump")
        assertThat(s.p1.creature("troll").damage).isEqualTo(6)
    }

    // xanthyx-harvester
    @Test
    fun `xanthyx harvester can be used only without non-mars neighbors`() {
        listOf(
            listOf("xanthyx-harvester") to true,
            listOf("xanthyx-harvester", "tunk") to true,
            listOf("xanthyx-harvester", "troll") to false,
            listOf("tunk", "xanthyx-harvester", "troll") to false
        ).forEach { (board, usable) ->
            val s = scenario { player1 { house(House.MARS); board.forEach { inPlay(it) } } }
            s.chooseHouse(House.MARS)
            assertThat(s.uses("xanthyx-harvester").isNotEmpty()).describedAs("$board").isEqualTo(usable)
        }
    }

    @Test
    fun `scowly caper destroyed on the opponent's side goes to its owner's discard pile`() {
        val s = scenario {
            player1 { house(House.SHADOWS); hand("scowly-caper") }
            player2 { house(House.SHADOWS); hand("relentless-whispers") }
        }
        s.play("scowly-caper")
        s.endTurn()
        s.p2.creature("scowly-caper").damage = 0
        s.play("relentless-whispers", house = House.SHADOWS)
        assertThat(s.p1.discard).contains("scowly-caper")
        assertThat(s.p2.discard).doesNotContain("scowly-caper")
    }

    @Test
    fun `scowly caper destroyed next to archimedes goes to its owner's archives`() {
        val s = scenario {
            player1 { house(House.SHADOWS); hand("scowly-caper") }
            player2 { house(House.SHADOWS); inPlay("archimedes"); hand("relentless-whispers") }
        }
        s.play("scowly-caper")
        s.endTurn()
        // So that Whispers, which has to hit a friendly creature here, takes Scowly Caper.
        s.p2.creature("scowly-caper").apply { basePower = 9; power = 9 }
        s.p2.creature("scowly-caper").damage = 8
        s.play("relentless-whispers", house = House.SHADOWS)
        assertThat(s.p1.archives).containsExactly("scowly-caper")
        assertThat(s.p2.archives).isEmpty()
    }

    @Test
    fun `lethal distraction is stopped by ward and lasts one turn`() {
        val warded = scenario { player1 { house(House.SHADOWS); hand("lethal-distraction", "whistling-darts") }; player2 { inPlay("troll") } }
        warded.p2.creature("troll").ward = true
        warded.play("lethal-distraction")
        warded.play("whistling-darts")
        assertThat(warded.p2.creature("troll").damage).isZero()
        assertThat(warded.p2.creature("troll").ward).isFalse()

        val later = scenario {
            player1 { house(House.SHADOWS); hand("lethal-distraction", "whistling-darts") }
            player2 { house(House.SHADOWS); inPlay("troll") }
        }
        later.play("lethal-distraction")
        later.endTurn()
        later.chooseHouse(House.SHADOWS)
        later.endTurn()
        later.play("whistling-darts", house = House.SHADOWS)
        assertThat(later.p2.creature("troll").damage).isEqualTo(1)
    }

    @Test
    fun `po's pixies pays captures from the common supply, unless the pool is empty`() {
        listOf(1 to 1, 0 to 0).forEach { (bank, captured) ->
            val s = scenario {
                player1 { house(House.SHADOWS); inPlay("umbra"); artifact("skeleton-key") }
                player2 { amber(bank); inPlay("po-s-pixies") }
            }
            s.action("skeleton-key")
            assertThat(s.p1.creature("umbra").capturedAmber).isEqualTo(captured)
            assertThat(s.p2.amber).isEqualTo(bank)
        }
    }

    @Test
    fun `an ether spider takes the amber stolen from po's pixies' common supply`() {
        val s = scenario {
            player1 { house(House.SHADOWS); amber(1); inPlay("umbra") }
            player2 { amber(1); inPlay("po-s-pixies"); inPlay("ether-spider") }
        }
        s.fight("umbra", "po-s-pixies")
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p2.creature("ether-spider").capturedAmber).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(1)
    }
}
