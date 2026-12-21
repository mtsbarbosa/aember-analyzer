package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.engine.action.ActionAbilityUse
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.PlayCardAction
import com.aember.analyzer.domain.engine.action.ReapUse
import com.aember.analyzer.domain.engine.action.UseCreatureAction
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.domain.engine.model.Keyword
import com.aember.analyzer.domain.engine.model.hasKeyword
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/**
 * keyteki specs of 03-WC, parity batch 29: Finch Cloak, Captain Val Jericho, Self-Bolstering Automata, Gambling Den,
 * United Action, Valoocanth, Hunter or Hunted, Timequake, Navigator Ali and Manchego.
 */
class WcParityBatch29Test {
    private fun PlayerState.creature(id: String) = creatures.single { it.cardId == id }
    private fun PlayerState.board() = creatures.map { it.cardId }
    private val filler = List(10) { "dust-pixie" }.toTypedArray()

    private fun Scenario.action(id: String) = useAbility(id, CoreCardLibrary.create().scriptFor(id).actionAbilities().single())

    private fun Scenario.canReap(creature: InPlayCard) = ActionGenerator(CoreCardLibrary.create()).generate(game)
        .filterIsInstance<UseCreatureAction>().any { it.instanceId == creature.instanceId && it.useType is ReapUse }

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

    private fun Scenario.chooses(vararg ids: String): MutableList<List<String>> {
        val left = ids.toMutableList()
        val offered = mutableListOf<List<String>>()
        game.cardChooser = { _, options ->
            offered += options.toList()
            left.removeFirstOrNull()?.let { listOf(options.indexOf(it)) }
        }
        return offered
    }

    private fun Scenario.canPlay(cardId: String) = ActionGenerator(CoreCardLibrary.create()).generate(game)
        .filterIsInstance<PlayCardAction>().any { it.cardId == cardId }

    private fun Scenario.canUse(creature: InPlayCard) = ActionGenerator(CoreCardLibrary.create()).generate(game)
        .filterIsInstance<UseCreatureAction>().any { it.instanceId == creature.instanceId }

    private fun Scenario.p1Creature(id: String) = p1.creature(id)
    private fun Scenario.p2Creature(id: String) = p2.creature(id)

    // Finch Cloak

    private fun finch(own: Int, theirs: Int) = scenario {
        player1 { house(House.SHADOWS); amber(own); inPlay("a-vinda"); inPlay("finch-cloak") }
        player2 { amber(theirs); inPlay("nexus"); deck(*filler) }
    }.also { it.chooseHouse(House.SHADOWS) }

    @Test
    fun `finch cloak steals while behind and pays both otherwise, on reap and fight`() {
        finch(0, 5).also { it.reap("finch-cloak"); assertThat(it.p1.amber to it.p2.amber).isEqualTo(2 to 4) }
        finch(0, 5).also { it.fight("finch-cloak", "nexus"); assertThat(it.p1.amber to it.p2.amber).isEqualTo(1 to 4) }
        finch(4, 5).also { it.p1.amber = 5; it.reap("finch-cloak"); assertThat(it.p1.amber to it.p2.amber).isEqualTo(7 to 6) }
        finch(5, 5).also { it.fight("finch-cloak", "nexus"); assertThat(it.p1.amber to it.p2.amber).isEqualTo(6 to 6) }
    }

    // Captain Val Jericho

    private fun jericho() = scenario {
        player1 {
            house(House.STAR_ALLIANCE); amber(4); inPlay("captain-val-jericho")
            hand("armsmaster-molina", "commander-chan", "chuff-ape", "flaxia"); deck(*filler)
        }
        player2 { amber(5); deck(*filler) }
    }.also { it.chooseHouse(House.STAR_ALLIANCE) }

    @Test
    fun `jericho allows one off-house card only while in the center`() {
        val s = jericho()
        assertThat(s.canPlay("chuff-ape")).isTrue()
        s.play("commander-chan", flank = 1)
        assertThat(s.canPlay("chuff-ape")).isFalse()
        s.play("armsmaster-molina", flank = 0)
        assertThat(s.canPlay("chuff-ape")).isTrue()
    }

    @Test
    fun `jericho's allowance is spent once`() {
        val s = jericho()
        s.play("chuff-ape", flank = 1)
        s.play("commander-chan", flank = 0)
        assertThat(s.canPlay("flaxia")).isFalse()
    }

