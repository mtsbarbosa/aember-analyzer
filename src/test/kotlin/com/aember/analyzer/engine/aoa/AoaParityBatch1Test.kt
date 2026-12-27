package com.aember.analyzer.engine.aoa

import com.aember.analyzer.domain.engine.ForgeRules
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.PlayCardAction
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.domain.engine.effects.EffectRegistry
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/**
 * keyteki specs of `test/server/cards/02-AoA`, the 40 AoA cards most used in the `aoa` pool.
 * Where keyteki prompts for a choice, the case is ported only if our fixed choice can make the same one.
 */
class AoaParityBatch1Test {

    private fun PlayerState.creature(id: String) = creatures.single { it.cardId == id }
    private fun Scenario.keyCost(p: PlayerState) = ForgeRules.keyCost(CoreCardLibrary.create(), game, p)

    /** Whether the action generator offers playing [id] now; the harness `play` itself does not check legality. */
    private fun Scenario.canPlay(id: String) =
        ActionGenerator(CoreCardLibrary.create()).generate(game).any { it is PlayCardAction && it.cardId == id }

    /** Passes the other player's turn and comes back, choosing [next] for the first player. */
    private fun Scenario.round(other: House, next: House) {
        endTurn(); chooseHouse(other); endTurn(); chooseHouse(next)
    }

    @Test
    fun `helper bot allows one non-logos card`() {
        val s = scenario { player1 { house(House.LOGOS); hand("helper-bot", "virtuous-works", "punch") } }
        s.play("helper-bot")
        assertThat(s.canPlay("virtuous-works")).isTrue()
        s.play("virtuous-works", house = House.LOGOS)
        assertThat(s.canPlay("punch")).isFalse()
    }

    @Test
    fun `helper bot allowances stack`() {
        val s = scenario { player1 { house(House.LOGOS); hand("helper-bot", "helper-bot", "virtuous-works", "punch") } }
        s.play("helper-bot")
        s.play("helper-bot")
        s.play("virtuous-works", house = House.LOGOS)
        assertThat(s.canPlay("punch")).isTrue()
    }

    @Test
    fun `helper bot does not carry over to the following turn`() {
        val s = scenario { player1 { house(House.LOGOS); hand("helper-bot", "virtuous-works") }; player2 { house(House.LOGOS) } }
        s.play("helper-bot")
        s.round(House.LOGOS, House.LOGOS)
        assertThat(s.canPlay("virtuous-works")).isFalse()
    }

    @Test
    fun `helper bot allowance is used up by a non-logos card of the active house`() {
        val s = scenario { player1 { house(House.DIS); hand("helper-bot", "shooler", "virtuous-works") } }
        s.play("helper-bot", house = House.DIS)
        s.play("shooler")
        assertThat(s.canPlay("virtuous-works")).isFalse()
    }

    @Test
    fun `archimedes archives destroyed neighbors`() {
        val s = scenario { player1 { house(House.DIS); inPlay("gub"); inPlay("archimedes"); inPlay("streke"); inPlay("krump"); hand("gateway-to-dis") } }
        s.play("gateway-to-dis")
        assertThat(s.p1.archives).containsExactlyInAnyOrder("gub", "streke")
        assertThat(s.p1.discard).contains("archimedes", "krump")
    }

    @Test
    fun `ronnie wristclocks steals by the opponent's amber`() {
        listOf(6 to 1, 7 to 2, 0 to 0).forEach { (amber, stolen) ->
            val s = scenario { player1 { house(House.SHADOWS); hand("ronnie-wristclocks") }; player2 { amber(amber) } }
            s.play("ronnie-wristclocks")
            assertThat(s.p1.amber).isEqualTo(stolen)
            assertThat(s.p2.amber).isEqualTo(amber - stolen)
        }
    }

    @Test
    fun `eyegor takes one of the top three and discards the others`() {
        val s = scenario { player1 { house(House.LOGOS); hand("eyegor"); deck("troll", "urchin", "titan-mechanic") } }
        s.play("eyegor")
        assertThat(s.p1.hand).hasSize(1)
        assertThat(s.p1.discard).hasSize(2)
    }

