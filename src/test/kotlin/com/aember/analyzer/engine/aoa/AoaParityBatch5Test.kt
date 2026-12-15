package com.aember.analyzer.engine.aoa

import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.PlayCardAction
import com.aember.analyzer.domain.engine.action.UseArtifactAction
import com.aember.analyzer.domain.engine.action.UseCreatureAction
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/**
 * keyteki specs of `test/server/cards/02-AoA`, parity batch 5 (the last cards with specs).
 * Where keyteki prompts for a choice, the case is ported only if our choice can make the same one.
 */
class AoaParityBatch5Test {

    private fun PlayerState.creature(id: String) = creatures.single { it.cardId == id }
    private fun PlayerState.board() = creatures.map { it.cardId }
    private fun Scenario.actions() = ActionGenerator(CoreCardLibrary.create()).generate(game)
    private fun Scenario.action(id: String) = useAbility(id, CoreCardLibrary.create().scriptFor(id).actionAbilities().single())
    private fun Scenario.upgrade(upgrade: String, host: String) =
        play(upgrade, target = (p1.creatures + p2.creatures).single { it.cardId == host }.instanceId)

    private fun Scenario.canPlay(cardId: String) = actions().filterIsInstance<PlayCardAction>().any { it.cardId == cardId }
    private fun Scenario.canUse(id: String): Boolean {
        val instance = game.activePlayer().creature(id).instanceId
        return actions().filterIsInstance<UseCreatureAction>().any { it.instanceId == instance }
    }
    private fun Scenario.canUseArtifact(id: String) = actions().filterIsInstance<UseArtifactAction>().any { action ->
        game.activePlayer().artifacts.any { it.instanceId == action.instanceId && it.cardId == id }
    }

    /** Passes the other player's turn and returns to the current one in [house]. */
    private fun Scenario.fullRound(other: House, house: House) {
        endTurn()
        chooseHouse(other)
        endTurn()
        chooseHouse(house)
    }

    // hypnobeam
    private fun beam(theirs: String) = scenario {
        player1 { amber(3); house(House.MARS); hand("hypnobeam"); inPlay("zorg") }
        player2 { inPlay(theirs) }
    }.also { it.play("hypnobeam") }

    @Test
    fun `hypnobeam takes control without changing the creature's house`() {
        val urchin = beam("urchin")
        assertThat(urchin.p1.creature("urchin").controllerIndex).isZero()
        assertThat(urchin.p1.creature("urchin").house).isEqualTo(House.SHADOWS)
        val spider = beam("ether-spider")
        assertThat(spider.p1.creature("ether-spider").house).isEqualTo(House.MARS)
        spider.p1.creature("ether-spider").exhausted = false
        val before = spider.p1.amber
        spider.reap("ether-spider")
        assertThat(spider.p1.amber).isEqualTo(before + 1)
    }

    // ixxyxli-fixfinger
    @Test
    fun `ixxyxli fixfinger gives the other martians armor`() {
        val s = scenario {
            player1 { house(House.MARS); inPlay("ixxyxli-fixfinger"); inPlay("zorg"); inPlay("uxlyx-the-zookeeper") }
            player2 { inPlay("yxlyx-stimrager") }
        }
        s.endTurn()
        s.chooseHouse(House.MARS)
        assertThat(s.p1.creature("ixxyxli-fixfinger").armor).isEqualTo(2)
        assertThat(s.p1.creature("zorg").armor).isZero()
        assertThat(s.p1.creature("uxlyx-the-zookeeper").armor).isEqualTo(1)
        assertThat(s.p2.creature("yxlyx-stimrager").armor).isEqualTo(3)
    }

    // killzord-mk-9001
    @Test
    fun `killzord arms its creature and gives a chain when it fights`() {
        val s = scenario { player1 { house(House.MARS); hand("killzord-mk-9001"); inPlay("mindwarper") }; player2 { inPlay("tunk") } }
        s.upgrade("killzord-mk-9001", "mindwarper")
        val creature = s.p1.creature("mindwarper")
        assertThat(creature.power).isEqualTo(4)
        assertThat(creature.armor).isEqualTo(2)
        assertThat(creature.keywords).containsEntry("skirmish", 1)
        s.fight("mindwarper", "tunk")
        assertThat(s.p1.board()).containsExactly("mindwarper")
        assertThat(s.p1.chains).isEqualTo(1)
    }

