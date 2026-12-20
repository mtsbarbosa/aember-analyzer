package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.PlayCardAction
import com.aember.analyzer.domain.engine.action.UseArtifactAction
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/**
 * keyteki specs of 03-WC, parity batch 4: Infurnace, Com. Officer Kirby, Sci. Officer Qincan, Transporter Platform and
 * Obsidian Forge. Prompts are scripted through `GameState.cardChooser`, `confirmChooser` and `creaturePicker`.
 * BLOCKED: Infurnace's enhanced-icon case (the engine has no enhancements), the UI prompt-pile cases, Kirby's
 * floating-effect case (needs Helmsman Spears' hand choice).
 */
class WcParityBatch4Test {
    private fun PlayerState.creature(id: String) = creatures.single { it.cardId == id }
    private val filler = List(10) { "dust-pixie" }.toTypedArray()
    private fun Scenario.playable() = ActionGenerator(CoreCardLibrary.create()).generate(game)
        .filterIsInstance<PlayCardAction>().map { it.cardId }
    private fun action(id: String) = CoreCardLibrary.create().scriptFor(id).actionAbilities().single()
    private fun Scenario.canUseArtifact(id: String) = ActionGenerator(CoreCardLibrary.create()).generate(game)
        .filterIsInstance<UseArtifactAction>().any { a -> game.activePlayer().artifacts.any { it.instanceId == a.instanceId && it.cardId == id } }

    private fun Scenario.inst(id: String) = game.players.flatMap { it.creatures }.first { it.cardId == id }.instanceId

    private fun Scenario.pickCards(vararg ids: String) {
        game.cardChooser = { _, options -> ids.map { options.indexOf(it) }.filter { it >= 0 } }
    }

    private fun Scenario.pickCreature(vararg picks: String) {
        val left = picks.toMutableList()
        game.creaturePicker = { _, _, options: List<InPlayCard> -> val want = left.removeFirstOrNull(); options.firstOrNull { it.cardId == want } }
    }

    // ---- infurnace
    private fun infurnace(withSpiders: Boolean = false) = scenario {
        player1 { house(House.DIS); hand("infurnace"); discard("banish", "cull-the-weak"); if (withSpiders) inPlay("ether-spider") }
        player2 { amber(5); hand("mighty-tiger", "snufflegator", "inka-the-spider", "sequis"); discard("fertility-chant", "fogbank"); if (withSpiders) inPlay("ether-spider") }
    }

    @Test
    fun `infurnace may purge no cards`() {
        val s = infurnace()
        s.game.confirmChooser = { _, _ -> false }
        s.pickCards()
        s.play("infurnace")
        assertThat(s.p2.amber).isEqualTo(5)
        assertThat(s.p1.discard).containsExactly("banish", "cull-the-weak")
    }

    @Test
    fun `infurnace purges one or two cards of its own discard pile`() {
        val one = infurnace()
        one.game.confirmChooser = { _, _ -> false }
        one.pickCards("banish")
        one.play("infurnace")
        assertThat(one.p1.purged).containsExactly("banish")
        assertThat(one.p2.amber).isEqualTo(4)
        val two = infurnace()
        two.game.confirmChooser = { _, _ -> false }
        two.pickCards("banish", "cull-the-weak")
        two.play("infurnace")
        assertThat(two.p1.purged).containsExactlyInAnyOrder("banish", "cull-the-weak")
        assertThat(two.p2.amber).isEqualTo(3)
    }

    @Test
    fun `infurnace purges one or two cards of the opponent's discard pile`() {
        val one = infurnace()
        one.game.confirmChooser = { _, _ -> true }
        one.pickCards("fogbank")
        one.play("infurnace")
        assertThat(one.p2.purged).containsExactly("fogbank")
        assertThat(one.p2.amber).isEqualTo(4)
        val two = infurnace()
        two.game.confirmChooser = { _, _ -> true }
        two.pickCards("fogbank", "fertility-chant")
        two.play("infurnace")
        assertThat(two.p2.purged).containsExactlyInAnyOrder("fogbank", "fertility-chant")
        assertThat(two.p2.amber).isEqualTo(0)
    }

    @Test
    fun `infurnace is not affected by ether spider`() {
        val s = infurnace(withSpiders = true)
        s.game.confirmChooser = { _, _ -> true }
        s.pickCards("fogbank", "fertility-chant")
        s.play("infurnace")
        assertThat(s.p2.purged).containsExactlyInAnyOrder("fogbank", "fertility-chant")
        assertThat(s.p2.amber).isEqualTo(0)
    }

