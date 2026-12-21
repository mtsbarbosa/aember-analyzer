package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.engine.action.ActionAbilityUse
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.ReapUse
import com.aember.analyzer.domain.engine.action.UseCreatureAction
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/**
 * keyteki specs of 03-WC, parity batch 26: The Grim Reaper, Imperial Road, Noname, Snaglet, Tertiate, Alaka, Overrun, Igon the Green,
 * Ragnarok and Harvest Time.
 */
class WcParityBatch26Test {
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

    private fun Scenario.nextTurnOf(house: House) {
        endTurn()
        chooseHouse(house)
    }

    // The Grim Reaper

    @Test
    fun `the grim reaper enters ready only when haunted`() {
        fun reaper(discarded: Int) = scenario {
            player1 { house(House.BROBNAR); hand("the-grim-reaper"); discard(*Array(discarded) { "poke" }) }
            player2 { discard(*Array(10) { "poke" }) }
        }.also { it.play("the-grim-reaper") }.p1.creature("the-grim-reaper").exhausted
        assertThat(reaper(9)).isTrue()
        assertThat(reaper(10)).isFalse()
    }

    @Test
    fun `the grim reaper may purge itself`() {
        val s = scenario { player1 { house(House.BROBNAR); inPlay("the-grim-reaper") } }
        s.reap("the-grim-reaper")
        assertThat(s.p1.purged).containsExactly("the-grim-reaper")
    }

