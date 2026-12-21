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
 * keyteki specs of 03-WC, parity batch 30: Garcia's, Khrkhar's, Molina's, Chan's and Ingram's Blasters and The Colosseum.
 */
class WcParityBatch30Test {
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

    private fun Scenario.p1Creature(id: String) = p1.creature(id)
    private fun Scenario.p2Creature(id: String) = p2.creature(id)

    private fun blasterGame(
        blaster: String, vararg mine: String, amber: Int = 0, extraHand: List<String> = emptyList()
    ) = scenario {
        player1 { house(House.STAR_ALLIANCE); amber(amber); hand(blaster, *extraHand.toTypedArray()); mine.forEach { inPlay(it) }; deck(*filler) }
        player2 { amber(2); inPlay("lamindra"); inPlay("krump"); deck(*filler) }
    }.also { it.chooseHouse(House.STAR_ALLIANCE) }

    private fun Scenario.attach(blaster: String, host: String) = play(blaster, target = p1.creatures.first { it.cardId == host }.instanceId)

    private fun Scenario.upgradesOf(id: String) = p1.creatures.first { it.cardId == id }.upgrades.map { it.cardId }

    private val blasters = mapOf(
        "garcia-s-blaster" to "sensor-chief-garcia", "khrkhar-s-blaster" to "lieutenant-khrkhar",
        "molina-s-blaster" to "armsmaster-molina", "chan-s-blaster" to "commander-chan", "ingram-s-blaster" to "medic-ingram"
    )

    @Test
    fun `each blaster lets its host deal 2 damage or nothing, on reap and fight`() {
        for ((blaster, officer) in blasters) for (reaping in listOf(true, false)) for (use in listOf(true, false)) {
            val s = blasterGame(blaster, officer, "techivore-pulpate")
            s.attach(blaster, "techivore-pulpate")
            val offered = s.picks("krump")
            s.confirms(use, false)
            if (reaping) s.reap("techivore-pulpate") else s.fight("techivore-pulpate", "lamindra")
            assertThat(s.p2Creature("krump").damage).describedAs("$blaster $reaping $use").isEqualTo(if (use) 2 else 0)
            if (use) assertThat(offered.first()).containsExactlyInAnyOrder(
                *(s.p1.board() + listOf("krump") + if (reaping) listOf("lamindra") else s.p2.board().filter { it != "krump" }).toTypedArray()
            )
        }
    }

    @Test
    fun `a blaster moves only to its officer, on reap and fight`() {
        for ((blaster, officer) in blasters) for (reaping in listOf(true, false)) {
            val s = blasterGame(blaster, officer, "techivore-pulpate")
            s.attach(blaster, "techivore-pulpate")
            val offered = s.picks(officer)
            s.confirms(true, true, false)
            if (reaping) s.reap("techivore-pulpate") else s.fight("techivore-pulpate", "lamindra")
            assertThat(offered.first()).containsExactly(officer)
            assertThat(s.upgradesOf(officer)).containsExactly(blaster)
            assertThat(s.upgradesOf("techivore-pulpate")).isEmpty()
        }
    }

    @Test
    fun `moving with no officer in play, or between officers of the same name, does nothing`() {
        for ((blaster, officer) in blasters) {
            val alone = blasterGame(blaster, "techivore-pulpate")
            alone.attach(blaster, "techivore-pulpate")
            alone.confirms(true, true)
            alone.reap("techivore-pulpate")
            assertThat(alone.upgradesOf("techivore-pulpate")).containsExactly(blaster)
            assertThat(alone.p2Creature("krump").damage).isEqualTo(0)

            val twins = blasterGame(blaster, "techivore-pulpate", officer, officer)
            twins.confirms(false)
            twins.attach(blaster, officer)
            twins.confirms(true, true, false)
            twins.reap(officer)
            assertThat(twins.p1.creatures[1].upgrades.map { it.cardId }).describedAs(blaster).containsExactly(blaster)
            assertThat(twins.p1.creatures[2].upgrades).isEmpty()
        }
    }

    // The bonus for attaching to the officer