    @Test
    fun `professor sutterkin draws one per friendly logos creature`() {
        val s = scenario {
            player1 { house(House.LOGOS); inPlay("professor-sutterkin"); inPlay("pip-pip"); inPlay("troll"); artifact("memory-chip"); deck("hunting-witch", "krump", "bumpsy") }
            player2 { inPlay("dextre") }
        }
        s.reap("professor-sutterkin")
        assertThat(s.p1.hand).hasSize(2)
    }

    @Test
    fun `exhume cannot play an alpha creature after another card`() {
        val s = scenario { player1 { house(House.DIS); hand("gub", "exhume"); discard("bumblebird") } }
        s.play("gub")
        s.play("exhume")
        assertThat(s.p1.creatures.map { it.cardId }).doesNotContain("bumblebird")
        assertThat(s.p1.discard).contains("bumblebird")
    }

    @Test
    fun `sucker punch is archived only when it destroys`() {
        listOf("troll" to false, "lamindra" to true).forEach { (target, archived) ->
            val s = scenario { player1 { house(House.SHADOWS); hand("sucker-punch") }; player2 { inPlay(target) } }
            s.play("sucker-punch")
            assertThat("sucker-punch" in s.p1.archives).isEqualTo(archived)
            assertThat("sucker-punch" in s.p1.discard).isEqualTo(!archived)
        }
    }

    @Test
    fun `cutthroat research steals from 8 amber`() {
        listOf(8 to 3, 7 to 1).forEach { (amber, mine) ->
            val s = scenario { player1 { house(House.LOGOS); hand("cutthroat-research") }; player2 { amber(amber) } }
            s.play("cutthroat-research")
            assertThat(s.p1.amber).isEqualTo(mine)
        }
    }

    @Test
    fun `dusk chronicles draws behind, archives ahead, does nothing even`() {
        fun play(theirs: Int): PlayerState {
            val s = scenario {
                player1 { house(House.SHADOWS); amber(3); hand("dusk-chronicles", "urchin", "dodger"); deck("bumpsy", "krump") }
                player2 { amber(theirs) }
            }
            s.play("dusk-chronicles")
            return s.p1
        }
        assertThat(play(5).hand).hasSize(3)
        assertThat(play(3).archives).hasSize(1)
        assertThat(play(4).let { it.hand.size to it.archives.size }).isEqualTo(2 to 0)
    }

    @Test
    fun `not finished with you shuffles only creatures from our discard`() {
        val s = scenario {
            player1 { house(House.DIS); hand("not-finished-with-you"); discard("troll", "urchin", "pound") }
            player2 { discard("krump") }
        }
        s.play("not-finished-with-you")
        assertThat(s.p1.library).containsExactlyInAnyOrder("troll", "urchin")
        assertThat(s.p1.discard).contains("pound")
        assertThat(s.p2.discard).contains("krump")
    }

    @Test
    fun `poke draws only when it destroys`() {
        listOf("lamindra" to 1, "shooler" to 0).forEach { (target, drawn) ->
            val s = scenario { player1 { house(House.LOGOS); hand("poke"); deck("bumpsy") }; player2 { inPlay(target) } }
            s.play("poke")
            assertThat(s.p1.hand).hasSize(drawn)
        }
    }

    @Test
    fun `poke draws nothing when shadow self takes the damage`() {
        val s = scenario {
            player1 { house(House.LOGOS); hand("poke"); deck("bumpsy") }
            player2 { inPlay("shadow-self"); inPlay("urchin") }
        }
        s.play("poke") // aimed at the urchin; Shadow Self takes the damage and nothing dies
        assertThat(s.p2.creatures.map { it.cardId }).containsExactly("shadow-self", "urchin")
        assertThat(s.p1.hand).isEmpty()
    }

    @Test
    fun `zyx researcher archives nothing from empty piles`() {
        val s = scenario { player1 { house(House.LOGOS); hand("zyx-researcher") } }
        s.play("zyx-researcher")
        assertThat(s.p1.archives).isEmpty()
    }

    @Test
    fun `binding irons gives the opponent 3 chains`() {
        val s = scenario { player1 { house(House.DIS); hand("binding-irons") } }
        s.play("binding-irons")
        assertThat(s.p2.chains).isEqualTo(3)
    }