    // mars-first
    @Test
    fun `mars first readies and uses a mars creature`() {
        val s = scenario { player1 { house(House.MARS); hand("mars-first"); inPlay("storm-crawler", exhausted = true); inPlay("troll") } }
        s.play("mars-first")
        assertThat(s.p1.creature("storm-crawler").exhausted).isTrue()
        assertThat(s.p1.amber).isEqualTo(2)
    }

    // martian-generosity
    @Test
    fun `martian generosity draws two cards per amber lost`() {
        val s = scenario { player1 { house(House.MARS); amber(3); hand("martian-generosity"); deck(*Array(10) { "troll" }) } }
        s.play("martian-generosity")
        assertThat(s.p1.amber).isZero()
        assertThat(s.p1.hand).hasSize(8)
    }

    // martyr-s-end
    private fun martyr(amber: Int, upgraded: Boolean = false) = scenario {
        player1 {
            house(House.SANCTUM); amber(amber); hand("martyr-s-end", "armageddon-cloak")
            inPlay("bulwark"); inPlay("dextre"); inPlay("barrister-joya")
        }
        player2 { inPlay("troll") }
    }.also {
        if (upgraded) it.upgrade("armageddon-cloak", "bulwark")
        it.play("martyr-s-end")
    }

    @Test
    fun `martyr's end may destroy no creature`() {
        val s = martyr(0)
        assertThat(s.p1.creatures).hasSize(3)
        assertThat(s.p1.amber).isEqualTo(1)
    }

    @Test
    fun `martyr's end gains 1 amber per creature destroyed`() {
        val s = martyr(3)
        assertThat(s.p1.creatures).hasSize(1)
        assertThat(s.p1.amber).isEqualTo(6)
    }

    @Test
    fun `martyr's end gains nothing for a creature that is saved`() {
        val s = martyr(3, upgraded = true)
        assertThat(s.p1.board()).contains("bulwark")
        assertThat(s.p1.creatures.size + s.p1.amber).isEqualTo(3 + 5)
    }

    // master-the-theory
    @Test
    fun `master the theory archives a card per enemy creature only without friendly ones`() {
        val s = scenario {
            player1 { house(House.LOGOS); hand("master-the-theory", "combat-pheromones", "soft-landing", "dextre") }
            player2 { inPlay("mindwarper"); inPlay("zorg") }
        }
        s.play("master-the-theory")
        assertThat(s.p1.archives).hasSize(2)
        assertThat(s.p1.hand).hasSize(1)
        val guarded = scenario { player1 { house(House.LOGOS); hand("master-the-theory", "dextre"); inPlay("urchin") }; player2 { inPlay("zorg") } }
        guarded.play("master-the-theory")
        assertThat(guarded.p1.archives).isEmpty()
    }

    // might-makes-right
    private fun might(amber: Int, vararg board: String) = scenario {
        player1 { house(House.BROBNAR); amber(amber); hand("might-makes-right"); board.forEach { inPlay(it) } }
        player2 { inPlay("mighty-tiger"); inPlay("hunting-witch") }
    }.also { it.play("might-makes-right") }

    @Test
    fun `might makes right forges at no cost by destroying 25 power`() {
        val s = might(2, "groke", "hebe-the-huge", "ganger-chieftain", "bellowing-patrizate", "king-of-the-crag")
        assertThat(s.p1.keys).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(3)
        assertThat(s.p1.discard).contains("groke", "hebe-the-huge")
        assertThat(s.p2.creatures).hasSize(2)
    }

    @Test
    fun `might makes right counts power with modifiers`() {
        val s = might(1, "panpaca-anga", "knoxx", "lion-bautrem", "marmo-swarm")
        assertThat(s.p1.keys).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(2)
    }

    @Test
    fun `might makes right sends the creatures next to archimedes to the archives`() {
        val s = might(2, "groke", "hebe-the-huge", "archimedes", "ganger-chieftain", "bellowing-patrizate", "king-of-the-crag")
        assertThat(s.p1.archives).containsAnyOf("hebe-the-huge", "ganger-chieftain")
        assertThat(s.p1.keys).isEqualTo(1)
    }

    @Test
    fun `might makes right only gives its amber with too little power`() {
        val s = might(2, "groke", "hebe-the-huge")
        assertThat(s.p1.creatures).hasSize(2)
        assertThat(s.p1.keys).isZero()
        assertThat(s.p1.amber).isEqualTo(3)
    }