    @Test
    fun `garcia's blaster steals only when attached to Garcia`() {
        val s = blasterGame("garcia-s-blaster", "sensor-chief-garcia", "techivore-pulpate")
        s.attach("garcia-s-blaster", "sensor-chief-garcia")
        assertThat(s.p1.amber to s.p2.amber).isEqualTo(2 to 1)

        val other = blasterGame("garcia-s-blaster", "sensor-chief-garcia", "techivore-pulpate")
        other.attach("garcia-s-blaster", "techivore-pulpate")
        assertThat(other.p1.amber to other.p2.amber).isEqualTo(1 to 2)
    }

    @Test
    fun `khrkhar's blaster wards only Khrkhar`() {
        val s = blasterGame("khrkhar-s-blaster", "lieutenant-khrkhar", "techivore-pulpate")
        s.attach("khrkhar-s-blaster", "lieutenant-khrkhar")
        assertThat(s.p1.creatures.filter { it.ward }.map { it.cardId }).containsExactly("lieutenant-khrkhar")

        val other = blasterGame("khrkhar-s-blaster", "lieutenant-khrkhar", "techivore-pulpate")
        other.attach("khrkhar-s-blaster", "techivore-pulpate")
        assertThat(other.p1.creatures.none { it.ward }).isTrue()
    }

    @Test
    fun `molina's blaster may deal 3 damage when attached to or moved to Molina`() {
        for (take in listOf(true, false)) {
            val played = blasterGame("molina-s-blaster", "armsmaster-molina", "techivore-pulpate")
            played.picks("krump")
            played.confirms(take)
            played.attach("molina-s-blaster", "armsmaster-molina")
            assertThat(played.p2Creature("krump").damage).isEqualTo(if (take) 3 else 0)

            val moved = blasterGame("molina-s-blaster", "armsmaster-molina", "techivore-pulpate")
            moved.attach("molina-s-blaster", "techivore-pulpate")
            moved.picks("armsmaster-molina", "krump")
            moved.confirms(true, true, take)
            moved.reap("techivore-pulpate")
            assertThat(moved.p2Creature("krump").damage).isEqualTo(if (take) 3 else 0)
        }
    }

    @Test
    fun `chan's blaster may use another ready friendly creature`() {
        val played = blasterGame("chan-s-blaster", "commander-chan", "techivore-pulpate", "gub")
        played.reap("techivore-pulpate")
        val offered = played.picks("gub")
        played.confirms(true)
        played.attach("chan-s-blaster", "commander-chan")
        assertThat(offered.single()).containsExactly("gub")
        assertThat(played.p1.amber).isEqualTo(3)

        val declined = blasterGame("chan-s-blaster", "commander-chan", "gub")
        declined.confirms(false)
        declined.attach("chan-s-blaster", "commander-chan")
        assertThat(declined.p1Creature("gub").exhausted).isFalse()

        val moved = blasterGame("chan-s-blaster", "commander-chan", "techivore-pulpate", "gub")
        moved.attach("chan-s-blaster", "techivore-pulpate")
        moved.picks("commander-chan", "gub")
        moved.confirms(true, true, true)
        moved.reap("techivore-pulpate")
        assertThat(moved.p1.amber).isEqualTo(3)
    }

    @Test
    fun `ingram's blaster fully heals a creature of either side when attached to or moved to Ingram`() {
        for (side in listOf("techivore-pulpate", "krump")) {
            val s = blasterGame("ingram-s-blaster", "medic-ingram", "techivore-pulpate")
            val hurt = (s.p1.creatures + s.p2.creatures).single { it.cardId == side }
            hurt.damage = 1
            s.picks(side)
            s.attach("ingram-s-blaster", "medic-ingram")
            assertThat(hurt.damage).isEqualTo(0)
        }
        val other = blasterGame("ingram-s-blaster", "medic-ingram", "techivore-pulpate")
        other.p1Creature("techivore-pulpate").damage = 2
        other.attach("ingram-s-blaster", "techivore-pulpate")
        assertThat(other.p1Creature("techivore-pulpate").damage).isEqualTo(2)
        other.picks("medic-ingram", "techivore-pulpate")
        other.confirms(true, true)
        other.reap("techivore-pulpate")
        assertThat(other.p1Creature("techivore-pulpate").damage).isEqualTo(0)
    }

    // The Colosseum