    @Test
    fun `jericho put into the center during the turn grants the allowance, and active house cards do not spend it`() {
        val s = scenario {
            player1 { house(House.DIS); hand("exhume", "soulkeeper", "alaka-s-brew"); discard("captain-val-jericho"); deck(*filler) }
            player2 { deck(*filler) }
        }
        s.chooseHouse(House.DIS)
        s.play("exhume")
        s.play("soulkeeper", target = s.p1Creature("captain-val-jericho").instanceId)
        assertThat(s.canPlay("alaka-s-brew")).isTrue()
    }

    @Test
    fun `kirby's narrower allowance is spent before jericho's`() {
        val s = scenario {
            player1 {
                house(House.STAR_ALLIANCE); inPlay("chief-engineer-walls"); inPlay("captain-val-jericho"); inPlay("com-officer-kirby")
                hand("alaka", "alaka-s-brew"); deck(*filler)
            }
            player2 { deck(*filler) }
        }
        s.chooseHouse(House.STAR_ALLIANCE)
        s.reap("com-officer-kirby")
        s.play("alaka-s-brew")
        assertThat(s.canPlay("alaka")).isTrue()
    }

    // Self-Bolstering Automata

    private fun automata(vararg hand: String, other: Boolean = true) = scenario {
        player1 { house(House.LOGOS); inPlay("self-bolstering-automata"); if (other) inPlay("pip-pip"); hand(*hand); deck(*filler) }
        player2 { amber(1); inPlay("nexus"); inPlay("troll"); inPlay("dodger"); deck(*filler) }
    }.also { it.chooseHouse(House.LOGOS) }

    @Test
    fun `automata survives a fight by moving to a flank, without counters as fighting exhausted it`() {
        val s = automata()
        s.confirms(true)
        s.fight("self-bolstering-automata", "troll")
        val it = s.p1Creature("self-bolstering-automata")
        assertThat(it.damage).isEqualTo(0)
        assertThat(it.exhausted).isTrue()
        assertThat(s.p1.board()).containsExactly("pip-pip", "self-bolstering-automata")
        assertThat(it.power).isEqualTo(1)
    }

    @Test
    fun `automata alone is destroyed`() {
        val s = automata(other = false)
        s.fight("self-bolstering-automata", "troll")
        assertThat(s.p1.discard).contains("self-bolstering-automata")
    }

    @Test
    fun `automata ready and damaged when destroyed gets two counters`() {
        val s = automata("positron-bolt")
        s.p1Creature("pip-pip").ward = true
        val power = s.p1Creature("self-bolstering-automata").power
        s.picks("self-bolstering-automata")
        s.confirms(true)
        s.play("positron-bolt")
        val it = s.p1Creature("self-bolstering-automata")
        assertThat(it.power).isEqualTo(power + 2)
        assertThat(it.damage).isEqualTo(0)
        assertThat(it.exhausted).isTrue()
    }

    @Test
    fun `automata destroyed without damage is exhausted but gets no counters`() {
        val s = automata("bouncing-deathquark")
        val power = s.p1Creature("self-bolstering-automata").power
        s.picks("troll", "self-bolstering-automata")
        s.confirms(true, false)
        s.play("bouncing-deathquark")
        val it = s.p1Creature("self-bolstering-automata")
        assertThat(it.exhausted).isTrue()
        assertThat(it.power).isEqualTo(power)
    }

    @Test
    fun `automata survives a board wipe played out of jargogle without looping`() {
        val s = scenario {
            player1 { house(House.LOGOS); inPlay("nurse-soto"); inPlay("self-bolstering-automata"); hand("jargogle", "axiom-of-grisk"); deck(*filler) }
            player2 { inPlay("brain-eater"); deck(*filler) }
        }
        s.chooseHouse(House.LOGOS)
        s.chooses("axiom-of-grisk")
        s.play("jargogle", flank = 1)
        s.p1Creature("jargogle").exhausted = false
        s.picks("nurse-soto")
        s.confirms(false, false)
        s.fight("jargogle", "brain-eater")
        assertThat(s.p1.discard).contains("jargogle", "axiom-of-grisk")
        assertThat(s.p1.board()).contains("self-bolstering-automata")
        assertThat(s.p1.chains).isEqualTo(2)
    }