    // ---- com-officer-kirby
    private fun kirby() = scenario {
        player1 {
            house(House.STAR_ALLIANCE); inPlay("com-officer-kirby"); inPlay("urchin")
            hand("wild-wormhole", "shadow-self", "navigator-ali", "safe-place", "rocket-boots", "armsmaster-molina"); deck(*filler)
        }
        player2 { inPlay("lamindra"); deck(*filler) }
    }

    @Test
    fun `kirby lets an off-house action, artifact and upgrade be played but not a creature`() {
        val s = kirby()
        s.reap("com-officer-kirby")
        val playable = s.playable()
        assertThat(playable).contains("wild-wormhole", "safe-place", "rocket-boots")
        assertThat(playable).doesNotContain("shadow-self")
    }

    @Test
    fun `kirby does not let a card in play of another house be used`() {
        val s = kirby()
        s.reap("com-officer-kirby")
        val usable = ActionGenerator(CoreCardLibrary.create()).generate(s.game)
            .filterIsInstance<com.aember.analyzer.domain.engine.action.UseCreatureAction>()
            .map { a -> s.p1.creatures.first { it.instanceId == a.instanceId }.cardId }
        assertThat(usable).doesNotContain("urchin")
    }

    @Test
    fun `kirby's allowance is used up by an upgrade of the active house but not by a creature`() {
        fun dis() = scenario {
            player1 { house(House.DIS); hand("exhume", "shooler", "soulkeeper", "alaka-s-brew"); discard("com-officer-kirby"); deck(*filler) }
            player2 { deck(*filler) }
        }
        val up = dis()
        up.play("exhume")
        up.play("soulkeeper", target = up.inst("com-officer-kirby"))
        assertThat(up.playable()).doesNotContain("alaka-s-brew")
        val creature = dis()
        creature.play("exhume")
        creature.play("shooler")
        assertThat(creature.playable()).contains("alaka-s-brew")
    }

    // ---- sci-officer-qincan
    private fun qincan() = scenario {
        player1 { house(House.STAR_ALLIANCE); amber(3); inPlay("ancient-bear"); hand("sci-officer-qincan", "blood-of-titans"); deck(*filler) }
        player2 { amber(4); inPlay("mighty-tiger"); hand("dextre", "krump"); deck(*filler) }
    }.also { it.play("sci-officer-qincan") }

    @Test
    fun `qincan steals when a house with no card in play is chosen`() {
        val s = qincan()
        s.endTurn()
        s.chooseHouse(House.LOGOS)
        assertThat(s.p1.amber).isEqualTo(4)
        assertThat(s.p2.amber).isEqualTo(3)
    }

    @Test
    fun `qincan does not steal when the chosen house is in play`() {
        val s = qincan()
        s.endTurn()
        s.chooseHouse(House.UNTAMED)
        assertThat(s.p1.amber).isEqualTo(3)
        assertThat(s.p2.amber).isEqualTo(4)
    }

    @Test
    fun `qincan applies to both players`() {
        val s = qincan()
        s.endTurn()
        s.chooseHouse(House.UNTAMED)
        s.endTurn()
        s.chooseHouse(House.BROBNAR)
        assertThat(s.p1.amber).isEqualTo(4)
        assertThat(s.p2.amber).isEqualTo(3)
    }

    @Test
    fun `qincan counts the house of an upgrade`() {
        val s = qincan()
        s.endTurn()
        s.chooseHouse(House.UNTAMED)
        s.endTurn()
        s.chooseHouse(House.BROBNAR)
        assertThat(s.p1.amber).isEqualTo(4)
        s.play("blood-of-titans", target = s.inst("ancient-bear"))
        val before = s.p1.amber
        s.endTurn()
        s.chooseHouse(House.BROBNAR)
        assertThat(s.p1.amber).isEqualTo(before)
        assertThat(s.p2.amber).isEqualTo(3)
    }

    // ---- transporter-platform
    private fun platform() = scenario {
        player1 { house(House.STAR_ALLIANCE); hand("cloaking-dongle"); artifact("transporter-platform"); inPlay("captain-val-jericho"); inPlay("medic-ingram"); deck(*filler) }
        player2 { inPlay("urchin"); inPlay("lamindra"); deck(*filler) }
    }