    // mindworm
    @Test
    fun `mindworm makes the creature it fights damage its neighbors`() {
        fun worm(target: String) = scenario {
            player1 { house(House.MARS); inPlay("mindworm") }
            player2 { inPlay("troll"); inPlay("krump"); inPlay("bumpsy") }
        }.also { it.fight("mindworm", target) }

        val middle = worm("krump")
        assertThat(middle.p1.creatures).isEmpty()
        assertThat(middle.p2.creature("troll").damage).isEqualTo(6)
        assertThat(middle.p2.creature("krump").damage).isEqualTo(1)
        assertThat(middle.p2.discard).contains("bumpsy")
        val flank = worm("troll")
        assertThat(flank.p2.creature("troll").damage).isEqualTo(1)
        assertThat(flank.p2.discard).contains("krump")
        assertThat(flank.p2.creature("bumpsy").damage).isZero()
    }

    // mother-northelle
    @Test
    fun `mother northelle moves amber from a friendly creature to the pool`() {
        val s = scenario { player1 { house(House.SANCTUM); inPlay("mother-northelle"); inPlay("lady-maxena", capturedAmber = 2) }; player2 { inPlay("troll", capturedAmber = 1) } }
        s.reap("mother-northelle")
        assertThat(s.p1.creature("lady-maxena").capturedAmber).isEqualTo(1)
        assertThat(s.p2.creature("troll").capturedAmber).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(2)
        val none = scenario { player1 { house(House.SANCTUM); inPlay("mother-northelle"); inPlay("lady-maxena") } }
        none.reap("mother-northelle")
        assertThat(none.p1.amber).isEqualTo(1)
    }

    // neffru
    private fun neffru() = scenario {
        player1 { house(House.DIS); inPlay("ancient-yurk"); inPlay("neffru"); inPlay("ember-imp"); artifact("key-to-dis") }
        player2 {
            amber(3); hand("harland-mindlock")
            inPlay("doc-bookton"); inPlay("brain-eater"); inPlay("dysania"); inPlay("helper-bot"); inPlay("dodger")
        }
    }

    private fun Scenario.ambers() = p1.amber to p2.amber

    @Test
    fun `neffru gives the owner of a destroyed creature 1 amber`() {
        val theirs = neffru()
        theirs.fight("ancient-yurk", "doc-bookton")
        assertThat(theirs.p1.creature("ancient-yurk").damage).isEqualTo(5)
        assertThat(theirs.ambers()).isEqualTo(0 to 4)
        val mine = neffru()
        mine.fight("ember-imp", "doc-bookton")
        assertThat(mine.p2.creature("doc-bookton").damage).isEqualTo(2)
        assertThat(mine.ambers()).isEqualTo(1 to 3)
        val attacking = neffru()
        attacking.fight("neffru", "helper-bot")
        assertThat(attacking.ambers()).isEqualTo(0 to 4)
    }

    @Test
    fun `neffru gets nobody amber when it is destroyed too`() {
        val attacking = neffru()
        attacking.fight("neffru", "dysania")
        assertThat(attacking.ambers()).isEqualTo(0 to 3)
        val attacked = neffru()
        attacked.endTurn()
        attacked.chooseHouse(House.LOGOS)
        attacked.fight("dysania", "neffru")
        assertThat(attacked.ambers()).isEqualTo(0 to 3)
        val alone = neffru()
        alone.endTurn()
        alone.chooseHouse(House.LOGOS)
        alone.fight("brain-eater", "neffru")
        assertThat(alone.p1.discard).contains("neffru")
        assertThat(alone.ambers()).isEqualTo(0 to 3)
    }

    @Test
    fun `neffru does not react to a board wipe that destroys it`() {
        val s = neffru()
        s.action("key-to-dis")
        assertThat(s.p1.creatures).isEmpty()
        assertThat(s.p2.creatures).isEmpty()
        assertThat(s.ambers()).isEqualTo(0 to 3)
    }