    // Gambling Den

    private fun den(amber2: Int = 6) = scenario {
        player1 { house(House.SHADOWS); amber(5); artifact("gambling-den"); hand("lamindra"); deck(*filler) }
        player2 { amber(amber2); deck("troll", "krump", "troll", "troll", "troll", "troll", "troll", "troll") }
    }.also { it.chooseHouse(House.SHADOWS) }

    private fun Scenario.names(house: House) {
        game.cardChooser = { _, options -> listOf(options.indexOf(house.name)) }
    }

    @Test
    fun `gambling den pays a right guess before the key is forged`() {
        val s = den()
        s.confirms(true)
        s.names(House.BROBNAR)
        s.endTurn()
        assertThat(s.p2.keys).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(2)
    }

    @Test
    fun `gambling den takes two for a wrong guess, and nothing when declined`() {
        val wrong = den()
        wrong.confirms(true)
        wrong.names(House.SAURIAN)
        wrong.endTurn()
        assertThat(wrong.p2.amber).isEqualTo(4)
        assertThat(wrong.p2.keys).isEqualTo(0)

        val declined = den()
        declined.confirms(false)
        declined.endTurn()
        assertThat(declined.p2.keys).isEqualTo(1)
        assertThat(declined.p2.amber).isEqualTo(0)
    }

    @Test
    fun `gambling den does not ask a player with an empty deck`() {
        val s = den()
        s.p2.library.clear()
        var asked = false
        s.game.confirmChooser = { purpose, _ -> if (purpose == "gambling-den") asked = true; null }
        s.endTurn()
        assertThat(asked).isFalse()
    }

    // United Action

    private fun united(vararg hand: String) = scenario {
        player1 {
            house(House.STAR_ALLIANCE); inPlay("lieutenant-khrkhar"); artifact("safe-place"); hand("united-action", *hand); deck(*filler)
        }
        player2 { inPlay("urchin"); inPlay("crash-muldoon"); amber(3); deck(*filler) }
    }.also { it.chooseHouse(House.STAR_ALLIANCE) }

    @Test
    fun `united action allows houses in play, and no card may be used`() {
        val s = united("phase-shift", "shadow-self", "armsmaster-molina")
        s.play("united-action")
        assertThat(s.canUse(s.p1Creature("lieutenant-khrkhar"))).isFalse()
        assertThat(s.canPlay("armsmaster-molina")).isTrue()
        assertThat(s.canPlay("shadow-self")).isTrue()
        assertThat(s.canPlay("phase-shift")).isFalse()
    }

    @Test
    fun `united action counts an upgrade we play later, on either side`() {
        listOf("lieutenant-khrkhar", "urchin").forEach { host ->
            val s = united("phase-shift", "rocket-boots")
            s.play("united-action")
            assertThat(s.canPlay("phase-shift")).isFalse()
            val target = (s.p1.creatures + s.p2.creatures).single { it.cardId == host }
            s.play("rocket-boots", target = target.instanceId, house = House.STAR_ALLIANCE)
            assertThat(s.canPlay("phase-shift")).isTrue()
        }
    }

    // Valoocanth

    @Test
    fun `valoocanth exhausts the chosen enemy and its neighbors on reap and fight`() {
        listOf(true, false).forEach { reaping ->
            val s = scenario {
                player1 { house(House.BROBNAR); inPlay("valoocanth"); deck(*filler) }
                player2 { inPlay("redlock"); inPlay("lamindra"); inPlay("tantadlin"); inPlay("flaxia"); deck(*filler) }
            }
            s.chooseHouse(House.BROBNAR)
            s.picks("lamindra")
            if (reaping) s.reap("valoocanth") else s.fight("valoocanth", "flaxia")
            assertThat(s.p2.creatures.filter { it.exhausted }.map { it.cardId }).containsExactly("redlock", "lamindra", "tantadlin")
        }
    }

    // Hunter or Hunted

    private fun hunt(mine: List<String>, theirs: List<String>) = scenario {
        player1 { house(House.SHADOWS); hand("hunter-or-hunted"); mine.forEach { inPlay(it) }; deck(*filler) }
        player2 { theirs.forEach { inPlay(it) }; deck(*filler) }
    }.also { it.chooseHouse(House.SHADOWS) }

