package com.aember.analyzer.engine.aoa

import com.aember.analyzer.domain.engine.ForgeRules
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.FightUse
import com.aember.analyzer.domain.engine.action.PlayCardAction
import com.aember.analyzer.domain.engine.action.ReapUse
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
 * keyteki specs of `test/server/cards/02-AoA`, parity batch 2 (the next 40 cards by use in the `aoa` pool).
 * Where keyteki prompts for a choice, the case is ported only if our fixed choice can make the same one.
 */
class AoaParityBatch2Test {

    private fun PlayerState.creature(id: String) = creatures.single { it.cardId == id }
    private fun Scenario.keyCost(p: PlayerState) = ForgeRules.keyCost(CoreCardLibrary.create(), game, p)
    private fun Scenario.actions() = ActionGenerator(CoreCardLibrary.create()).generate(game)

    private fun Scenario.action(id: String) = useAbility(id, CoreCardLibrary.create().scriptFor(id).actionAbilities().single())

    /** What the generator lets the creature [id] of the active player do now. */
    private fun Scenario.uses(id: String): List<Any> {
        val instance = game.activePlayer().creature(id).instanceId
        return actions().filterIsInstance<UseCreatureAction>().filter { it.instanceId == instance }.map { it.useType }
    }

    // archimedes
    @Test
    fun `archimedes archives a single destroyed neighbor`() {
        val s = scenario { player1 { house(House.DIS); inPlay("krump"); inPlay("streke"); inPlay("archimedes"); hand("hand-of-dis") } }
        s.play("hand-of-dis")
        assertThat(s.p1.archives).containsExactly("streke")
    }

    @Test
    fun `archimedes archives only immediate neighbors of the creatures that die`() {
        val s = scenario {
            player1 { house(House.SHADOWS); inPlay("lamindra"); hand("whistling-darts") }
            player2 { listOf("jargogle", "tantadlin", "helper-bot", "archimedes", "harland-mindlock", "gub").forEach { inPlay(it) } }
        }
        s.play("whistling-darts")
        assertThat(s.p2.archives).containsExactlyInAnyOrder("helper-bot", "harland-mindlock")
        assertThat(s.p2.discard).contains("gub")
    }

    // standardized-testing
    @Test
    fun `standardized testing destroys every creature of the highest and lowest power`() {
        val s = scenario {
            player1 { house(House.LOGOS); hand("standardized-testing"); inPlay("troll"); inPlay("urchin"); inPlay("magda-the-rat") }
            player2 { inPlay("groggins"); inPlay("lamindra"); inPlay("bumpsy") }
        }
        s.play("standardized-testing")
        assertThat(s.p1.creatures.map { it.cardId }).containsExactly("magda-the-rat")
        assertThat(s.p2.creatures.map { it.cardId }).containsExactly("bumpsy")
    }

    @Test
    fun `standardized testing does nothing without creatures`() {
        val s = scenario { player1 { house(House.LOGOS); hand("standardized-testing") } }
        s.play("standardized-testing")
        assertThat(s.p1.discard).contains("standardized-testing")
    }

    // jargogle
    @Test
    fun `jargogle plays the card under it when it dies on your turn`() {
        val s = scenario {
            player1 { house(House.LOGOS); hand("jargogle", "library-access") }
            player2 { inPlay("troll") }
        }
        s.play("jargogle")
        s.p1.creature("jargogle").exhausted = false
        s.fight("jargogle", "troll")
        assertThat(s.p1.purged).contains("library-access")
    }

    @Test
    fun `jargogle archives the card under it when it dies on the opponent's turn`() {
        val s = scenario {
            player1 { house(House.LOGOS); hand("jargogle", "binding-irons") }
            player2 { house(House.BROBNAR); inPlay("troll"); inPlay("krump") }
        }
        s.play("jargogle")
        s.endTurn()
        // Jargogle is elusive: the first attack only uses that up.
        s.fight("troll", "jargogle", house = House.BROBNAR)
        s.fight("krump", "jargogle")
        assertThat(s.p1.archives).containsExactly("binding-irons")
    }

    @Test
    fun `jargogle discards an alpha card it cannot play`() {
        val s = scenario {
            player1 { house(House.LOGOS); hand("jargogle", "bumblebird") }
            player2 { inPlay("troll") }
        }
        s.play("jargogle")
        s.p1.creature("jargogle").exhausted = false
        s.fight("jargogle", "troll")
        assertThat(s.p1.discard).contains("bumblebird", "jargogle")
    }

    @Test
    fun `jargogle with two cards underneath plays one and discards the other`() {
        val s = scenario {
            player1 { house(House.LOGOS); hand("jargogle", "library-access") }
            player2 { inPlay("troll") }
        }
        s.play("jargogle")
        val jargogle = s.p1.creature("jargogle")
        jargogle.beneathCardIds.add("virtuous-works")
        jargogle.exhausted = false
        s.fight("jargogle", "troll")
        // Virtuous Works is worth more to play (3 amber pips); Library Access is discarded unplayed.
        assertThat(s.p1.amber).isEqualTo(3)
        assertThat(s.p1.discard).contains("virtuous-works", "library-access")
        assertThat(s.p1.purged).isEmpty()
    }