    @Test
    fun `the grim reaper purges a chosen enemy and friend`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("the-grim-reaper"); inPlay("troll") }
            player2 { inPlay("krump"); inPlay("groggins") }
        }
        val offered = s.picks("groggins", "troll")
        s.reap("the-grim-reaper")
        assertThat(offered[0]).containsExactlyInAnyOrder("krump", "groggins")
        assertThat(offered[1]).containsExactlyInAnyOrder("the-grim-reaper", "troll")
        assertThat(s.p2.purged).containsExactly("groggins")
        assertThat(s.p1.purged).containsExactly("troll")
    }

    // Imperial Road

    private fun road(vararg hand: String) = scenario {
        player1 { house(House.UNTAMED); artifact("imperial-road"); hand(*hand); deck(*filler) }
        player2 { amber(1); inPlay("krump"); deck(*filler) }
    }

    @Test
    fun `imperial road does nothing without a Saurian creature`() {
        val s = road("flaxia", "tantadlin", "troll")
        s.action("imperial-road")
        assertThat(s.p1.creatures).isEmpty()
        assertThat(s.p1.hand).hasSize(3)
    }

    @Test
    fun `imperial road plays a chosen Saurian creature stunned`() {
        val s = road("flaxia", "tantadlin", "troll", "grimlocus-dux", "tribune-pompitus")
        val offered = s.chooses("grimlocus-dux")
        s.action("imperial-road")
        assertThat(offered.first()).containsExactlyInAnyOrder("grimlocus-dux", "tribune-pompitus")
        assertThat(s.p1.creature("grimlocus-dux").stun).isTrue()
        s.nextTurnOf(House.BROBNAR)
        s.nextTurnOf(House.UNTAMED)
        s.action("imperial-road")
        assertThat(s.p1.creature("tribune-pompitus").stun).isTrue()
        s.nextTurnOf(House.BROBNAR)
        s.nextTurnOf(House.UNTAMED)
        s.action("imperial-road")
        assertThat(s.p1.creatures).hasSize(2)
        assertThat(s.p1.artifacts.single().exhausted).isTrue()
    }

    // LATER-SET: Bestiarii Urso unstunning itself on play (docs/fidelity/wc-later-set-notes.md).

    // Noname

    private fun noname() = scenario {
        player1 { house(House.DIS); hand("noname"); discard("banish", "cull-the-weak") }
        player2 { amber(5); hand("mighty-tiger"); discard("fertility-chant", "fogbank") }
    }

    @Test
    fun `noname purges a card from either discard pile`() {
        val s = noname()
        val offered = s.chooses("banish")
        s.play("noname")
        assertThat(offered.first()).containsExactlyInAnyOrder("fertility-chant", "fogbank", "banish", "cull-the-weak")
        assertThat(s.p1.purged).containsExactly("banish")
        assertThat(s.p1.creature("noname").power).isEqualTo(2)
    }

    @Test
    fun `noname counts every purged card`() {
        val s = noname()
        s.chooses("fogbank")
        s.p1.purged.add("poke")
        s.play("noname")
        assertThat(s.p2.purged).containsExactly("fogbank")
        assertThat(s.p1.creature("noname").power).isEqualTo(3)
    }

    // Snaglet

    private fun snaglet() = scenario {
        player1 { house(House.DIS); inPlay("snaglet"); deck(*filler) }
        player2 { inPlay("snufflegator"); inPlay("troll"); deck(*filler) }
    }.also { it.p1.amber = 4; it.p2.amber = 2 }

    @Test
    fun `snaglet steals 2 when the named house is chosen`() {
        val s = snaglet()
        val offered = s.chooses("BROBNAR")
        s.action("snaglet")
        assertThat(offered.first()).contains("LOGOS", "BROBNAR")
        s.nextTurnOf(House.BROBNAR)
        assertThat(s.p1.amber).isEqualTo(6)
        assertThat(s.p2.amber).isEqualTo(0)
    }

    @Test
    fun `snaglet steals nothing for another house`() {
        val s = snaglet()
        s.chooses("BROBNAR")
        s.action("snaglet")
        s.nextTurnOf(House.UNTAMED)
        assertThat(s.p1.amber).isEqualTo(4)
        assertThat(s.p2.amber).isEqualTo(2)
    }

    @Test
    fun `snaglet's trap stays when it leaves play and lasts one turn`() {
        val s = snaglet()
        s.chooses("BROBNAR")
        s.action("snaglet")
        s.p1.creatures.clear()
        s.nextTurnOf(House.BROBNAR)
        assertThat(s.p1.amber).isEqualTo(6)
        s.p2.amber = 2
        s.nextTurnOf(House.DIS)
        s.p1.amber = 4
        s.nextTurnOf(House.BROBNAR)
        assertThat(s.p2.amber).isEqualTo(2)
    }

    // LATER-SET: Snaglet used together with Tachyon Manifold.

    // Tertiate

    private val nine = arrayOf("lamindra", "redlock", "gub", "shooler", "dextre", "archimedes", "helper-bot", "spyyyder", "skullion")

    @Test
    fun `tertiate with no creatures only gives its amber`() {
        val s = scenario { player1 { house(House.SAURIAN); hand("tertiate", "brutodon-auxiliary") }; player2 { hand(*nine) } }
        s.play("tertiate")
        assertThat(s.p1.amber).isEqualTo(1)
    }

    @Test
    fun `tertiate destroys the only friendly creature`() {
        val s = scenario { player1 { house(House.SAURIAN); inPlay("skullion"); hand("tertiate") } }
        s.play("tertiate")
        assertThat(s.p1.discard).contains("skullion")
    }

    @Test
    fun `tertiate destroys a third of the enemies rounded up, chosen`() {
        val s = scenario {
            player1 { house(House.SAURIAN); hand("tertiate") }
            player2 { listOf("lamindra", "redlock", "gub", "shooler", "dextre").forEach { inPlay(it) } }
        }
        s.picks("gub", "lamindra")
        s.play("tertiate")
        assertThat(s.p2.board()).containsExactly("redlock", "shooler", "dextre")
    }

    @Test
    fun `tertiate takes both sides`() {
        val s = scenario {
            player1 { house(House.SAURIAN); listOf("brutodon-auxiliary", "krump", "troll", "groggins").forEach { inPlay(it) }; hand("tertiate") }
            player2 { nine.forEach { inPlay(it) } }
        }
        val offered = s.picks("skullion", "spyyyder", "lamindra", "krump", "troll")
        s.play("tertiate")
        assertThat(offered.first()).containsExactlyInAnyOrder(*nine)
        assertThat(s.p1.board()).containsExactly("brutodon-auxiliary", "groggins")
        assertThat(s.p2.board()).hasSize(6).doesNotContain("skullion", "spyyyder", "lamindra")
    }

    // Alaka

    private fun alaka() = scenario {
        player1 { house(House.BROBNAR); hand("alaka"); inPlay("mugwump"); inPlay("brammo"); inPlay("shorty"); deck(*filler) }
        player2 { inPlay("nexus"); inPlay("briar-grubbling"); deck(*filler) }
    }

    private fun Scenario.alakaExhausted(): Boolean {
        play("alaka")
        return p1.creature("alaka").exhausted
    }

    @Test
    fun `alaka enters ready after a fight`() {
        assertThat(alaka().also { it.fight("mugwump", "nexus") }.alakaExhausted()).isFalse()
        assertThat(alaka().also { it.fight("shorty", "nexus") }.alakaExhausted()).isFalse()
        val s = alaka().also { it.fight("brammo", "briar-grubbling") }
        assertThat(s.p1.discard).contains("brammo")
        assertThat(s.alakaExhausted()).isFalse()
    }

    @Test
    fun `alaka enters exhausted without a fight this turn`() {
        assertThat(alaka().alakaExhausted()).isTrue()
        val s = alaka()
        s.fight("mugwump", "nexus")
        s.nextTurnOf(House.SHADOWS)
        s.nextTurnOf(House.BROBNAR)
        assertThat(s.alakaExhausted()).isTrue()
    }

    // Overrun

    private fun overrun() = scenario {
        player1 {
            house(House.BROBNAR); hand("overrun", "ballcano", "exile")
            listOf("brammo", "ganger-chieftain", "foozle", "culf-the-quiet", "wardrummer").forEach { inPlay(it) }
            deck(*filler)
        }
        player2 { inPlay("silvertooth"); inPlay("bad-penny"); inPlay("umbra"); hand("lamindra"); deck(*filler) }
    }.also { it.p1.amber = 3; it.p2.amber = 5 }

    @Test
    fun `overrun needs 3 destroyed enemy creatures`() {
        val s = overrun()
        s.fight("brammo", "silvertooth")
        s.fight("ganger-chieftain", "bad-penny")
        s.play("overrun")
        assertThat(s.p2.amber).isEqualTo(5)
    }

    @Test
    fun `overrun takes 2 amber and counts only this turn`() {
        val s = overrun()
        s.fight("brammo", "silvertooth")
        s.fight("ganger-chieftain", "bad-penny")
        s.fight("foozle", "umbra")
        s.play("overrun")
        assertThat(s.p2.amber).isEqualTo(3)
        s.nextTurnOf(House.SHADOWS)
        s.nextTurnOf(House.BROBNAR)
        s.p1.discard.remove("overrun")
        s.p1.hand.add("overrun")
        val before = s.p2.amber
        s.play("overrun")
        assertThat(s.p2.amber).isEqualTo(before)
    }

    @Test
    fun `overrun does not count warded creatures`() {
        val s = overrun()
        s.p2.creatures.forEach { it.ward = true }
        s.play("ballcano")
        assertThat(s.p2.creatures).hasSize(3)
        s.play("overrun")
        assertThat(s.p2.amber).isEqualTo(5)
    }

    // Igon the Green

    private fun igon() = scenario {
        player1 { house(House.BROBNAR); hand("igon-the-terrible", "igon-the-terrible"); inPlay("igon-the-green"); deck(*filler) }
        player2 { inPlay("mother"); inPlay("troll"); inPlay("dextre"); deck(*filler) }
    }

    private fun List<String>.terribles() = count { it == "igon-the-terrible" }

    @Test
    fun `igon the green is purged`() {
        val s = igon()
        s.fight("igon-the-green", "troll")
        assertThat(s.p1.purged).containsExactly("igon-the-green")
        assertThat(s.p1.hand.terribles()).isEqualTo(2)
    }

    @Test
    fun `igon the green does not fetch an archived Igon the Terrible`() {
        val s = igon()
        s.p1.hand.remove("igon-the-terrible")
        s.p1.archives.add("igon-the-terrible")
        s.fight("igon-the-green", "troll")
        assertThat(s.p1.archives).contains("igon-the-terrible")
        assertThat(s.p1.hand.terribles()).isEqualTo(1)
    }

    @Test
    fun `igon the green returns one Igon the Terrible`() {
        val s = igon()
        s.play("igon-the-terrible")
        s.play("igon-the-terrible")
        assertThat(s.p1.discard.terribles()).isEqualTo(2)
        s.fight("igon-the-green", "troll")
        assertThat(s.p1.purged).containsExactly("igon-the-green")
        assertThat(s.p1.hand.terribles()).isEqualTo(1)
        assertThat(s.p1.discard.terribles()).isEqualTo(1)
    }

    @Test
    fun `a warded igon the green stays`() {
        val s = igon()
        s.play("igon-the-terrible")
        s.p1.creature("igon-the-green").ward = true
        s.fight("igon-the-green", "troll")
        assertThat(s.p1.board()).contains("igon-the-green")
        assertThat(s.p1.discard.terribles()).isEqualTo(1)
    }

    // Ragnarok

    private fun ragnarok() = scenario {
        player1 { house(House.BROBNAR); listOf("troll", "krump", "shorty", "brammo").forEach { inPlay(it) }; hand("ragnarok"); deck(*filler) }
        player2 { inPlay("lamindra"); inPlay("helper-bot"); inPlay("briar-grubbling"); hand("dextre"); deck(*filler) }
    }.also { it.p2.amber = 4; it.play("ragnarok") }

    @Test
    fun `ragnarok stops reaping and pays for fights, then destroys every creature`() {
        val s = ragnarok()
        val start = s.p1.amber
        assertThat(ActionGenerator(CoreCardLibrary.create()).generate(s.game).filterIsInstance<UseCreatureAction>().map { it.useType })
            .isNotEmpty().doesNotContain(ReapUse)
        s.fight("troll", "lamindra")
        assertThat(s.p1.amber).isEqualTo(start + 1)
        s.fight("krump", "lamindra")
        assertThat(s.p1.amber).isEqualTo(start + 2)
        s.endTurn()
        assertThat(s.p1.creatures).isEmpty()
        assertThat(s.p2.creatures).isEmpty()
    }

    @Test
    fun `ragnarok pays for a kill by assault and a death by hazardous`() {
        val s = ragnarok()
        val start = s.p1.amber
        s.fight("shorty", "helper-bot")
        assertThat(s.p1.amber).isEqualTo(start + 1)
        s.fight("brammo", "briar-grubbling")
        assertThat(s.p1.amber).isEqualTo(start + 2)
    }

    @Test
    fun `ragnarok lasts one turn`() {
        val s = ragnarok()
        s.nextTurnOf(House.LOGOS)
        s.play("dextre")
        s.p2.creature("dextre").exhausted = false
        s.reap("dextre")
        s.endTurn()
        assertThat(s.p2.board()).containsExactly("dextre")
    }

    @Test
    fun `ragnarok and redlock`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("redlock"); hand("ragnarok"); deck(*filler) }
            player2 { inPlay("lamindra"); inPlay("helper-bot"); deck(*filler) }
        }
        s.play("ragnarok")
        val start = s.p1.amber
        s.endTurn()
        assertThat(s.p1.amber).isEqualTo(start + 1)
        assertThat(s.p1.discard).contains("redlock")
    }

    // Harvest Time

    private fun harvest(warded: Boolean): Scenario {
        val s = scenario {
            player1 { house(House.DIS); hand("harvest-time", "collar-of-subordination"); listOf("gamgee", "bad-penny", "troll").forEach { inPlay(it) } }
            player2 { inPlay("knuckles-bolton"); inPlay("pip-pip"); inPlay("lamindra") }
        }
        s.p1.amber = 2
        s.p2.amber = 2
        s.play("collar-of-subordination", target = s.p2.creature("lamindra").instanceId)
        if (warded) s.p1.creature("gamgee").ward = true
        val offered = s.chooses("thief")
        s.play("harvest-time")
        assertThat(offered.first()).contains("thief")
        assertThat(s.p1.board()).contains("troll")
        assertThat(s.p2.board()).containsExactly("pip-pip")
        return s
    }

    @Test
    fun `harvest time purges the trait and pays the controllers`() {
        val s = harvest(warded = false)
        assertThat(s.p1.board()).containsExactly("troll")
        assertThat(s.p1.amber).isEqualTo(5)
        assertThat(s.p2.amber).isEqualTo(3)
    }

    @Test
    fun `harvest time pays nothing for a warded creature`() {
        val s = harvest(warded = true)
        assertThat(s.p1.creature("gamgee").ward).isFalse()
        assertThat(s.p1.amber).isEqualTo(4)
        assertThat(s.p2.amber).isEqualTo(3)
    }
}