    @Test
    fun `transporter platform with no creature does nothing`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); artifact("transporter-platform"); deck(*filler) }; player2 { deck(*filler) } }
        s.useAbility("transporter-platform", action("transporter-platform"))
        assertThat(s.p1.hand).isEmpty()
    }

    @Test
    fun `transporter platform offers only friendly creatures and returns the chosen one`() {
        val s = platform()
        val offered = mutableListOf<String>()
        s.game.creaturePicker = { _, _, options -> offered += options.map { it.cardId }; options.firstOrNull { it.cardId == "captain-val-jericho" } }
        s.useAbility("transporter-platform", action("transporter-platform"))
        assertThat(offered).containsExactlyInAnyOrder("captain-val-jericho", "medic-ingram")
        assertThat(s.p1.hand).contains("captain-val-jericho")
        assertThat(s.p1.creatures.map { it.cardId }).containsExactly("medic-ingram")
    }

    @Test
    fun `transporter platform does not return a warded creature but uses up the ward`() {
        val s = platform()
        s.p1.creature("medic-ingram").ward = true
        s.pickCreature("medic-ingram")
        s.useAbility("transporter-platform", action("transporter-platform"))
        assertThat(s.p1.creatures.map { it.cardId }).contains("medic-ingram")
        assertThat(s.p1.creature("medic-ingram").ward).isFalse()
    }

    @Test
    fun `transporter platform returns the creature and its upgrades`() {
        val s = platform()
        s.play("cloaking-dongle", target = s.inst("captain-val-jericho"))
        s.pickCreature("captain-val-jericho")
        s.useAbility("transporter-platform", action("transporter-platform"))
        assertThat(s.p1.hand).contains("cloaking-dongle", "captain-val-jericho")
    }

    @Test
    fun `transporter platform returns only the upgrades of a warded creature`() {
        val s = platform()
        s.play("cloaking-dongle", target = s.inst("medic-ingram"))
        s.p1.creature("medic-ingram").ward = true
        s.pickCreature("medic-ingram")
        s.useAbility("transporter-platform", action("transporter-platform"))
        assertThat(s.p1.hand).contains("cloaking-dongle")
        assertThat(s.p1.creatures.map { it.cardId }).contains("medic-ingram")
        assertThat(s.p1.creature("medic-ingram").ward).isFalse()
    }

    @Test
    fun `transporter platform sends every upgrade and the creature to their owners`() {
        val s = scenario {
            player1 { house(House.DIS); hand("collar-of-subordination"); artifact("transporter-platform"); inPlay("captain-val-jericho"); deck(*filler) }
            player2 { house(House.UNTAMED); inPlay("urchin"); inPlay("lamindra"); hand("way-of-the-bear"); deck(*filler) }
        }
        s.play("collar-of-subordination", target = s.inst("lamindra"), flank = 0)
        s.endTurn()
        s.chooseHouse(House.UNTAMED)
        s.play("way-of-the-bear", target = s.inst("lamindra"))
        s.endTurn()
        s.chooseHouse(House.STAR_ALLIANCE)
        s.pickCreature("lamindra")
        s.useAbility("transporter-platform", action("transporter-platform"))
        assertThat(s.p1.hand).contains("collar-of-subordination")
        assertThat(s.p2.hand).contains("way-of-the-bear", "lamindra")
        assertThat(s.p1.creatures.map { it.cardId }).doesNotContain("lamindra")
    }

    @Test
    fun `transporter platform can be used through poltergeist on the user's own creature`() {
        val s = scenario {
            player1 { house(House.STAR_ALLIANCE); artifact("transporter-platform"); inPlay("captain-val-jericho"); deck(*filler) }
            player2 { house(House.DIS); hand("soulkeeper", "poltergeist"); inPlay("lamindra"); deck(*filler) }
        }
        s.endTurn()
        s.chooseHouse(House.DIS)
        s.play("soulkeeper", target = s.inst("lamindra"))
        s.play("poltergeist")
        assertThat(s.p2.hand).contains("lamindra", "soulkeeper")
        assertThat(s.p1.artifacts).isEmpty()
        assertThat(s.p1.discard).contains("transporter-platform")
    }

    @Test
    fun `transporter platform costs the amber tentacus charges`() {
        val s = scenario {
            player1 { house(House.STAR_ALLIANCE); hand("cloaking-dongle"); artifact("transporter-platform"); inPlay("medic-ingram"); deck(*filler) }
            player2 { house(House.DIS); hand("tentacus"); deck(*filler) }
        }
        s.endTurn()
        s.chooseHouse(House.DIS)
        s.play("tentacus")
        s.endTurn()
        s.chooseHouse(House.STAR_ALLIANCE)
        s.play("cloaking-dongle", target = s.inst("medic-ingram"))
        assertThat(s.p1.amber).isEqualTo(1)
        s.pickCreature("medic-ingram")
        s.useAbility("transporter-platform", action("transporter-platform"))
        assertThat(s.p1.hand).contains("medic-ingram", "cloaking-dongle")
        assertThat(s.p1.amber).isEqualTo(0)
    }

    @Test
    fun `transporter platform cannot be used without the amber tentacus charges`() {
        val s = scenario {
            player1 { house(House.STAR_ALLIANCE); artifact("transporter-platform"); inPlay("medic-ingram"); deck(*filler) }
            player2 { house(House.DIS); hand("tentacus"); deck(*filler) }
        }
        s.endTurn()
        s.chooseHouse(House.DIS)
        s.play("tentacus")
        s.endTurn()
        s.chooseHouse(House.STAR_ALLIANCE)
        assertThat(s.canUseArtifact("transporter-platform")).isFalse()
    }

    // ---- obsidian-forge
    private fun forge(soul: Boolean = false, amber: Int = 6) = scenario {
        player1 {
            house(House.DIS); amber(0); artifact("obsidian-forge")
            listOf("groke", "hebe-the-huge", "ganger-chieftain", "bellowing-patrizate", "king-of-the-crag", "brammo", "bingle-bangbang", "firespitter").forEach { inPlay(it) }
            if (soul) artifact("soul-snatcher"); deck(*filler)
        }
        player2 { inPlay("mighty-tiger"); inPlay("hunting-witch"); hand("foggify", "miasma"); deck(*filler) }
    }.also { it.p1.amber = amber }

    private val six = arrayOf("groke", "hebe-the-huge", "ganger-chieftain", "bellowing-patrizate", "king-of-the-crag", "brammo")
    private val forgeAction = "Sacrifice any number of friendly creatures. Then you may forge a key at +6A, reduced by 1A for each creature sacrificed"

    @Test
    fun `obsidian forge forges at 6 after destroying six creatures`() {
        val s = forge()
        s.pickCards(*six)
        s.useAbility("obsidian-forge", forgeAction)
        assertThat(s.p1.discard).contains(*six)
        assertThat(s.p1.keys).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(0)
        assertThat(s.p1.artifacts).isEmpty()
    }

    @Test
    fun `obsidian forge forges at 4 after destroying eight creatures`() {
        val s = forge()
        s.pickCards(*six, "bingle-bangbang", "firespitter")
        s.useAbility("obsidian-forge", forgeAction)
        assertThat(s.p1.creatures).isEmpty()
        assertThat(s.p1.keys).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(2)
    }

    @Test
    fun `obsidian forge can use soul snatcher amber`() {
        val s = forge(soul = true, amber = 0)
        s.pickCards(*six)
        s.useAbility("obsidian-forge", forgeAction)
        assertThat(s.p1.keys).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(0)
    }

    @Test
    fun `obsidian forge with no creature destroyed forges at 12`() {
        val s = scenario { player1 { house(House.DIS); artifact("obsidian-forge"); deck(*filler) }; player2 { deck(*filler) } }
        s.p1.amber = 12
        s.pickCards()
        s.useAbility("obsidian-forge", forgeAction)
        assertThat(s.p1.keys).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(0)
    }

    @Test
    fun `obsidian forge works after miasma`() {
        val s = scenario { player1 { house(House.DIS); artifact("obsidian-forge"); deck(*filler) }; player2 { house(House.SHADOWS); hand("miasma"); deck(*filler) } }
        s.p1.amber = 13
        s.endTurn()
        s.chooseHouse(House.SHADOWS)
        s.play("miasma")
        s.endTurn()
        assertThat(s.p1.amber).isEqualTo(13)
        s.chooseHouse(House.DIS)
        s.pickCards()
        s.useAbility("obsidian-forge", forgeAction)
        assertThat(s.p1.keys).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p1.artifacts).isEmpty()
    }
}