    @Test
    fun `neffru pays the owner of a creature under another player's control`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("urchin"); inPlay("neffru"); inPlay("ember-imp") }
            player2 { amber(3); hand("harland-mindlock") }
        }
        s.endTurn()
        s.chooseHouse(House.LOGOS)
        s.play("harland-mindlock")
        val taken = s.p2.creatures.single { it.ownerIndex == 0 }
        val before = s.ambers()
        taken.exhausted = false
        s.fight(taken.cardId, "neffru")
        assertThat(s.p1.discard).contains(taken.cardId)
        assertThat(s.ambers()).isEqualTo(before.first + 1 to before.second)
    }

    // niffle-grounds
    @Test
    fun `niffle grounds strips taunt and elusive from one creature for the turn`() {
        listOf("gamgee" to "elusive", "champion-anaphiel" to "taunt").forEach { (target, keyword) ->
            val s = scenario {
                player1 { house(House.UNTAMED); artifact("niffle-grounds"); inPlay("mindwarper") }
                player2 { inPlay(target) }
            }
            s.action("niffle-grounds")
            assertThat(s.p2.creature(target).removedKeywordsThisTurn).contains(keyword)
            assertThat(s.p1.creature("mindwarper").removedKeywordsThisTurn).isEmpty()
        }
    }

    // ogopogo
    @Test
    fun `ogopogo deals 2 damage after it attacks and destroys a creature`() {
        fun board() = scenario { player1 { house(House.BROBNAR); inPlay("ogopogo") }; player2 { inPlay("umbra"); inPlay("gamgee") } }
        val s = board()
        s.fight("ogopogo", "umbra")
        assertThat(s.p2.discard).contains("umbra", "gamgee")
        assertThat(s.p1.creature("ogopogo").damage).isEqualTo(2)
        val attacked = board()
        attacked.endTurn()
        attacked.chooseHouse(House.SHADOWS)
        attacked.fight("gamgee", "ogopogo")
        assertThat(attacked.p2.board()).containsExactly("umbra")
        assertThat(attacked.p1.creature("ogopogo").damage).isEqualTo(2)
    }

    // onyx-knight
    @Test
    fun `onyx knight destroys each creature with odd power`() {
        val s = scenario {
            player1 { house(House.DIS); hand("onyx-knight"); inPlay("troll"); inPlay("lamindra") }
            player2 { inPlay("krump"); inPlay("bumpsy"); inPlay("urchin") }
        }
        s.play("onyx-knight")
        assertThat(s.p1.board()).containsExactlyInAnyOrder("troll", "onyx-knight")
        assertThat(s.p2.board()).containsExactly("krump")
    }

    // orb-of-invidius
    @Test
    fun `orb of invidius stuns each creature that reaps`() {
        val s = scenario { player1 { house(House.DIS); artifact("orb-of-invidius"); inPlay("ember-imp"); inPlay("urchin") }; player2 { inPlay("krump"); inPlay("bumblebird") } }
        s.reap("ember-imp")
        assertThat(s.p1.creature("ember-imp").stun).isTrue()
        assertThat(s.p1.creature("urchin").stun).isFalse()
        s.endTurn()
        s.chooseHouse(House.BROBNAR)
        s.reap("krump")
        assertThat(s.p2.creature("krump").stun).isTrue()
        assertThat(s.p2.creature("bumblebird").stun).isFalse()
    }

    // plague-rat
    @Test
    fun `plague rat damages every non-rat creature per rat`() {
        val s = scenario {
            player1 { house(House.SHADOWS); hand("plague-rat", "plague-rat"); inPlay("mighty-tiger"); inPlay("dextre") }
            player2 { inPlay("horseman-of-famine"); inPlay("horseman-of-death") }
        }
        s.play("plague-rat")
        assertThat(s.p1.creature("mighty-tiger").damage).isEqualTo(1)
        assertThat(s.p1.creature("plague-rat").damage).isZero()
        assertThat(s.p2.creatures).allMatch { it.damage == 1 }
        s.play("plague-rat")
        assertThat(s.p1.creature("mighty-tiger").damage).isEqualTo(3)
        assertThat(s.p1.library.first()).isEqualTo("dextre")
        assertThat(s.p2.creatures).allMatch { it.damage == 3 }
    }

    // project-zyx
    private fun zyx(vararg archived: String) = scenario {
        player1 { house(House.LOGOS); inPlay("dextre"); inPlay("project-zyx"); archives(*archived) }
        player2 { amber(4); inPlay("lamindra") }
    }

    @Test
    fun `project zyx plays an archived card after it reaps or fights`() {
        listOf<Scenario.() -> Unit>({ reap("project-zyx") }, { fight("project-zyx", "lamindra") }).forEach { use ->
            val s = zyx("binding-irons")
            s.use()
            assertThat(s.p1.archives).isEmpty()
            assertThat(s.p2.chains).isEqualTo(3)
        }
    }

    @Test
    fun `project zyx leaves an alpha card in the archives`() {
        val s = zyx("bumblebird")
        s.reap("project-zyx")
        assertThat(s.p1.archives).containsExactly("bumblebird")
    }

    @Test
    fun `an omega card played by project zyx ends the turn`() {
        val s = zyx("duskwitch")
        s.fight("project-zyx", "lamindra")
        assertThat(s.p1.board()).contains("duskwitch")
        assertThat(s.game.endPhaseRightNow).isTrue()
    }

    // quicksand
    private fun sand() = scenario {
        player1 { house(House.UNTAMED); hand("quicksand"); inPlay("troll"); inPlay("mighty-tiger"); inPlay("snufflegator") }
        player2 { inPlay("commander-remiel"); inPlay("dextre"); inPlay("inka-the-spider") }
    }

    @Test
    fun `quicksand destroys the most powerful creature of each player without a ready untamed creature`() {
        val both = sand()
        both.p1.creature("mighty-tiger").exhausted = true
        both.p1.creature("snufflegator").exhausted = true
        both.p2.creature("inka-the-spider").exhausted = true
        both.play("quicksand")
        assertThat(both.p1.discard).contains("troll")
        assertThat(both.p2.discard).contains("commander-remiel")

        val one = sand()
        one.p1.creature("mighty-tiger").exhausted = true
        one.p1.creature("snufflegator").exhausted = true
        one.play("quicksand")
        assertThat(one.p1.discard).contains("troll")
        assertThat(one.p2.creatures).hasSize(3)

        val none = sand()
        none.play("quicksand")
        assertThat(none.p1.creatures).hasSize(3)
        assertThat(none.p2.creatures).hasSize(3)
    }

    // rigged-lottery
    private fun lottery(mine: List<String>, theirs: List<String>) = scenario {
        player1 { house(House.SHADOWS); hand("rigged-lottery"); deck(*mine.toTypedArray()) }
        player2 { deck(*theirs.toTypedArray()) }
    }.also { it.play("rigged-lottery") }

    @Test
    fun `rigged lottery pays each player for the shadows cards discarded from their deck`() {
        val s = lottery(
            listOf("bad-penny", "lamindra", "troll", "krump", "anger", "brammo"),
            listOf("gamgee", "furtive-investors", "knuckles-bolton", "bingle-bangbang", "snufflegator", "groke")
        )
        assertThat(s.p1.library).containsExactly("brammo")
        assertThat(s.p2.library).containsExactly("groke")
        assertThat(s.p1.amber).isEqualTo(3)
        assertThat(s.p2.amber).isEqualTo(3)
        val none = lottery(listOf("troll", "krump", "anger", "brammo", "foozle"), emptyList())
        assertThat(none.p1.amber).isEqualTo(1)
    }

    // roxador
    @Test
    fun `roxador deals 2 damage and stuns only the creature it attacks`() {
        val s = scenario { player1 { house(House.UNTAMED); inPlay("roxador") }; player2 { inPlay("krump"); inPlay("troll"); inPlay("bumpsy") } }
        s.fight("roxador", "troll")
        assertThat(s.p2.creature("troll").damage).isEqualTo(2)
        assertThat(s.p2.creatures.filter { it.stun }.map { it.cardId }).containsExactly("troll")
        assertThat(s.p1.creature("roxador").damage).isZero()
    }

    // seraphic-armor
    @Test
    fun `seraphic armor fully heals its creature and gives it armor`() {
        val s = scenario { player1 { house(House.SANCTUM); hand("seraphic-armor"); inPlay("krump", damage = 2); inPlay("troll", damage = 5) } }
        s.upgrade("seraphic-armor", "troll")
        assertThat(s.p1.creature("troll").damage).isZero()
        assertThat(s.p1.creature("troll").armor).isEqualTo(1)
        assertThat(s.p1.creature("krump").damage).isEqualTo(2)
        assertThat(s.p1.creature("krump").armor).isZero()
    }

    // shadow-of-dis
    private fun Scenario.shadow(house: House = House.DIS) {
        endTurn()
        chooseHouse(House.DIS)
        play("shadow-of-dis")
        endTurn()
        chooseHouse(house)
    }

    private fun shadowed(mine: List<String> = emptyList(), theirs: List<String> = emptyList(), hand: List<String> = emptyList()) = scenario {
        player1 { house(House.BROBNAR); hand(*hand.toTypedArray()); mine.forEach { inPlay(it) } }
        player2 { house(House.DIS); hand("shadow-of-dis"); theirs.forEach { inPlay(it) } }
    }

    @Test
    fun `shadow of dis blanks reactions of enemy creatures until their next turn ends`() {
        val s = shadowed(mine = listOf("hunting-witch"), hand = listOf("valdr", "bumpsy"))
        s.shadow()
        val before = s.p1.amber
        s.play("valdr")
        assertThat(s.p1.amber).isEqualTo(before)
        s.endTurn()
        s.chooseHouse(House.DIS)
        s.endTurn()
        s.chooseHouse(House.BROBNAR)
        s.play("bumpsy")
        assertThat(s.p1.amber).isEqualTo(before + 1)
    }

    @Test
    fun `shadow of dis removes printed skirmish and elusive`() {
        val skirmish = shadowed(mine = listOf("snufflegator"), theirs = listOf("spyyyder"))
        skirmish.shadow(House.UNTAMED)
        skirmish.fight("snufflegator", "spyyyder")
        assertThat(skirmish.p1.creature("snufflegator").damage).isEqualTo(2)
        val elusive = shadowed(mine = listOf("kindrith-longshot"), theirs = listOf("tezmal"))
        elusive.endTurn()
        elusive.chooseHouse(House.DIS)
        elusive.play("shadow-of-dis")
        elusive.fight("tezmal", "kindrith-longshot")
        assertThat(elusive.p1.creature("kindrith-longshot").damage).isEqualTo(2)
    }

    @Test
    fun `shadow of dis stops keywords granted by a blanked creature or by hideaway hole`() {
        val aura = shadowed(mine = listOf("halacor", "tantadlin"), theirs = listOf("spyyyder"))
        aura.shadow(House.SANCTUM)
        aura.fight("tantadlin", "spyyyder")
        assertThat(aura.p1.creature("tantadlin").damage).isEqualTo(2)
        val hole = scenario {
            player1 { house(House.SHADOWS); artifact("hideaway-hole"); inPlay("kindrith-longshot") }
            player2 { hand("shadow-of-dis"); inPlay("tezmal") }
        }
        hole.action("hideaway-hole")
        hole.endTurn()
        hole.chooseHouse(House.DIS)
        hole.play("shadow-of-dis")
        hole.fight("tezmal", "kindrith-longshot")
        assertThat(hole.p1.creature("kindrith-longshot").damage).isEqualTo(2)
    }

    @Test
    fun `shadow of dis does not blank artifacts or the player's own creatures`() {
        val s = shadowed(mine = listOf("troll"), theirs = listOf("tezmal"), hand = listOf("dust-pixie"))
        s.endTurn()
        s.chooseHouse(House.DIS)
        s.play("shadow-of-dis")
        assertThat(s.p1.creaturesBlanked).isTrue()
        assertThat(s.p2.creaturesBlanked).isFalse()
    }

    @Test
    fun `shadow of dis blanks play effects and omega but not entering stunned`() {
        val s = shadowed(theirs = listOf("shooler"), hand = listOf("zorg", "mighty-tiger", "duskwitch", "ancient-bear"))
        s.shadow(House.MARS)
        s.play("zorg")
        assertThat(s.p1.creature("zorg").stun).isTrue()
        val untamed = shadowed(theirs = listOf("shooler"), hand = listOf("mighty-tiger", "duskwitch", "ancient-bear"))
        untamed.shadow(House.UNTAMED)
        untamed.play("mighty-tiger")
        assertThat(untamed.p2.creature("shooler").damage).isZero()
        untamed.play("duskwitch")
        assertThat(untamed.game.endPhaseRightNow).isFalse()
        untamed.play("ancient-bear")
        assertThat(untamed.p1.creature("ancient-bear").exhausted).isTrue()
    }

    @Test
    fun `shadow of dis blanks damage redirection and gained abilities`() {
        val s = shadowed(mine = listOf("urchin", "shadow-self"), theirs = listOf("shooler", "dodger"), hand = listOf("duskrunner"))
        s.shadow(House.SHADOWS)
        s.fight("urchin", "dodger")
        assertThat(s.p2.creature("dodger").damage).isEqualTo(1)
        assertThat(s.p1.creature("shadow-self").damage).isZero()
        val before = s.p1.amber
        s.upgrade("duskrunner", "shadow-self")
        s.reap("shadow-self")
        assertThat(s.p1.amber).isEqualTo(before + 1)
    }

    // sir-marrows
    @Test
    fun `sir marrows takes the amber of an opponent's reap`() {
        val s = scenario { player1 { house(House.LOGOS); inPlay("dextre") }; player2 { amber(1); inPlay("sir-marrows") } }
        s.reap("dextre")
        assertThat(s.p2.creature("sir-marrows").capturedAmber).isEqualTo(1)
        assertThat(s.p1.amber).isZero()
        assertThat(s.p2.amber).isEqualTo(1)
    }

    @Test
    fun `ether spider takes the reaped amber before sir marrows`() {
        val s = scenario { player1 { house(House.LOGOS); amber(3); inPlay("dextre") }; player2 { amber(1); inPlay("sir-marrows"); inPlay("ether-spider") } }
        s.reap("dextre")
        assertThat(s.p2.creature("sir-marrows").capturedAmber).isZero()
        assertThat(s.p2.creature("ether-spider").capturedAmber).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(3)
    }

    @Test
    fun `only one sir marrows takes a reaped amber`() {
        val s = scenario { player1 { house(House.LOGOS); amber(3); inPlay("dextre"); inPlay("archimedes") }; player2 { amber(3); inPlay("sir-marrows"); inPlay("sir-marrows") } }
        s.reap("dextre")
        s.reap("archimedes")
        assertThat(s.p2.creatures.sumOf { it.capturedAmber }).isEqualTo(2)
        assertThat(s.p1.amber).isEqualTo(3)
        assertThat(s.p2.amber).isEqualTo(3)
    }

    @Test
    fun `with po's pixies every sir marrows captures from the supply`() {
        val s = scenario {
            player1 { house(House.LOGOS); amber(5); inPlay("dextre"); inPlay("archimedes"); inPlay("po-s-pixies") }
            player2 { amber(3); inPlay("sir-marrows"); inPlay("sir-marrows") }
        }
        s.reap("dextre")
        s.reap("archimedes")
        assertThat(s.p2.creatures.map { it.capturedAmber }).containsExactly(2, 2)
        assertThat(s.p1.amber).isEqualTo(7)
        assertThat(s.p2.amber).isEqualTo(3)
    }

    @Test
    fun `a sir marrows taken over captures for its new controller`() {
        val s = scenario {
            player1 { house(House.LOGOS); amber(5); inPlay("dextre"); inPlay("sir-marrows") }
            player2 { amber(3); inPlay("sir-marrows"); hand("hypnobeam") }
        }
        s.reap("dextre")
        assertThat(s.p2.creature("sir-marrows").capturedAmber).isEqualTo(1)
        s.endTurn()
        s.chooseHouse(House.MARS)
        s.play("hypnobeam")
        s.endTurn()
        s.chooseHouse(House.LOGOS)
        s.reap("dextre")
        assertThat(s.p1.creatures).noneMatch { it.cardId == "sir-marrows" }
        assertThat(s.p2.creatures.sumOf { it.capturedAmber }).isEqualTo(2)
        assertThat(s.p1.amber).isEqualTo(5)
    }

    // skullion
    @Test
    fun `skullion destroys a friendly creature`() {
        val s = scenario { player1 { house(House.DIS); hand("skullion"); inPlay("troll"); inPlay("lamindra") }; player2 { inPlay("krump") } }
        s.play("skullion")
        assertThat(s.p1.creatures).hasSize(2)
        assertThat(s.p1.board()).contains("skullion")
        assertThat(s.p2.board()).containsExactly("krump")
        val alone = scenario { player1 { house(House.DIS); hand("skullion") } }
        alone.play("skullion")
        assertThat(alone.p1.discard).contains("skullion")
    }

    // storm-crawler, zysysyx-shockworm
    @Test
    fun `storm crawler deals only 1 damage when fighting`() {
        val s = scenario { player1 { house(House.MARS); inPlay("storm-crawler") }; player2 { inPlay("krump") } }
        s.fight("storm-crawler", "krump")
        assertThat(s.p2.creature("krump").damage).isEqualTo(1)
        assertThat(s.p1.creature("storm-crawler").damage).isEqualTo(5)
    }

    @Test
    fun `storm crawler and zysysyx shockworm stun only enemy creatures that reap`() {
        listOf("storm-crawler", "zysysyx-shockworm").forEach { stunner ->
            val s = scenario { player1 { house(House.MARS); inPlay(stunner); inPlay("blypyp") }; player2 { inPlay("krump") } }
            s.reap("blypyp")
            assertThat(s.p1.creatures).noneMatch { it.stun }
            s.endTurn()
            s.chooseHouse(House.BROBNAR)
            s.reap("krump")
            assertThat(s.p2.creature("krump").stun).isTrue()
        }
    }

    // tyxl-beambuckler
    @Test
    fun `tyxl beambuckler damages a creature and moves it to a flank`() {
        val s = scenario { player1 { house(House.MARS); hand("tyxl-beambuckler") }; player2 { inPlay("krump"); inPlay("troll"); inPlay("bumpsy") } }
        s.play("tyxl-beambuckler")
        val hit = s.p2.creatures.single { it.damage == 2 }.cardId
        assertThat(listOf(s.p2.board().first(), s.p2.board().last())).contains(hit)
    }

    @Test
    fun `tyxl beambuckler's damage can be redirected to shadow self while its target moves`() {
        val s = scenario { player1 { house(House.MARS); hand("tyxl-beambuckler") }; player2 { inPlay("shadow-self"); inPlay("hunting-witch"); inPlay("troll") } }
        s.play("tyxl-beambuckler")
        assertThat(s.p2.creature("shadow-self").damage).isEqualTo(2)
        assertThat(s.p2.creature("hunting-witch").damage).isZero()
        assertThat(s.p2.board().last()).isEqualTo("hunting-witch")
    }

    // war-grumpus
    @Test
    fun `war grumpus readies and fights with a neighboring giant`() {
        listOf<Scenario.() -> Unit>({ fight("war-grumpus", "urchin") }, { reap("war-grumpus") }).forEach { use ->
            val s = scenario {
                player1 { house(House.BROBNAR); inPlay("war-grumpus"); inPlay("bumpsy", exhausted = true); inPlay("dust-pixie") }
                player2 { inPlay("urchin"); inPlay("troll") }
            }
            s.use()
            // keyteki's player picks Troll; our greedy choice may be Urchin, which survived the elusive fight.
            assertThat(s.game.log.map { it.message }).anyMatch { it.startsWith("Player 1 fights with bumpsy") }
        }
    }

    @Test
    fun `war grumpus does nothing without a neighboring giant`() {
        val s = scenario { player1 { house(House.BROBNAR); inPlay("dust-pixie"); inPlay("war-grumpus"); inPlay("lion-bautrem") }; player2 { inPlay("urchin") } }
        s.fight("war-grumpus", "urchin")
        assertThat(s.p1.creatures).hasSize(3)
        assertThat(s.p1.creatures.filter { it.cardId != "war-grumpus" }).noneMatch { it.exhausted }
    }

    // wretched-doll
    @Test
    fun `wretched doll marks a creature and destroys the marked ones next time`() {
        val s = scenario { player1 { house(House.DIS); artifact("wretched-doll"); inPlay("zorg") }; player2 { inPlay("mighty-tiger"); inPlay("hunting-witch") } }
        fun next() = s.fullRound(House.UNTAMED, House.DIS)
        s.action("wretched-doll")
        val marked = s.p2.creatures.single { it.doomCounter }.cardId
        next()
        s.action("wretched-doll")
        assertThat(s.p2.discard).contains(marked)
        assertThat(s.p2.creatures).hasSize(1)
        assertThat(s.p1.board()).containsExactly("zorg")
    }

    // yxlyx-stimrager
    @Test
    fun `yxlyx stimrager damages a creature after fighting and moves it to a flank`() {
        val s = scenario { player1 { house(House.MARS); inPlay("yxlyx-stimrager") }; player2 { inPlay("lamindra"); inPlay("bumpsy"); inPlay("troll") } }
        s.fight("yxlyx-stimrager", "lamindra")
        val hit = s.p2.creatures.filter { it.damage == 2 }
        assertThat(hit.size + s.p2.discard.size).isEqualTo(1)
        hit.forEach { assertThat(listOf(s.p2.board().first(), s.p2.board().last())).contains(it.cardId) }
    }

    // yzphyz-knowdrone
    @Test
    fun `yzphyz knowdrone archives a card purges an archived one and stuns`() {
        val s = scenario {
            player1 { house(House.MARS); hand("yzphyz-knowdrone", "key-to-dis"); archives("ember-imp") }
            player2 { inPlay("mighty-tiger"); archives("troll") }
        }
        s.play("yzphyz-knowdrone")
        assertThat(s.p1.archives).containsExactlyInAnyOrder("ember-imp", "key-to-dis")
        assertThat(s.p2.purged).containsExactly("troll")
        assertThat(s.p2.creature("mighty-tiger").stun).isTrue()
    }
}