    // misery-exploit
    @Test
    fun `misery exploit counts damaged enemy creatures only`() {
        val s = scenario {
            player1 { house(House.DIS); hand("misery-exploit"); inPlay("troll", damage = 3) }
            player2 { inPlay("krump", damage = 3); inPlay("bumpsy", damage = 1); inPlay("groggins") }
        }
        s.play("misery-exploit")
        // 2 damaged enemies; the card has no amber pip.
        assertThat(s.p1.amber).isEqualTo(2)
    }

    // proclamation-346e
    @Test
    fun `proclamation raises the key cost until the opponent has three houses`() {
        listOf(listOf<String>() to 8, listOf("murmook", "urchin", "bulwark") to 6, listOf("murmook", "bulwark") to 8).forEach { (board, cost) ->
            val s = scenario {
                player1 { house(House.DIS); artifact("proclamation-346e") }
                player2 { board.forEach { inPlay(it) } }
            }
            s.p1.amber = 0
            assertThat(s.keyCost(s.p2)).describedAs("$board").isEqualTo(cost)
        }
    }

    // rustgnawer
    @Test
    fun `rustgnawer destroys an artifact and gains its amber bonus`() {
        val s = scenario {
            player1 { house(House.UNTAMED); amber(1); inPlay("rustgnawer") }
            player2 { artifact("screechbomb"); artifact("grump-buggy"); inPlay("nexus") }
        }
        s.fight("rustgnawer", "nexus")
        assertThat(s.p2.artifacts.map { it.cardId }).containsExactly("screechbomb")
        assertThat(s.p1.amber).isEqualTo(2)
    }

    // smite
    @Test
    fun `smite fights and damages the neighbors of the creature attacked`() {
        val s = scenario {
            player1 { house(House.SANCTUM); hand("smite"); inPlay("sequis") }
            player2 { inPlay("murmook"); inPlay("mighty-tiger"); inPlay("troll") }
        }
        s.play("smite")
        assertThat(s.p1.creature("sequis").exhausted).isTrue()
        assertThat(s.p2.creatures.sumOf { it.damage }).isGreaterThan(0)
    }

    @Test
    fun `smite removes a stun`() {
        val s = scenario { player1 { house(House.SANCTUM); hand("smite"); inPlay("sequis", stunned = true) }; player2 { inPlay("troll") } }
        s.play("smite")
        assertThat(s.p1.creature("sequis").stun).isFalse()
        assertThat(s.p2.creature("troll").damage).isZero()
    }

    // tezmal
    @Test
    fun `tezmal stops the opponent from choosing a house for one turn`() {
        val s = scenario { player1 { house(House.DIS); inPlay("tezmal") }; player2 { inPlay("doc-bookton"); inPlay("shooler"); inPlay("troll") } }
        s.reap("tezmal")
        assertThat(s.p2.deniedHousesNextTurn).isNotEmpty()
    }

    // whistling-darts
    @Test
    fun `whistling darts damages each enemy creature`() {
        val s = scenario {
            player1 { house(House.SHADOWS); hand("whistling-darts"); inPlay("troll") }
            player2 { inPlay("krump"); inPlay("bumpsy"); inPlay("lamindra", damage = 0) }
        }
        s.play("whistling-darts")
        assertThat(s.p1.creature("troll").damage).isZero()
        assertThat(s.p2.creature("krump").damage).isEqualTo(1)
        assertThat(s.p2.creature("bumpsy").damage).isEqualTo(1)
    }

    // yantzee-gang
    @Test
    fun `yantzee gang steals one amber, or nothing from an empty pool`() {
        listOf(3 to 1, 0 to 0).forEach { (amber, stolen) ->
            val s = scenario { player1 { house(House.SHADOWS); inPlay("yantzee-gang") }; player2 { amber(amber) } }
            s.action("yantzee-gang")
            assertThat(s.p1.amber).isEqualTo(stolen)
            assertThat(s.p2.amber).isEqualTo(amber - stolen)
        }
    }

    // backup-copy
    @Test
    fun `backup copy puts its destroyed host on top of the deck`() {
        val s = scenario { player1 { house(House.LOGOS); inPlay("batdrone"); hand("backup-copy", "positron-bolt"); deck("krump") } }
        s.play("backup-copy", target = s.p1.creature("batdrone").instanceId)
        s.play("positron-bolt")
        assertThat(s.p1.library.first()).isEqualTo("batdrone")
        assertThat(s.p1.discard).doesNotContain("batdrone")
    }

    // bordan-the-redeemed
    @Test
    fun `bordan captures two`() {
        val s = scenario { player1 { house(House.SANCTUM); inPlay("bordan-the-redeemed") }; player2 { amber(5) } }
        s.action("bordan-the-redeemed")
        assertThat(s.p1.creature("bordan-the-redeemed").capturedAmber).isEqualTo(2)
        assertThat(s.p2.amber).isEqualTo(3)
    }