    private fun Scenario.mode(index: Int) {
        game.cardChooser = { _, _ -> listOf(index) }
    }

    private fun Scenario.all() = p1.creatures + p2.creatures

    @Test
    fun `hunter or hunted wards a creature of either side, never stacking`() {
        listOf("lamindra", "troll").forEach { id ->
            val s = hunt(listOf("lamindra"), listOf("troll"))
            s.mode(0)
            s.picks(id)
            s.play("hunter-or-hunted")
            assertThat(s.all().filter { it.ward }.map { it.cardId }).containsExactly(id)
        }
        val warded = hunt(listOf("lamindra"), emptyList())
        warded.p1Creature("lamindra").ward = true
        warded.mode(0)
        warded.picks("lamindra")
        warded.play("hunter-or-hunted")
        assertThat(warded.p1Creature("lamindra").extraWards).isEqualTo(0)
    }

    @Test
    fun `hunter or hunted moves nothing from an unwarded creature`() {
        val s = hunt(listOf("lamindra"), listOf("troll"))
        s.mode(1)
        s.picks("troll", "lamindra")
        s.play("hunter-or-hunted")
        assertThat(s.all().none { it.ward }).isTrue()
    }

    @Test
    fun `hunter or hunted moves a ward, stacking on a warded creature`() {
        listOf("krump" to 0, "lamindra" to 1).forEach { (to, stacked) ->
            val s = hunt(listOf("lamindra", "redlock"), listOf("troll", "krump"))
            s.p1Creature("lamindra").ward = true
            s.p2Creature("troll").ward = true
            s.mode(1)
            s.picks("troll", to)
            s.play("hunter-or-hunted")
            assertThat(s.p2Creature("troll").ward).isFalse()
            val target = s.all().single { it.cardId == to }
            assertThat(target.ward).isTrue()
            assertThat(target.extraWards).isEqualTo(stacked)
        }
    }

    // Timequake

    private fun quake() = scenario {
        player1 {
            house(House.BROBNAR); amber(2); inPlay("lamindra"); inPlay("alaka"); artifact("orb-of-wonder")
            hand("timequake", "troll", "blood-of-titans"); deck()
        }
        player2 { amber(1); inPlay("bulwark"); deck(*filler) }
    }.also { it.chooseHouse(House.BROBNAR) }

    @Test
    fun `timequake shuffles our cards in play and draws as many`() {
        val s = quake()
        s.play("timequake")
        assertThat(s.p1.creatures).isEmpty()
        assertThat(s.p1.artifacts).isEmpty()
        assertThat(s.p1.hand).hasSize(5)
        assertThat(s.p2.board()).containsExactly("bulwark")
    }

    @Test
    fun `timequake leaves a warded creature and does not draw for it`() {
        val s = quake()
        s.p1Creature("lamindra").ward = true
        s.play("timequake")
        assertThat(s.p1.board()).containsExactly("lamindra")
        assertThat(s.p1.hand).hasSize(4)
    }

    @Test
    fun `timequake shuffles our upgrades, on either side`() {
        listOf("lamindra", "bulwark").forEach { host ->
            val s = quake()
            val target = (s.p1.creatures + s.p2.creatures).single { it.cardId == host }
            s.play("blood-of-titans", target = target.instanceId)
            s.play("timequake")
            assertThat(s.p1.discard).containsExactly("timequake")
            assertThat(target.upgrades).isEmpty()
            assertThat(s.p1.hand).hasSize(5)
        }
    }

    @Test
    fun `timequake does not draw for an enemy upgrade or a controlled enemy card`() {
        val venom = quake()
        venom.endTurn()
        venom.chooseHouse(House.SHADOWS)
        venom.p2.hand.add("bonerot-venom")
        venom.play("bonerot-venom", target = venom.p1Creature("lamindra").instanceId)
        venom.endTurn()
        venom.chooseHouse(House.BROBNAR)
        val before = venom.p1.hand.size
        venom.play("timequake")
        assertThat(venom.p2.discard).contains("bonerot-venom")
        assertThat(venom.p1.hand).hasSize(before - 1 + 3)

        val stolen = scenario {
            player1 { house(House.BROBNAR); inPlay("lamindra"); artifact("orb-of-wonder"); hand("timequake"); deck() }
            player2 { deck(*filler) }
        }
        stolen.chooseHouse(House.BROBNAR)
        val orb = stolen.p1.artifacts.single()
        stolen.p1.artifacts.clear()
        val theirs = orb.copy(ownerIndex = 1)
        stolen.p1.artifacts.add(theirs)
        stolen.play("timequake")
        assertThat(stolen.p2.library).contains("orb-of-wonder")
        assertThat(stolen.p1.hand).containsExactly("lamindra")
    }