    @Test
    fun `cowfyne and bingle bangbang splash the neighbors before the fight`() {
        val c = scenario { player1 { house(House.BROBNAR); inPlay("cowfyne") }; player2 { inPlay("zorg"); inPlay("batdrone"); inPlay("dextre") } }
        c.fight("cowfyne", "batdrone")
        assertThat(c.p2.creature("zorg").damage).isEqualTo(2)
        val b = scenario {
            player1 { house(House.BROBNAR); inPlay("bingle-bangbang") }
            player2 { inPlay("bumpsy"); inPlay("krump"); inPlay("smaaash"); inPlay("troll") }
        }
        b.fight("bingle-bangbang", "smaaash")
        assertThat(b.p2.creature("bumpsy").damage).isZero()
        assertThat(b.p2.creature("troll").damage).isEqualTo(5)
    }

    @Test
    fun `groke takes an amber only when it survives the fight`() {
        listOf("nexus" to 1, "macis-asp" to 2).forEach { (target, left) ->
            val s = scenario { player1 { house(House.BROBNAR); inPlay("groke") }; player2 { amber(2); inPlay(target) } }
            s.fight("groke", target)
            assertThat(s.p2.amber).isEqualTo(left)
        }
    }

    @Test
    fun `hexpion archives itself and the top card`() {
        val s = scenario { player1 { house(House.LOGOS); inPlay("hexpion"); deck("bumpsy") }; player2 { inPlay("krump") } }
        s.fight("hexpion", "krump")
        assertThat(s.p1.archives).containsExactlyInAnyOrder("hexpion", "bumpsy")
    }

    @Test
    fun `life for a life destroys a friendly creature to deal 6`() {
        val s = scenario {
            player1 { house(House.SHADOWS); hand("life-for-a-life"); inPlay("dust-pixie"); inPlay("ancient-bear") }
            player2 { inPlay("tunk"); inPlay("troll") }
        }
        s.play("life-for-a-life")
        assertThat(s.p1.discard).contains("dust-pixie")
        assertThat(s.p2.creature("troll").damage).isEqualTo(6)
    }

    @Test
    fun `streke shrinks the opponent's hand only off the flank`() {
        fun refill(vararg line: String): Int {
            val s = scenario {
                player1 { house(House.DIS); line.forEach { inPlay(it) } }
                player2 { deck("bumpsy", "krump", "troll", "urchin", "dodger", "dextre", "mother") }
            }
            s.endTurn(); s.chooseHouse(House.BROBNAR); s.endTurn()
            return s.p2.hand.size
        }
        assertThat(refill("streke", "lamindra")).isEqualTo(6)
        assertThat(refill("lamindra", "streke", "troll")).isEqualTo(5)
    }

    @Test
    fun `swindle steals 3, is alpha and omega`() {
        val s = scenario { player1 { house(House.SHADOWS); hand("swindle", "urchin") }; player2 { amber(5) } }
        s.play("swindle")
        assertThat(s.p1.amber to s.p2.amber).isEqualTo(3 to 2)
        assertThat(s.game.endPhaseRightNow).isTrue() // Omega
        val poor = scenario { player1 { house(House.SHADOWS); hand("swindle") }; player2 { amber(1) } }
        poor.play("swindle")
        assertThat(poor.p1.amber to poor.p2.amber).isEqualTo(1 to 0)
        val late = scenario { player1 { house(House.SHADOWS); hand("urchin", "swindle") }; player2 { amber(5) } }
        late.play("urchin")
        assertThat(late.canPlay("swindle")).isFalse()
    }

    @Test
    fun `aubade captures 3 and discards 1 on reap`() {
        val s = scenario { player1 { house(House.SANCTUM); hand("aubade-the-grim") }; player2 { amber(5) } }
        s.play("aubade-the-grim")
        assertThat(s.p2.amber).isEqualTo(2)
        s.round(House.SHADOWS, House.SANCTUM)
        s.reap("aubade-the-grim")
        assertThat(s.p1.creature("aubade-the-grim").capturedAmber).isEqualTo(2)
        assertThat(s.p1.amber).isEqualTo(1)
    }

    @Test
    fun `binate rupture doubles both pools`() {
        val s = scenario { player1 { house(House.LOGOS); amber(2); hand("binate-rupture") }; player2 { amber(2) } }
        s.play("binate-rupture")
        assertThat(s.p1.amber to s.p2.amber).isEqualTo(4 to 4)
    }