    private fun colosseum(amber: Int = 6) = scenario {
        player1 {
            house(House.BROBNAR); amber(amber); artifact("the-colosseum")
            listOf("firespitter", "bumpsy", "pingle-who-annoys", "krump", "valdr", "ganger-chieftain", "troll", "foozle").forEach { inPlay(it) }
            deck(*filler)
        }
        player2 {
            listOf("nexus", "bad-penny", "silvertooth", "ronnie-wristclocks", "murkens", "lamindra", "umbra", "redlock").forEach { inPlay(it) }
            deck(*filler)
        }
    }

    private fun Scenario.glory() = p1.artifacts.single().counters["glory"] ?: 0

    private fun Scenario.fightAll(count: Int) {
        chooseHouse(House.BROBNAR)
        listOf(
            "bumpsy" to "bad-penny", "valdr" to "silvertooth", "krump" to "ronnie-wristclocks", "ganger-chieftain" to "lamindra",
            "troll" to "lamindra", "firespitter" to "murkens", "pingle-who-annoys" to "umbra", "foozle" to "redlock"
        ).take(count).forEach { (a, d) -> fight(a, d) }
    }

    @Test
    fun `the colosseum gains glory for each enemy creature destroyed in a fight`() {
        listOf(1 to 1, 2 to 2, 3 to 3, 5 to 4, 6 to 5, 7 to 6, 8 to 7).forEach { (fights, glory) ->
            val s = colosseum()
            s.fightAll(fights)
            assertThat(s.glory()).describedAs("after $fights fights").isEqualTo(glory)
        }
    }

    @Test
    fun `the colosseum gets no glory for our own creature`() {
        val s = colosseum()
        s.chooseHouse(House.BROBNAR)
        s.fight("pingle-who-annoys", "redlock")
        assertThat(s.p1.discard).contains("pingle-who-annoys")
        assertThat(s.glory()).isEqualTo(0)
    }

    @Test
    fun `the colosseum spends 6 glory to forge at current cost`() {
        listOf(Triple(7, 6, 0), Triple(8, 6, 1)).forEach { (fights, amber, left) ->
            val s = colosseum(amber)
            s.fightAll(fights)
            s.action("the-colosseum")
            assertThat(s.p1.keys).isEqualTo(1)
            assertThat(s.p1.amber).isEqualTo(0)
            assertThat(s.glory()).isEqualTo(left)
        }
        val poor = colosseum(4)
        poor.fightAll(8)
        poor.action("the-colosseum")
        assertThat(poor.p1.keys to poor.p1.amber).isEqualTo(0 to 4)
        assertThat(poor.glory()).isEqualTo(1)

        val short = colosseum(4)
        short.fightAll(2)
        short.action("the-colosseum")
        assertThat(short.glory()).isEqualTo(2)
    }

    @Test
    fun `no glory while a ward or armageddon cloak saves the creature`() {
        // keyteki attacks with Gladiodontus (later set); Troll stands in.
        val s = scenario {
            player1 { house(House.SANCTUM); hand("armageddon-cloak"); inPlay("bingle-bangbang"); inPlay("alaka"); deck(*filler) }
            player2 { artifact("the-colosseum"); inPlay("troll"); deck(*filler) }
        }
        s.chooseHouse(House.SANCTUM)
        s.p1Creature("alaka").ward = true
        s.play("armageddon-cloak", target = s.p1Creature("bingle-bangbang").instanceId)
        s.endTurn()
        s.chooseHouse(House.BROBNAR)
        fun glory() = s.p2.artifacts.single().counters["glory"] ?: 0
        s.fight("troll", "alaka")
        assertThat(s.p1Creature("alaka").ward).isFalse()
        assertThat(glory()).isEqualTo(0)
        s.p2Creature("troll").apply { exhausted = false; damage = 0 }
        s.fight("troll", "alaka")
        assertThat(s.p1.discard).contains("alaka")
        assertThat(glory()).isEqualTo(1)
        s.p2Creature("troll").apply { exhausted = false; damage = 0 }
        s.fight("troll", "bingle-bangbang")
        assertThat(s.p1.board()).contains("bingle-bangbang")
        assertThat(glory()).isEqualTo(1)
    }
}