    @Test
    fun `an opponent's murkens plays our timequake, and our upgrade it plays stays put`() {
        val their = quake()
        their.p1.hand.remove("timequake")
        their.p1.archives.add("timequake")
        their.endTurn()
        their.chooseHouse(House.SHADOWS)
        their.p2.hand.addAll(listOf("bonerot-venom", "murkens"))
        their.play("bonerot-venom", target = their.p1Creature("lamindra").instanceId)
        their.confirms(false)
        their.play("murkens")
        assertThat(their.p1Creature("lamindra").upgrades).isEmpty()
        assertThat(their.p2.library).contains("murkens", "bulwark", "bonerot-venom")

        val ours = quake()
        ours.p1.hand.remove("blood-of-titans")
        ours.p1.archives.add("blood-of-titans")
        ours.endTurn()
        ours.chooseHouse(House.SHADOWS)
        ours.p2.hand.add("murkens")
        ours.confirms(false)
        ours.play("murkens")
        ours.endTurn()
        ours.chooseHouse(House.BROBNAR)
        ours.play("timequake")
        assertThat(ours.p2Creature("bulwark").upgrades.map { it.cardId }).containsExactly("blood-of-titans")
        assertThat(ours.p1.creatures).isEmpty()
    }

    @Test
    fun `timequake discards the cards under a shuffled card`() {
        val s = quake()
        s.p1.artifacts.single().beneathCardIds.add("troll")
        s.play("timequake")
        assertThat(s.p1.discard).contains("troll")
        assertThat(s.p1.artifacts).isEmpty()
    }

    // Navigator Ali

    private fun navigate(vararg top: String, clicks: List<String>): Scenario {
        val s = scenario {
            player1 { house(House.STAR_ALLIANCE); hand("navigator-ali"); deck(*top) }
            player2 { deck(*filler) }
        }
        s.chooseHouse(House.STAR_ALLIANCE)
        val left = clicks.toList()
        s.game.cardChooser = { _, options -> left.map { options.indexOf(it) } }
        s.play("navigator-ali")
        return s
    }

    @Test
    fun `navigator ali puts the top cards back in the chosen order`() {
        assertThat(navigate("troll", "bumpsy", "titan-mechanic", clicks = listOf("bumpsy", "troll")).p1.library)
            .containsExactly("titan-mechanic", "troll", "bumpsy")
        assertThat(navigate("troll", "bumpsy", clicks = listOf("bumpsy")).p1.library).containsExactly("troll", "bumpsy")
        assertThat(navigate("bumpsy", clicks = emptyList()).p1.library).containsExactly("bumpsy")
        assertThat(navigate(clicks = emptyList()).p1.library).isEmpty()
    }

    // Manchego

    @Test
    fun `manchego steals with five or fewer cards in the deck`() {
        listOf(0, 5, 6).forEach { size ->
            val s = scenario {
                player1 { house(House.SHADOWS); hand("manchego"); deck(*filler.take(size).toTypedArray()) }
                player2 { amber(5); deck(*filler) }
            }
            s.chooseHouse(House.SHADOWS)
            s.play("manchego")
            assertThat(s.p1.amber).isEqualTo(if (size <= 5) 2 else 0)
        }
    }

    @Test
    fun `manchego may be shuffled back after a reap or fight`() {
        for (reaping in listOf(true, false)) for (take in listOf(true, false)) {
            val s = scenario {
                player1 { house(House.SHADOWS); inPlay("manchego"); deck(*filler) }
                player2 { inPlay("nexus"); deck(*filler) }
            }
            s.chooseHouse(House.SHADOWS)
            s.confirms(take)
            if (reaping) s.reap("manchego") else s.fight("manchego", "nexus")
            assertThat(s.p1.board().contains("manchego")).isEqualTo(!take)
            assertThat(s.p1.library.contains("manchego")).isEqualTo(take)
        }
    }
}