    @Test
    fun `brammo damages enemy flank creatures`() {
        val s = scenario { player1 { house(House.BROBNAR); hand("brammo") }; player2 { inPlay("mother"); inPlay("batdrone"); inPlay("dextre") } }
        s.play("brammo")
        assertThat(s.p2.creature("mother").damage).isEqualTo(2)
        assertThat(s.p2.creature("batdrone").damage).isZero()
        val one = scenario { player1 { house(House.BROBNAR); hand("brammo") }; player2 { inPlay("mother") } }
        one.play("brammo")
        assertThat(one.p2.creature("mother").damage).isEqualTo(2)
    }

    @Test
    fun `gamgee steals only when behind`() {
        val s = scenario { player1 { house(House.SHADOWS); amber(3); inPlay("gamgee") }; player2 { amber(5) } }
        s.reap("gamgee")
        assertThat(s.p1.amber to s.p2.amber).isEqualTo(5 to 4)
        val even = scenario { player1 { house(House.SHADOWS); amber(4); inPlay("gamgee") }; player2 { amber(5) } }
        even.reap("gamgee")
        assertThat(even.p1.amber to even.p2.amber).isEqualTo(5 to 5)
    }

    @Test
    fun `jargogle plays its card when destroyed on our turn`() {
        val s = scenario { player1 { house(House.LOGOS); hand("jargogle", "binding-irons") }; player2 { inPlay("troll") } }
        s.play("jargogle")
        s.p1.creature("jargogle").exhausted = false
        s.fight("jargogle", "troll")
        assertThat(s.p2.chains).isEqualTo(3)
        assertThat(s.p1.discard).contains("binding-irons", "jargogle")
    }

    @Test
    fun `jargogle archives its card when destroyed by the opponent`() {
        val s = scenario { player1 { house(House.LOGOS); hand("jargogle", "binding-irons") }; player2 { inPlay("troll"); inPlay("bumpsy") } }
        s.play("jargogle")
        s.endTurn(); s.chooseHouse(House.BROBNAR)
        s.fight("troll", "jargogle") // uses up Elusive
        s.fight("bumpsy", "jargogle")
        assertThat(s.p1.archives).contains("binding-irons")
    }

    @Test
    fun `jargogle discards an alpha card instead of playing it`() {
        val s = scenario { player1 { house(House.LOGOS); hand("jargogle", "bumblebird") }; player2 { inPlay("troll") } }
        s.play("jargogle")
        s.p1.creature("jargogle").exhausted = false
        s.fight("jargogle", "troll")
        assertThat(s.p1.discard).contains("bumblebird")
    }

    @Test
    fun `lion bautrem gives its neighbors 2 power`() {
        val s = scenario {
            player1 { house(House.UNTAMED); hand("dust-pixie"); inPlay("bigtwig"); inPlay("niffle-ape"); inPlay("lion-bautrem"); inPlay("witch-of-the-eye") }
        }
        s.play("dust-pixie")
        assertThat(s.p1.creature("niffle-ape").power).isEqualTo(5)
        assertThat(s.p1.creature("witch-of-the-eye").power).isEqualTo(5)
        assertThat(s.p1.creature("bigtwig").power).isEqualTo(7)
    }

    @Test
    fun `lollop deals damage only when attacking`() {
        val s = scenario { player1 { house(House.BROBNAR); inPlay("lollop-the-titanic") }; player2 { inPlay("batdrone") } }
        s.endTurn(); s.chooseHouse(House.LOGOS)
        s.fight("batdrone", "lollop-the-titanic")
        assertThat(s.p2.creature("batdrone").damage).isZero()
        assertThat(s.p1.creature("lollop-the-titanic").damage).isEqualTo(2)
    }

    @Test
    fun `throwing stars gives amber for each creature destroyed`() {
        val s = scenario { player1 { house(House.SHADOWS); hand("throwing-stars") }; player2 { inPlay("bad-penny") } }
        s.play("throwing-stars")
        assertThat(s.p1.amber).isEqualTo(1)
    }

    @Test
    fun `throwing stars gives no amber when armageddon cloak saves the creature`() {
        val s = scenario {
            player1 { house(House.SANCTUM); inPlay("lamindra"); hand("armageddon-cloak") }
            player2 { hand("throwing-stars") }
        }
        s.play("armageddon-cloak", target = s.p1.creature("lamindra").instanceId)
        s.endTurn(); s.chooseHouse(House.SHADOWS)
        val before = s.p2.amber
        s.play("throwing-stars")
        assertThat(s.p1.creatures.map { it.cardId }).contains("lamindra")
        assertThat(s.p2.amber).isEqualTo(before)
    }