    // drummernaut
    @Test
    fun `drummernaut returns another friendly giant on reap`() {
        val s = scenario { player1 { house(House.BROBNAR); inPlay("drummernaut"); inPlay("troll"); inPlay("tunk") } }
        s.reap("drummernaut")
        assertThat(s.p1.hand).containsExactly("troll")
    }

    // foozle
    @Test
    fun `foozle gains an extra amber only after an enemy creature was destroyed`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("bumpsy"); inPlay("foozle"); inPlay("foozle") }
            player2 { inPlay("selwyn-the-fence") }
        }
        s.reap("foozle")
        assertThat(s.p1.amber).isEqualTo(1)
        s.fight("bumpsy", "selwyn-the-fence")
        s.p1.creatures.last().exhausted = false
        val before = s.p1.amber
        // The harness reaps the first creature with that id: put the ready Foozle first.
        val line = s.p1.creatures
        line.add(0, line.removeAt(line.lastIndex))
        s.reap("foozle")
        assertThat(s.p1.amber).isEqualTo(before + 2)
    }

    // groggins
    @Test
    fun `groggins can only fight flank creatures`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("groggins") }
            player2 { inPlay("bigtwig"); inPlay("niffle-ape"); inPlay("lion-bautrem"); inPlay("witch-of-the-eye") }
        }
        s.chooseHouse(House.BROBNAR)
        val targets = s.uses("groggins").filterIsInstance<FightUse>().map { use -> s.p2.creatures.single { it.instanceId == use.targetInstanceId }.cardId }
        assertThat(targets).containsExactlyInAnyOrder("bigtwig", "witch-of-the-eye")
    }

    // gub
    @Test
    fun `gub gets power and taunt off the flank`() {
        val s = scenario { player1 { house(House.MARS); inPlay("gub"); hand("zorg", "mindwarper") } }
        s.play("zorg", flank = 0)
        assertThat(s.p1.creature("gub").power).isEqualTo(1)
        s.play("mindwarper")
        assertThat(s.p1.creature("gub").power).isEqualTo(6)
        assertThat(s.p1.creature("gub").keywords).containsKey(Keyword.TAUNT.name.lowercase())
    }

    // into-the-fray
    @Test
    fun `into the fray readies a brobnar creature after each fight`() {
        val s = scenario {
            player1 { house(House.BROBNAR); hand("into-the-fray"); inPlay("troll"); inPlay("tunk") }
            player2 { inPlay("batdrone"); inPlay("lamindra"); inPlay("dextre") }
        }
        s.play("into-the-fray")
        s.fight("troll", "batdrone")
        assertThat(s.p1.creature("troll").exhausted).isFalse()
        s.fight("troll", "dextre")
        assertThat(s.p1.creature("troll").exhausted).isFalse()
    }

    // knoxx
    @Test
    fun `knoxx gets three power per neighbor`() {
        val s = scenario { player1 { house(House.UNTAMED); inPlay("knoxx"); hand("flaxia", "rustgnawer") } }
        s.chooseHouse(House.UNTAMED)
        val base = s.p1.creature("knoxx").power
        assertThat(base).isEqualTo(3)
        s.play("flaxia", flank = 0)
        assertThat(s.p1.creature("knoxx").power).isEqualTo(6)
        s.play("rustgnawer")
        assertThat(s.p1.creature("knoxx").power).isEqualTo(9)
    }

    // little-rapscal
    @Test
    fun `little rapscal forces creatures that can fight to fight`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("little-rapscal"); inPlay("troll"); inPlay("valdr") }
            player2 { inPlay("umbra") }
        }
        s.chooseHouse(House.BROBNAR)
        assertThat(s.uses("troll")).isNotEmpty().allMatch { it is FightUse }
        s.fight("troll", "umbra")
        assertThat(s.uses("valdr")).contains(ReapUse)
    }

    @Test
    fun `little rapscal does not stop reaping when nobody can fight`() {
        val s = scenario { player1 { house(House.BROBNAR); inPlay("little-rapscal"); inPlay("troll") }; player2 { inPlay("umbra") } }
        s.chooseHouse(House.BROBNAR)
        s.p1.cannotFightNextTurn = true
        assertThat(s.uses("troll")).contains(ReapUse)
    }

    @Test
    fun `little rapscal stops an omni ability of a creature that can fight`() {
        val s = scenario { player1 { house(House.BROBNAR); inPlay("little-rapscal"); inPlay("tunk") }; player2 { inPlay("umbra") } }
        s.chooseHouse(House.BROBNAR)
        assertThat(s.actions().filterIsInstance<UseCreatureAction>()).allMatch { it.useType is FightUse }
    }

    // murkens
    @Test
    fun `murkens plays the top card of the opponent's deck, which stays theirs`() {
        val s = scenario { player1 { house(House.SHADOWS); hand("murkens") }; player2 { deck("troll") } }
        s.play("murkens")
        val troll = s.p1.creature("troll")
        assertThat(troll.ownerIndex).isEqualTo(1)
    }

    @Test
    fun `an action played by murkens goes to its owner's discard`() {
        val s = scenario { player1 { house(House.SHADOWS); hand("murkens") }; player2 { deck("virtuous-works") } }
        s.play("murkens")
        assertThat(s.p2.discard).contains("virtuous-works")
        assertThat(s.p1.discard).doesNotContain("virtuous-works")
        assertThat(s.p1.amber).isEqualTo(3)
    }

    @Test
    fun `murkens plays a card from the opponent's archives`() {
        val s = scenario { player1 { house(House.SHADOWS); hand("murkens") }; player2 { archives("krump") } }
        s.play("murkens")
        assertThat(s.p1.creature("krump").ownerIndex).isEqualTo(1)
        assertThat(s.p2.archives).isEmpty()
    }

    @Test
    fun `murkens returns our own abducted creature to hand`() {
        val s = scenario { player1 { house(House.SHADOWS); hand("murkens") }; player2 { archives("infurnace") } }
        s.p2.abductedCardIds.add("infurnace")
        s.play("murkens")
        assertThat(s.p1.hand).containsExactly("infurnace")
        assertThat(s.p1.creatures.map { it.cardId }).containsExactly("murkens")
    }

    // panpaca-anga
    @Test
    fun `panpaca anga buffs only friendly creatures to its right`() {
        val s = scenario {
            player1 { house(House.UNTAMED); listOf("troll", "urchin", "panpaca-anga", "lamindra", "bumpsy").forEach { inPlay(it) } }
            player2 { inPlay("krump"); inPlay("bumblebird") }
        }
        s.chooseHouse(House.UNTAMED)
        assertThat(s.p1.creatures.map { it.power }).containsExactly(8, 1, 5, 3, 7)
        assertThat(s.p2.creatures.map { it.power }).containsExactly(6, 1)
    }

    // pip-pip
    @Test
    fun `pip-pip stuns enemy creatures after they reap`() {
        val s = scenario { player1 { house(House.LOGOS); inPlay("pip-pip"); inPlay("troll") }; player2 { house(House.BROBNAR); inPlay("krump") } }
        s.reap("pip-pip")
        assertThat(s.p1.creature("pip-pip").stun).isFalse()
        s.endTurn()
        s.reap("krump", house = House.BROBNAR)
        assertThat(s.p2.creature("krump").stun).isTrue()
    }

    // pound
    @Test
    fun `pound splashes the only neighbor of a flank creature`() {
        val s = scenario { player1 { house(House.BROBNAR); hand("pound") }; player2 { inPlay("troll"); inPlay("krump"); inPlay("bumpsy") } }
        s.play("pound")
        assertThat(s.p2.creatures.map { it.damage }).containsExactly(2, 1, 0)
    }

    // redlock
    @Test
    fun `redlock pays only when no creature was played`() {
        val played = scenario { player1 { house(House.DIS); amber(2); inPlay("redlock"); hand("faygin") } }
        played.play("faygin")
        played.endTurn()
        assertThat(played.p1.amber).isEqualTo(2)

        val idle = scenario { player1 { house(House.SHADOWS); amber(2); inPlay("redlock") } }
        idle.chooseHouse(House.SHADOWS)
        idle.endTurn()
        assertThat(idle.p1.amber).isEqualTo(3)
    }

    // seismo-entangler
    @Test
    fun `seismo entangler stops the opponent's creatures of a house from reaping`() {
        val s = scenario {
            player1 { house(House.LOGOS); artifact("seismo-entangler"); inPlay("dextre") }
            player2 { house(House.LOGOS); inPlay("bumpsy"); inPlay("batdrone") }
        }
        s.action("seismo-entangler")
        val banned = s.p2.cannotReapHouseNextTurn!!
        assertThat(s.uses("dextre")).contains(ReapUse)
        s.endTurn()
        s.chooseHouse(banned)
        val creature = s.p2.creatures.first { it.house == banned }.cardId
        assertThat(s.uses(creature)).doesNotContain(ReapUse)
    }

    // spyyyder
    @Test
    fun `spyyyder is poisonous only against a flank creature`() {
        val flank = scenario { player1 { house(House.DIS); inPlay("spyyyder") }; player2 { inPlay("troll"); inPlay("krump"); inPlay("bumpsy") } }
        flank.fight("spyyyder", "troll")
        assertThat(flank.p2.discard).contains("troll")

        val middle = scenario { player1 { house(House.DIS); inPlay("spyyyder") }; player2 { inPlay("troll"); inPlay("krump"); inPlay("bumpsy") } }
        middle.fight("spyyyder", "krump")
        assertThat(middle.p2.creature("krump").damage).isEqualTo(2)
    }

    // the-flex
    @Test
    fun `the flex exhausts a ready brobnar creature for half its power`() {
        val s = scenario { player1 { house(House.BROBNAR); hand("the-flex"); inPlay("troll"); inPlay("cowfyne"); inPlay("bingle-bangbang", exhausted = true) } }
        s.play("the-flex")
        assertThat(s.p1.creature("troll").exhausted).isTrue()
        assertThat(s.p1.amber).isEqualTo(4)
    }

    // the-grey-rider
    @Test
    fun `the grey rider readies and fights with an exhausted neighbor`() {
        val s = scenario { player1 { house(House.SANCTUM); hand("the-grey-rider"); inPlay("sequis", exhausted = true) }; player2 { inPlay("batdrone") } }
        s.play("the-grey-rider")
        assertThat(s.p2.discard).contains("batdrone")
    }

    @Test
    fun `the grey rider readies its neighbor when there is nothing to fight`() {
        val s = scenario { player1 { house(House.SANCTUM); hand("the-grey-rider"); inPlay("sequis", exhausted = true) } }
        s.play("the-grey-rider")
        assertThat(s.p1.creature("sequis").exhausted).isFalse()
    }

    @Test
    fun `the grey rider removes a neighbor's stun`() {
        val s = scenario { player1 { house(House.SANCTUM); hand("the-grey-rider"); inPlay("sequis", stunned = true) }; player2 { inPlay("batdrone") } }
        s.play("the-grey-rider")
        assertThat(s.p1.creature("sequis").stun).isFalse()
    }

    // abond-the-armorsmith
    @Test
    fun `abond gives the others armor, more for the turn with its action`() {
        val s = scenario {
            player1 { house(House.SANCTUM); inPlay("abond-the-armorsmith"); inPlay("aubade-the-grim"); inPlay("bordan-the-redeemed") }
        }
        s.chooseHouse(House.SANCTUM)
        fun armor(id: String) = s.p1.creature(id).armor
        assertThat(armor("aubade-the-grim") to armor("bordan-the-redeemed")).isEqualTo(2 to 1)
        s.action("abond-the-armorsmith")
        assertThat(armor("aubade-the-grim") to armor("bordan-the-redeemed")).isEqualTo(3 to 2)
        s.endTurn()
        s.chooseHouse(House.SANCTUM)
        assertThat(armor("aubade-the-grim") to armor("bordan-the-redeemed")).isEqualTo(2 to 1)
    }

    // angwish
    @Test
    fun `angwish raises the key cost by its damage`() {
        val s = scenario { player1 { house(House.DIS); inPlay("shooler", damage = 3); inPlay("angwish"); inPlay("yurk", damage = 1) } }
        assertThat(s.keyCost(s.p2)).isEqualTo(6)
        s.p1.creature("angwish").damage = 3
        // The key-cost modifier is re-derived when the engine settles the state; the direct damage
        // write (what keyteki's spec does through its own recompute) needs the explicit re-evaluation.
        EffectRegistry.recalculate(CoreCardLibrary.create(), s.game)
        assertThat(s.keyCost(s.p2)).isEqualTo(9)
    }

    // banish
    @Test
    fun `banish puts an enemy creature into its owner's archives`() {
        val s = scenario { player1 { house(House.DIS); inPlay("troll"); hand("banish") }; player2 { inPlay("batdrone") } }
        s.play("banish")
        assertThat(s.p2.archives).containsExactly("batdrone")
        assertThat(s.p1.creatures).hasSize(1)
    }

    // barrister-joya
    @Test
    fun `barrister joya stops enemy creatures from reaping but not fighting`() {
        val s = scenario { player1 { house(House.SANCTUM); inPlay("barrister-joya") }; player2 { house(House.BROBNAR); inPlay("troll") } }
        s.chooseHouse(House.SANCTUM)
        s.endTurn()
        s.chooseHouse(House.BROBNAR)
        assertThat(s.uses("troll")).isNotEmpty().noneMatch { it == ReapUse }
    }

    // director-of-zyx
    @Test
    fun `director of zyx archives at the start of its owner's turns only`() {
        val s = scenario { player1 { house(House.LOGOS); hand("director-of-zyx"); deck(*Array(10) { "dextre" }) }; player2 { house(House.SHADOWS) } }
        s.play("director-of-zyx")
        s.endTurn()
        assertThat(s.p1.archives).isEmpty()
        s.chooseHouse(House.SHADOWS)
        s.endTurn()
        assertThat(s.p1.archives).hasSize(1)
        assertThat(s.p2.archives).isEmpty()
    }

    // entropic-swirl
    @Test
    fun `entropic swirl gains and damages by traits`() {
        val s = scenario { player1 { house(House.LOGOS); hand("entropic-swirl") }; player2 { inPlay("cowfyne") } }
        s.play("entropic-swirl")
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p2.creature("cowfyne").damage).isEqualTo(2)
    }

    // first-blood
    @Test
    fun `first blood divides two damage per brobnar creature`() {
        val s = scenario { player1 { house(House.BROBNAR); hand("first-blood"); inPlay("bumpsy"); inPlay("bingle-bangbang") }; player2 { inPlay("troll") } }
        s.play("first-blood")
        assertThat(s.p2.creature("troll").damage).isEqualTo(4)
    }

    @Test
    fun `first blood does nothing without brobnar creatures`() {
        val s = scenario { player1 { house(House.BROBNAR); hand("first-blood") }; player2 { inPlay("troll") } }
        s.play("first-blood")
        assertThat(s.p2.creature("troll").damage).isZero()
    }

    // gold-key-imp
    @Test
    fun `gold key imp stops either player from forging the third key`() {
        val s = scenario { player1 { house(House.DIS); amber(12); keys(2); inPlay("gold-key-imp") }; player2 { amber(6); keys(2) } }
        val library = CoreCardLibrary.create()
        assertThat(EffectRegistry.forgeForbidden(library, s.game, s.p1)).isTrue()
        assertThat(EffectRegistry.forgeForbidden(library, s.game, s.p2)).isTrue()
        s.p1.creatures.clear()
        assertThat(EffectRegistry.forgeForbidden(library, s.game, s.p2)).isFalse()
    }

    // grovekeeper
    @Test
    fun `grovekeeper powers up its neighbors at the end of its controller's turn`() {
        val s = scenario { player1 { house(House.UNTAMED); inPlay("dust-pixie"); inPlay("grovekeeper"); inPlay("flaxia") } }
        s.chooseHouse(House.UNTAMED)
        val before = s.p1.creatures.map { it.power }
        s.endTurn()
        assertThat(s.p1.creatures.map { it.power }).containsExactly(before[0] + 1, before[1], before[2] + 1)
    }

    // hallowed-shield
    @Test
    fun `hallowed shield protects a creature for the turn`() {
        val s = scenario { player1 { house(House.SANCTUM); artifact("hallowed-shield"); inPlay("baron-mengevin") }; player2 { inPlay("troll") } }
        s.action("hallowed-shield")
        s.fight("baron-mengevin", "troll")
        assertThat(s.p1.creature("baron-mengevin").damage).isZero()
        assertThat(s.p2.creature("troll").damage).isGreaterThan(0)
    }

    // marmo-swarm
    @Test
    fun `marmo swarm gets power from its controller's amber`() {
        val s = scenario { player1 { house(House.UNTAMED); amber(3); inPlay("marmo-swarm") }; player2 { amber(5) } }
        s.chooseHouse(House.UNTAMED)
        assertThat(s.p1.creature("marmo-swarm").power).isEqualTo(5)
    }

    // Further cases of the specs above.

    @Test
    fun `an omega card played by jargogle ends the turn`() {
        val s = scenario { player1 { house(House.LOGOS); hand("jargogle", "duskwitch") }; player2 { inPlay("troll") } }
        s.play("jargogle")
        s.p1.creature("jargogle").exhausted = false
        s.fight("jargogle", "troll")
        assertThat(s.game.endPhaseRightNow).isTrue()
    }

    @Test
    fun `jargogle with two cards archives one of them on the opponent's turn and discards the other`() {
        val s = scenario {
            player1 { house(House.LOGOS); hand("jargogle", "library-access") }
            player2 { house(House.BROBNAR); inPlay("troll"); inPlay("krump") }
        }
        s.play("jargogle")
        s.p1.creature("jargogle").beneathCardIds.add("virtuous-works")
        s.endTurn()
        s.fight("troll", "jargogle", house = House.BROBNAR)
        s.fight("krump", "jargogle")
        assertThat(s.p1.archives).hasSize(1)
        assertThat(s.p1.discard).containsAnyOf("library-access", "virtuous-works").contains("jargogle")
    }

    @Test
    fun `lamindra gives its neighbors elusive`() {
        val s = scenario { player1 { house(House.SHADOWS); hand("bad-penny", "lamindra", "umbra", "redlock") } }
        listOf("bad-penny", "lamindra", "umbra", "redlock").forEach { s.play(it) }
        fun elusive(id: String) = s.p1.creature(id).keywords["elusive"] ?: 0
        assertThat(listOf(elusive("bad-penny"), elusive("umbra"), elusive("redlock"))).containsExactly(1, 1, 0)
        s.p1.creatures.removeIf { it.cardId == "umbra" }
        EffectRegistry.recalculate(CoreCardLibrary.create(), s.game)
        assertThat(elusive("redlock")).isEqualTo(1)
    }

    @Test
    fun `smite damages the neighbors of the creature attacked with a before-fight ability on the attacker`() {
        val s = scenario {
            player1 { house(House.SANCTUM); hand("smite"); inPlay("lord-golgotha") }
            player2 { inPlay("mother"); inPlay("troll"); inPlay("mother") }
        }
        s.play("smite")
        // A Mother is attacked: its neighbor takes 3 from Golgotha before the fight and 2 from Smite after it.
        assertThat(s.p2.creature("troll").damage).isEqualTo(5)
        assertThat(s.p2.creature("mother").damage).isZero()
    }

    @Test
    fun `tezmal's house is missing from the opponent's choices`() {
        val s = scenario { player1 { house(House.DIS); inPlay("tezmal") }; player2 { house(House.LOGOS, House.BROBNAR, House.DIS); inPlay("doc-bookton") } }
        s.reap("tezmal")
        val banned = s.p2.deniedHousesNextTurn.single()
        s.endTurn()
        assertThat(s.actions()).hasSize(2).noneMatch { it == com.aember.analyzer.domain.engine.action.ChooseHouseAction(banned) }
    }

    @Test
    fun `misery exploit gains nothing without damaged enemies`() {
        val s = scenario { player1 { house(House.DIS); hand("misery-exploit") }; player2 { inPlay("krump") } }
        s.play("misery-exploit")
        assertThat(s.p1.amber).isZero()
    }

    @Test
    fun `standardized testing with creatures on the opposing side only`() {
        val s = scenario { player1 { house(House.LOGOS); hand("standardized-testing") }; player2 { inPlay("troll"); inPlay("krump"); inPlay("urchin") } }
        s.play("standardized-testing")
        assertThat(s.p2.creatures.map { it.cardId }).containsExactly("krump")
    }

    @Test
    fun `backup copy also works on the opponent's turn`() {
        val s = scenario {
            player1 { house(House.LOGOS); inPlay("batdrone"); hand("backup-copy") }
            player2 { house(House.DIS); hand("gateway-to-dis") }
        }
        s.play("backup-copy", target = s.p1.creature("batdrone").instanceId)
        s.endTurn()
        s.play("gateway-to-dis", house = House.DIS)
        assertThat(s.p1.library.first()).isEqualTo("batdrone")
    }

    @Test
    fun `drummernaut returns a giant when played and when it fights`() {
        val played = scenario { player1 { house(House.BROBNAR); hand("drummernaut"); inPlay("troll"); inPlay("tunk") } }
        played.play("drummernaut")
        assertThat(played.p1.hand).containsExactly("troll")

        val fought = scenario { player1 { house(House.BROBNAR); inPlay("drummernaut"); inPlay("troll") }; player2 { inPlay("smaaash") } }
        fought.fight("drummernaut", "smaaash")
        assertThat(fought.p1.hand).containsExactly("troll")
    }

    @Test
    fun `foozle counts an enemy creature destroyed by direct damage`() {
        val s = scenario { player1 { house(House.BROBNAR); inPlay("foozle"); hand("punch") }; player2 { inPlay("selwyn-the-fence") } }
        s.play("punch")
        assertThat(s.p2.creatures).isEmpty()
        val before = s.p1.amber
        s.reap("foozle")
        assertThat(s.p1.amber).isEqualTo(before + 2)
    }

    @Test
    fun `murkens does nothing when the opponent has neither deck nor archives`() {
        val s = scenario { player1 { house(House.SHADOWS); hand("murkens") } }
        s.play("murkens")
        assertThat(s.p1.creatures.map { it.cardId }).containsExactly("murkens")
    }

    @Test
    fun `director of zyx archives nothing from an empty deck`() {
        val s = scenario { player1 { house(House.LOGOS); hand("director-of-zyx") }; player2 { house(House.SHADOWS) } }
        s.play("director-of-zyx")
        s.endTurn()
        s.chooseHouse(House.SHADOWS)
        s.endTurn()
        assertThat(s.p1.archives).isEmpty()
    }

    @Test
    fun `director of zyx still archives under miasma`() {
        val s = scenario { player1 { house(House.LOGOS); hand("director-of-zyx"); deck(*Array(10) { "dextre" }) }; player2 { house(House.SHADOWS); hand("miasma") } }
        s.play("director-of-zyx")
        s.endTurn()
        s.play("miasma", house = House.SHADOWS)
        s.endTurn()
        assertThat(s.p1.archives).hasSize(1)
    }

    @Test
    fun `director of zyx still archives when the sting skips the forge step`() {
        val s = scenario { player1 { house(House.LOGOS); artifact("the-sting"); hand("director-of-zyx"); deck(*Array(10) { "dextre" }) }; player2 { house(House.SHADOWS) } }
        s.play("director-of-zyx")
        s.endTurn()
        s.chooseHouse(House.SHADOWS)
        s.endTurn()
        assertThat(s.p1.archives).hasSize(1)
    }

    @Test
    fun `the grey rider fights with a neighbor of another house`() {
        val s = scenario { player1 { house(House.SANCTUM); hand("the-grey-rider"); inPlay("ancient-bear") }; player2 { inPlay("batdrone") } }
        s.play("the-grey-rider")
        assertThat(s.p2.discard).contains("batdrone")
        assertThat(s.p1.creature("ancient-bear").exhausted).isTrue()
    }

    @Test
    fun `seismo entangler leaves creatures of other houses able to reap`() {
        val s = scenario {
            player1 { house(House.LOGOS); artifact("seismo-entangler") }
            player2 { house(House.LOGOS, House.BROBNAR); inPlay("batdrone"); inPlay("dextre"); inPlay("bumpsy") }
        }
        s.action("seismo-entangler")
        s.endTurn()
        val free = s.p2.creatures.first { it.house != s.p2.cannotReapHouseNextTurn }
        s.chooseHouse(free.house)
        assertThat(s.uses(free.cardId)).contains(ReapUse)
    }

    @Test
    fun `pound splashes both neighbors of a creature in the middle`() {
        val s = scenario { player1 { house(House.BROBNAR); hand("pound") }; player2 { inPlay("krump"); inPlay("troll"); inPlay("bumpsy") } }
        s.play("pound")
        assertThat(s.p2.creatures.map { it.damage }).containsExactly(1, 2, 1)
    }

    @Test
    fun `the flex rounds half of an odd power down`() {
        val s = scenario { player1 { house(House.BROBNAR); hand("the-flex"); inPlay("cowfyne") } }
        s.play("the-flex")
        assertThat(s.p1.amber).isEqualTo(2)
    }

    @Test
    fun `entropic swirl counts two traits`() {
        val s = scenario { player1 { house(House.LOGOS); hand("entropic-swirl") }; player2 { inPlay("brammo") } }
        s.play("entropic-swirl")
        assertThat(s.p1.amber).isEqualTo(2)
    }

    @Test
    fun `marmo swarm loses power with its controller's amber`() {
        val s = scenario {
            player1 { house(House.UNTAMED); amber(3); inPlay("marmo-swarm") }
            player2 { house(House.LOGOS); amber(5); hand("effervescent-principle") }
        }
        s.chooseHouse(House.UNTAMED)
        s.endTurn()
        s.play("effervescent-principle", house = House.LOGOS)
        assertThat(s.p1.creature("marmo-swarm").power).isEqualTo(4)
    }

    @Test
    fun `grovekeeper does nothing at the end of the opponent's turn`() {
        val s = scenario { player1 { house(House.UNTAMED); inPlay("dust-pixie"); inPlay("grovekeeper") }; player2 { house(House.SANCTUM) } }
        s.chooseHouse(House.UNTAMED)
        s.endTurn()
        val after = s.p1.creature("dust-pixie").power
        s.chooseHouse(House.SANCTUM)
        s.endTurn()
        assertThat(s.p1.creature("dust-pixie").power).isEqualTo(after)
    }

    @Test
    fun `an omega card played by jargogle destroyed by an action ends the turn`() {
        val s = scenario { player1 { house(House.LOGOS); hand("jargogle", "duskwitch", "entropic-swirl") } }
        s.play("jargogle")
        s.play("entropic-swirl")
        assertThat(s.p1.creatures.map { it.cardId }).containsExactly("duskwitch")
        assertThat(s.game.endPhaseRightNow).isTrue()
    }

    @Test
    fun `jargogle destroyed by strange gizmo in the forge step still plays its card`() {
        val s = scenario { player1 { house(House.LOGOS); hand("jargogle", "duskwitch"); artifact("strange-gizmo") }; player2 { house(House.BROBNAR) } }
        s.play("jargogle")
        s.endTurn()
        s.p1.amber = 7
        s.chooseHouse(House.BROBNAR)
        s.endTurn()
        assertThat(s.p1.keys).isEqualTo(1)
        assertThat(s.p1.creatures.map { it.cardId }).containsExactly("duskwitch")
        assertThat(s.p1.discard).contains("jargogle")
    }

    @Test
    fun `archimedes sends a controlled neighbor to its owner's archives`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("archimedes"); hand("collar-of-subordination", "gateway-to-dis") }
            player2 { inPlay("lamindra") }
        }
        s.play("collar-of-subordination", target = s.p2.creature("lamindra").instanceId, house = House.DIS)
        s.play("gateway-to-dis")
        assertThat(s.p2.archives).containsExactly("lamindra")
        assertThat(s.p1.discard).contains("collar-of-subordination")
    }

    @Test
    fun `panpaca anga buffs nobody from the right flank`() {
        val s = scenario { player1 { house(House.UNTAMED); inPlay("troll"); inPlay("urchin"); inPlay("panpaca-anga") } }
        s.chooseHouse(House.UNTAMED)
        assertThat(s.p1.creatures.map { it.power }).containsExactly(8, 1, 5)
    }

    @Test
    fun `drummernaut and ganger chieftain bounce each other up to six times`() {
        val s = scenario { player1 { house(House.BROBNAR); hand("drummernaut", "ganger-chieftain"); inPlay("troll") } }
        s.play("drummernaut")
        repeat(5) {
            s.play("ganger-chieftain")
            s.reap("drummernaut")
            assertThat(s.p1.hand).contains("ganger-chieftain")
        }
        s.play("ganger-chieftain")
        s.reap("drummernaut")
        assertThat(s.canPlay("ganger-chieftain")).isFalse()
    }

    private fun Scenario.canPlay(id: String) = actions().any { it is PlayCardAction && it.cardId == id }
}