    @Test
    fun `unlocked gateway destroys every creature`() {
        val s = scenario { player1 { house(House.DIS); hand("unlocked-gateway"); inPlay("troll") }; player2 { inPlay("krump"); inPlay("bumpsy") } }
        s.play("unlocked-gateway")
        assertThat(s.p1.creatures + s.p2.creatures).isEmpty()
        assertThat(s.game.endPhaseRightNow).isTrue()
    }

    @Test
    fun `yurk discards a card of our own hand`() {
        val s = scenario { player1 { house(House.DIS); hand("yurk", "dust-pixie") }; player2 { hand("batdrone") } }
        s.play("yurk")
        assertThat(s.p1.discard).contains("dust-pixie")
        assertThat(s.p2.hand).contains("batdrone")
    }

    @Test
    fun `brend gives an amber on play and steals 3 when destroyed`() {
        val s = scenario { player1 { house(House.SHADOWS); hand("brend-the-fanatic", "life-for-a-life") }; player2 { amber(5) } }
        s.play("brend-the-fanatic")
        assertThat(s.p2.amber).isEqualTo(6)
        s.play("life-for-a-life")
        assertThat(s.p1.amber to s.p2.amber).isEqualTo(4 to 3)
    }

    @Test
    fun `cull the weak destroys the least powerful enemy`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("lamindra"); hand("cull-the-weak") }
            player2 { inPlay("dextre"); inPlay("mother"); inPlay("batdrone") }
        }
        s.play("cull-the-weak")
        assertThat(s.p2.creatures.map { it.cardId }).containsExactly("dextre", "mother")
    }

    @Test
    fun `dharna gains per damaged friend and heals on reap`() {
        val s = scenario {
            player1 { house(House.UNTAMED); hand("dharna"); inPlay("tunk", damage = 3); inPlay("flaxia", damage = 3) }
            player2 { inPlay("batdrone", damage = 1) }
        }
        s.play("dharna")
        assertThat(s.p1.amber).isEqualTo(2)
        s.p1.creature("dharna").exhausted = false
        s.reap("dharna")
        assertThat(s.p1.creatures.sumOf { it.damage }).isEqualTo(4)
    }

    @Test
    fun `duskwitch ends the turn and readies only our creatures`() {
        val s = scenario { player1 { house(House.UNTAMED); hand("duskwitch", "dust-pixie") }; player2 { hand("hunting-witch") } }
        s.play("duskwitch")
        assertThat(s.p1.creature("duskwitch").exhausted).isFalse()
        assertThat(s.game.endPhaseRightNow).isTrue()
        s.endTurn(); s.chooseHouse(House.UNTAMED)
        s.play("hunting-witch")
        assertThat(s.p2.creature("hunting-witch").exhausted).isTrue()
    }

    @Test
    fun `eureka gains 2 and archives two random cards`() {
        val s = scenario { player1 { house(House.LOGOS); amber(1); hand("eureka", "dextre", "archimedes", "mother", "foggify", "mimicry") } }
        s.play("eureka")
        assertThat(s.p1.archives).hasSize(2)
        assertThat(s.p1.hand).hasSize(3)
        assertThat(s.p1.amber).isEqualTo(4)
    }

    @Test
    fun `furtive investors gains per opponent key only when behind after the bonus`() {
        data class Case(val mine: Int, val theirs: Int, val keys: Int, val expected: Int)
        listOf(Case(3, 5, 0, 4), Case(5, 3, 1, 6), Case(3, 5, 1, 5), Case(3, 5, 2, 6), Case(4, 5, 2, 5), Case(5, 3, 0, 6), Case(5, 3, 2, 6)).forEach { c ->
            val s = scenario { player1 { house(House.SHADOWS); amber(c.mine); hand("furtive-investors") }; player2 { amber(c.theirs); keys(c.keys) } }
            s.play("furtive-investors")
            assertThat(s.p1.amber).describedAs("$c").isEqualTo(c.expected)
        }
    }

    @Test
    fun `grump buggy raises each key cost by the other side's big creatures`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("grump-buggy"); inPlay("troll"); inPlay("bumpsy"); inPlay("smaaash"); inPlay("brammo") }
            player2 { inPlay("baron-mengevin"); inPlay("troll"); inPlay("dextre") }
        }
        assertThat(s.keyCost(s.p1) to s.keyCost(s.p2)).isEqualTo(8 to 9)
    }

    @Test
    fun `healing blast gains only from 4 damage healed`() {
        listOf(5 to 3, 3 to 1).forEach { (damage, amber) ->
            val s = scenario { player1 { house(House.SANCTUM); hand("healing-blast"); inPlay("zorg", damage = damage) } }
            s.play("healing-blast")
            assertThat(s.p1.creature("zorg").damage).isZero()
            assertThat(s.p1.amber).isEqualTo(amber)
        }
    }

    @Test
    fun `lamindra gives only its neighbors elusive`() {
        val s = scenario { player1 { house(House.SHADOWS); hand("bad-penny", "lamindra", "umbra", "redlock") } }
        listOf("bad-penny", "lamindra", "umbra", "redlock").forEach { s.play(it) }
        assertThat(s.p1.creature("bad-penny").keywords).containsKey("elusive")
        assertThat(s.p1.creature("umbra").keywords).containsKey("elusive")
        assertThat(s.p1.creature("redlock").keywords).doesNotContainKey("elusive")
    }

    @Test
    fun `memory chip archives a card after choosing logos only`() {
        listOf(House.LOGOS to 1, House.BROBNAR to 0).forEach { (house, archived) ->
            val s = scenario { player1 { house(House.LOGOS); hand("troll"); artifact("memory-chip") } }
            s.round(House.SHADOWS, house)
            assertThat(s.p1.archives).hasSize(archived)
        }
    }

    @Test
    fun `helper bot allowance is not used up by wild wormhole`() {
        val s = scenario { player1 { house(House.LOGOS); hand("helper-bot", "wild-wormhole", "punch"); deck("virtuous-works") } }
        s.play("helper-bot")
        s.play("wild-wormhole")
        assertThat(s.p1.discard).contains("virtuous-works")
        assertThat(s.canPlay("punch")).isTrue()
    }

    @Test
    fun `archimedes archives only the immediate neighbors damaged to death`() {
        val s = scenario {
            player1 { house(House.SHADOWS); hand("whistling-darts") }
            player2 {
                inPlay("jargogle"); inPlay("tantadlin"); inPlay("helper-bot", damage = 1); inPlay("archimedes")
                inPlay("harland-mindlock"); inPlay("gub", damage = 4)
            }
        }
        s.play("whistling-darts")
        assertThat(s.p2.archives).containsExactlyInAnyOrder("helper-bot", "harland-mindlock")
        assertThat(s.p2.discard).contains("gub")
    }

    @Test
    fun `archimedes still archives its neighbors when it dies itself`() {
        val s = scenario {
            player1 { house(House.SHADOWS); hand("whistling-darts") }
            player2 { inPlay("helper-bot", damage = 1); inPlay("archimedes", damage = 1); inPlay("harland-mindlock"); inPlay("gub") }
        }
        s.play("whistling-darts")
        assertThat(s.p2.archives).containsExactlyInAnyOrder("helper-bot", "harland-mindlock")
        assertThat(s.p2.discard).contains("archimedes")
    }

    @Test
    fun `exhume fizzles on an alpha creature as the first play too`() {
        val s = scenario { player1 { house(House.DIS); hand("exhume"); discard("bumblebird") } }
        s.play("exhume")
        assertThat(s.p1.creatures).isEmpty()
        assertThat(s.p1.discard).contains("bumblebird")
    }

    @Test
    fun `zyx researcher archives the top card of the deck`() {
        val s = scenario { player1 { house(House.LOGOS); hand("zyx-researcher"); deck("troll"); discard("lamindra") } }
        s.play("zyx-researcher")
        assertThat(s.p1.archives).containsExactly("troll")
        assertThat(s.p1.discard).contains("lamindra")
    }

    @Test
    fun `a controlled hexpion goes to its owner's archives`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("troll"); inPlay("hexpion"); deck("bumpsy") }
            player2 { house(House.DIS); hand("collar-of-subordination"); deck("krump", "urchin", "dodger", "dextre", "mother", "bumpsy", "troll", "shooler") }
        }
        s.endTurn(); s.chooseHouse(House.DIS)
        s.play("collar-of-subordination", target = s.p1.creature("hexpion").instanceId)
        s.endTurn(); s.chooseHouse(House.BROBNAR)
        s.fight("troll", "hexpion")
        assertThat(s.p1.archives).containsExactly("hexpion")
        assertThat(s.p2.archives).hasSize(1)
    }

    @Test
    fun `jargogle plays an omega card after fighting and the turn ends`() {
        val s = scenario { player1 { house(House.LOGOS); hand("jargogle", "duskwitch") }; player2 { inPlay("troll") } }
        s.play("jargogle")
        s.p1.creature("jargogle").exhausted = false
        s.fight("jargogle", "troll")
        assertThat(s.p1.creature("duskwitch").exhausted).isFalse()
        assertThat(s.game.endPhaseRightNow).isTrue()
    }

    @Test
    fun `lollop deals its damage when it attacks`() {
        val s = scenario { player1 { house(House.BROBNAR); inPlay("lollop-the-titanic") }; player2 { inPlay("batdrone") } }
        s.fight("lollop-the-titanic", "batdrone")
        assertThat(s.p2.creatures).isEmpty()
        assertThat(s.p1.creature("lollop-the-titanic").damage).isEqualTo(2)
    }

    @Test
    fun `grump buggy follows the creatures in play`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("grump-buggy"); inPlay("troll"); inPlay("bumpsy"); inPlay("smaaash"); inPlay("brammo") }
            player2 { inPlay("troll"); inPlay("dextre") }
        }
        assertThat(s.keyCost(s.p1) to s.keyCost(s.p2)).isEqualTo(7 to 9)
        s.p1.creatures.removeIf { it.cardId == "troll" }
        // The key-cost modifier is re-derived when the engine settles the state; a direct mutation
        // (which keyteki does through its own recompute) needs the explicit re-evaluation here.
        EffectRegistry.recalculate(CoreCardLibrary.create(), s.game)
        assertThat(s.keyCost(s.p1) to s.keyCost(s.p2)).isEqualTo(7 to 8)
        s.p1.creature("brammo").basePower += 1
        // Effective power is re-derived from the base by the re-evaluation above; the count of
        // power-5+ creatures follows, which is what the buggy's dynamic modifier reads.
        EffectRegistry.recalculate(CoreCardLibrary.create(), s.game)
        assertThat(s.keyCost(s.p2)).isEqualTo(9)
    }

    @Test
    fun `throwing stars counts only the creature that dies past a ward`() {
        val s = scenario {
            player1 { house(House.SHADOWS); hand("throwing-stars") }
            player2 { inPlay("bad-penny"); inPlay("dust-pixie") }
        }
        s.p2.creature("dust-pixie").ward = true
        s.play("throwing-stars")
        assertThat(s.p1.amber).isEqualTo(1)
    }

    @Test
    fun `duskwitch readies everything we play later in the turn it survives`() {
        val s = scenario { player1 { house(House.UNTAMED); hand("duskwitch", "hunting-witch", "dust-pixie") } }
        s.play("duskwitch")
        s.round(House.LOGOS, House.UNTAMED)
        s.play("hunting-witch")
        s.play("dust-pixie")
        assertThat(s.p1.creature("hunting-witch").exhausted).isFalse()
        assertThat(s.p1.creature("dust-pixie").exhausted).isFalse()
    }

    @Test
    fun `duskwitch ends the turn even when autocannon kills it`() {
        val s = scenario {
            player1 { house(House.UNTAMED); hand("witch-of-the-eye", "duskwitch") }
            player2 { artifact("autocannon") }
        }
        s.play("witch-of-the-eye")
        s.play("duskwitch")
        assertThat(s.p1.discard).contains("duskwitch")
        assertThat(s.game.endPhaseRightNow).isTrue()
    }

    @Test
    fun `lamindra gives a new neighbor elusive when one is destroyed`() {
        val s = scenario {
            player1 { house(House.SHADOWS); inPlay("bad-penny"); inPlay("lamindra"); inPlay("umbra"); inPlay("redlock") }
            player2 { house(House.UNTAMED); inPlay("halacor"); inPlay("snufflegator") }
        }
        s.endTurn(); s.chooseHouse(House.SANCTUM)
        s.fight("halacor", "umbra") // uses up Elusive
        s.fight("snufflegator", "umbra", house = House.UNTAMED)
        assertThat(s.p1.creatures.map { it.cardId }).doesNotContain("umbra")
        assertThat(s.p1.creature("redlock").keywords).containsKey("elusive")
    }

}
