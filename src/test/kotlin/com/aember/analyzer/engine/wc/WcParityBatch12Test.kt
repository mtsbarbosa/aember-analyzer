package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.PlayCardAction
import com.aember.analyzer.domain.engine.action.UseCreatureAction
import com.aember.analyzer.engine.support.CoreCardLibrary
import org.junit.jupiter.api.Test

/**
 * keyteki specs of 03-WC, parity batch 12: Stilt-Kin, Stomp, Spike Trap, Narp, Reassembling Automaton, Musthic Murmook,
 * Lilithal, Kangaphant, Imprinted Murmook, First Officer Frane, Exile, CXO Taber, Data Forge and Sci. Officer Morpheus.
 * BLOCKED: Morpheus' Sea Urchin case (no such cards in the catalog) and Kangaphant's chat-log spec.
 */
class WcParityBatch12Test {
    private fun PlayerState.creature(id: String) = creatures.single { it.cardId == id }
    private val filler = List(10) { "dust-pixie" }.toTypedArray()

    private fun Scenario.confirms(vararg answers: Boolean) {
        val left = answers.toMutableList()
        game.confirmChooser = { _, _ -> left.removeFirstOrNull() }
    }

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

    // ---- stilt-kin
    private fun stiltKin() = scenario {
        player1 { house(House.BROBNAR); inPlay("stilt-kin"); hand("cowfyne", "little-rapscal"); deck(*filler) }
        player2 { inPlay("looter-goblin"); inPlay("nexus"); inPlay("troll"); deck(*filler) }
    }

    @Test
    fun `stilt-kin readies and fights when a giant is played adjacent`() {
        val s = stiltKin()
        s.reap("stilt-kin")
        s.play("cowfyne")
        assertThat(s.p2.creature("troll").damage).isEqualTo(2)
        assertThat(s.p1.creature("stilt-kin").damage).isEqualTo(0)
    }

    @Test
    fun `stilt-kin does not ready and fight when a non-giant is played adjacent`() {
        val s = stiltKin()
        s.reap("stilt-kin")
        s.play("little-rapscal")
        assertThat(s.p2.creature("troll").damage).isEqualTo(0)
        assertThat(s.p1.creature("stilt-kin").exhausted).isTrue()
    }

    // ---- stomp
    private fun stomp() = scenario {
        player1 { house(House.SAURIAN); hand("stomp"); inPlay("terrordactyl"); inPlay("dextre"); deck(*filler) }
        player2 { inPlay("troll"); inPlay("nexus"); inPlay("urchin"); inPlay("shadow-self"); deck(*filler) }
    }

    @Test
    fun `stomp does not exalt when the target survives`() {
        val s = stomp()
        val offered = s.picks("troll")
        s.play("stomp")
        assertThat(offered.first()).contains("terrordactyl", "nexus", "troll")
        assertThat(s.p2.creature("troll").damage).isEqualTo(5)
        assertThat(s.p1.creatures.sumOf { it.capturedAmber }).isEqualTo(0)
    }

    @Test
    fun `stomp exalts a friendly creature of choice when the target is destroyed`() {
        val s = stomp()
        val offered = s.picks("nexus", "dextre")
        s.play("stomp")
        assertThat(s.p2.creatures.map { it.cardId }).doesNotContain("nexus")
        assertThat(s.p2.discard).contains("nexus")
        assertThat(offered[1]).containsExactlyInAnyOrder("terrordactyl", "dextre")
        assertThat(s.p1.creature("dextre").capturedAmber).isEqualTo(1)
    }

    @Test
    fun `stomp does not exalt when the creature destroyed is not the target`() {
        val s = stomp()
        s.p2.creature("shadow-self").damage = 5
        s.picks("urchin")
        s.play("stomp")
        assertThat(s.p2.creature("urchin").damage).isEqualTo(0)
        assertThat(s.p2.creatures.map { it.cardId }).doesNotContain("shadow-self")
        assertThat(s.p1.creatures.sumOf { it.capturedAmber }).isEqualTo(0)
    }

    // ---- spike-trap
    @Test
    fun `spike trap destroys itself`() {
        val s = scenario {
            player1 { house(House.DIS); amber(1); artifact("spike-trap"); hand("lifeward"); deck(*filler) }
            player2 { amber(4); hand("brammo", "gub", "firespitter"); deck(*filler) }
        }
        s.useAbility("spike-trap", "Omni")
        assertThat(s.p1.artifacts.map { it.cardId }).doesNotContain("spike-trap")
        assertThat(s.p1.discard).contains("spike-trap")
    }

    @Test
    fun `spike trap deals 3 damage to each flank creature`() {
        val s = scenario {
            player1 { house(House.DIS); amber(1); inPlay("flaxia"); artifact("spike-trap"); hand("lifeward"); deck(*filler) }
            player2 { amber(4); inPlay("brammo"); inPlay("gub"); inPlay("firespitter"); deck(*filler) }
        }
        s.useAbility("spike-trap", "Omni")
        assertThat(s.p1.discard).contains("spike-trap")
        assertThat(s.p1.creature("flaxia").damage).isEqualTo(3)
        assertThat(s.p2.creature("brammo").damage).isEqualTo(2)
        assertThat(s.p2.creature("firespitter").damage).isEqualTo(2)
        assertThat(s.p2.creature("gub").damage).isEqualTo(0)
    }

    // ---- narp
    @Test
    fun `narp stops its neighbors from reaping`() {
        val s = scenario { player1 { house(House.BROBNAR); inPlay("troll"); inPlay("narp"); inPlay("drummernaut"); deck(*filler) }; player2 { amber(7); deck(*filler) } }
        s.reap("narp")
        assertThat(s.p1.amber).isEqualTo(1)
        val gen = com.aember.analyzer.domain.engine.action.ActionGenerator(com.aember.analyzer.engine.support.CoreCardLibrary.create())
        val reapers = gen.generate(s.game).filterIsInstance<com.aember.analyzer.domain.engine.action.UseCreatureAction>()
            .filter { it.useType is com.aember.analyzer.domain.engine.action.ReapUse }
        assertThat(reapers).isEmpty()
    }

    // ---- reassembling-automaton
    private fun automaton(withPipPip: Boolean) = scenario {
        player1 { house(House.LOGOS); inPlay("reassembling-automaton"); if (withPipPip) inPlay("pip-pip"); deck(*filler) }
        player2 { amber(1); inPlay("nexus"); inPlay("troll"); inPlay("dodger"); deck(*filler) }
    }

    @Test
    fun `reassembling automaton fully heals, is not destroyed, is exhausted and moves to the chosen flank`() {
        val s = automaton(true)
        s.confirms(true)
        s.fight("reassembling-automaton", "troll")
        val automaton = s.p1.creature("reassembling-automaton")
        assertThat(automaton.damage).isEqualTo(0)
        assertThat(automaton.exhausted).isTrue()
        assertThat(s.p1.creatures.indexOf(automaton)).isEqualTo(1)
    }

    @Test
    fun `reassembling automaton moves to the left flank when told to`() {
        val s = automaton(true)
        s.confirms(false)
        s.fight("reassembling-automaton", "troll")
        assertThat(s.p1.creatures.map { it.cardId }).containsExactly("reassembling-automaton", "pip-pip")
        assertThat(s.p1.creatures.first().damage).isEqualTo(0)
    }

    @Test
    fun `reassembling automaton is destroyed when no other creature is in play`() {
        val s = automaton(false)
        s.fight("reassembling-automaton", "troll")
        assertThat(s.p1.creatures).isEmpty()
        assertThat(s.p1.discard).contains("reassembling-automaton")
    }

    // ---- musthic-murmook
    private fun murmook() = scenario {
        player1 { house(House.UNTAMED); amber(5); hand("musthic-murmook"); inPlay("batdrone"); discard("tocsin", "batdrone"); deck(*filler) }
        player2 { amber(6); inPlay("mighty-tiger"); inPlay("snufflegator"); hand("inka-the-spider", "sequis"); discard("flaxia", "nexus"); deck(*filler) }
    }

    @Test
    fun `musthic murmook deals 4 damage to a creature of any side`() {
        val s = murmook()
        val offered = s.picks("snufflegator")
        s.play("musthic-murmook")
        assertThat(offered.first()).contains("batdrone", "mighty-tiger", "snufflegator")
        assertThat(s.p2.discard).contains("snufflegator")
    }

    @Test
    fun `musthic murmook raises the key cost for both players`() {
        val s = murmook()
        s.picks("snufflegator")
        s.play("musthic-murmook")
        s.p1.amber = 6 // a scenario with 6 amber would forge at its own start
        s.endTurn()
        assertThat(s.p2.keys).isEqualTo(0)
        assertThat(s.p2.amber).isEqualTo(6)
        s.endTurn()
        assertThat(s.p1.keys).isEqualTo(0)
        assertThat(s.p1.amber).isEqualTo(6)
    }

    // ---- lilithal
    private fun lilithal() = scenario {
        player1 { house(House.DIS); inPlay("lilithal"); deck(*filler) }
        player2 { amber(3); inPlay("lamindra"); deck(*filler) }
    }

    @Test
    fun `lilithal captures 1A on reap`() {
        val s = lilithal()
        s.reap("lilithal")
        assertThat(s.p1.creature("lilithal").capturedAmber).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(2)
    }

    @Test
    fun `lilithal captures 1A on fight`() {
        val s = lilithal()
        s.fight("lilithal", "lamindra")
        assertThat(s.p1.creature("lilithal").capturedAmber).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(2)
    }

    @Test
    fun `lilithal captures nothing when the opponent has no amber`() {
        val s = lilithal()
        s.p2.amber = 0
        s.reap("lilithal")
        assertThat(s.p1.creature("lilithal").capturedAmber).isEqualTo(0)
        assertThat(s.p2.amber).isEqualTo(0)
    }

    // ---- kangaphant
    private fun kangaphant() = scenario {
        player1 { house(House.UNTAMED); inPlay("dust-pixie"); inPlay("kangaphant"); inPlay("snufflegator"); inPlay("duskwitch"); hand("song-of-the-wild", "dew-faerie"); deck(*filler) }
        player2 { inPlay("mighty-tiger"); inPlay("grabber-jammer"); deck(*filler) }
    }

    @Test
    fun `kangaphant gives every creature a reap that destroys it`() {
        val s = kangaphant()
        s.reap("dust-pixie")
        s.reap("duskwitch")
        s.reap("snufflegator")
        assertThat(s.p1.amber).isEqualTo(3)
        assertThat(s.p1.discard).contains("dust-pixie", "snufflegator", "duskwitch")
        s.endTurn()
        s.chooseHouse(House.UNTAMED)
        s.reap("mighty-tiger")
        assertThat(s.p2.amber).isEqualTo(1)
        assertThat(s.p2.discard).contains("mighty-tiger")
    }

    @Test
    fun `kangaphant's gift ends when it is destroyed`() {
        val s = kangaphant()
        s.reap("kangaphant")
        s.reap("snufflegator")
        assertThat(s.p1.discard).contains("kangaphant")
        assertThat(s.p1.creatures.map { it.cardId }).contains("snufflegator")
        assertThat(s.p1.amber).isEqualTo(2)
    }

    // ---- imprinted-murmook
    @Test
    fun `imprinted murmook cuts only its controller's key cost`() {
        val s = scenario {
            player1 { house(House.UNTAMED); amber(4); inPlay("imprinted-murmook"); deck(*filler) }
            player2 { amber(5); inPlay("bad-penny"); deck(*filler) }
        }
        s.endTurn() // 4 amber: no forge at the scenario's own start
        assertThat(s.p2.amber).isEqualTo(5)
        assertThat(s.p2.keys).isEqualTo(0)
        s.p1.amber = 5
        s.chooseHouse(House.SHADOWS)
        s.endTurn()
        assertThat(s.p1.keys).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(0)
    }

    // ---- first-officer-frane
    private fun frane(onBoard: Boolean) = scenario {
        player1 {
            house(House.STAR_ALLIANCE); inPlay("lieutenant-khrkhar"); deck(*filler)
            if (onBoard) inPlay("first-officer-frane") else hand("first-officer-frane")
        }
        player2 { amber(2); inPlay("dust-pixie"); deck(*filler) }
    }

    @Test
    fun `first officer frane lets a friendly creature capture 1A when played`() {
        val s = frane(false)
        val offered = s.picks("first-officer-frane")
        s.play("first-officer-frane")
        assertThat(offered.single()).containsExactlyInAnyOrder("first-officer-frane", "lieutenant-khrkhar")
        assertThat(s.p2.amber).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(0)
        assertThat(s.p1.creature("first-officer-frane").capturedAmber).isEqualTo(1)
    }

    @Test
    fun `first officer frane captures nothing when the opponent has no amber`() {
        val s = frane(false)
        s.p2.amber = 0
        s.picks("first-officer-frane")
        s.play("first-officer-frane")
        assertThat(s.p2.amber).isEqualTo(0)
        assertThat(s.p1.amber).isEqualTo(0)
        assertThat(s.p1.creature("first-officer-frane").capturedAmber).isEqualTo(0)
    }

    @Test
    fun `first officer frane lets a friendly creature capture 1A when it reaps`() {
        val s = frane(true)
        val offered = s.picks("first-officer-frane")
        s.reap("first-officer-frane")
        assertThat(offered.single()).containsExactlyInAnyOrder("first-officer-frane", "lieutenant-khrkhar")
        assertThat(s.p2.amber).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p1.creature("first-officer-frane").capturedAmber).isEqualTo(1)
    }

    @Test
    fun `first officer frane lets a friendly creature capture 1A when it fights`() {
        val s = frane(true)
        s.picks("first-officer-frane")
        s.fight("first-officer-frane", "dust-pixie")
        assertThat(s.p2.amber).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(0)
        assertThat(s.p1.creature("first-officer-frane").capturedAmber).isEqualTo(1)
    }

    // ---- exile
    @Test
    fun `exile with no creature in play only gains its amber`() {
        val s = scenario { player1 { house(House.SAURIAN); hand("questor-jarta", "exile"); deck(*filler) }; player2 { amber(3); inPlay("gub"); deck(*filler) } }
        s.play("exile")
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p2.creatures.map { it.cardId }).containsExactly("gub")
    }

    @Test
    fun `exile gives a chosen friendly creature to the opponent, on the chosen flank`() {
        val s = scenario { player1 { house(House.SAURIAN); hand("questor-jarta", "exile"); deck(*filler) }; player2 { amber(3); inPlay("gub"); deck(*filler) } }
        s.play("questor-jarta")
        val offered = s.picks("questor-jarta")
        s.confirms(false)
        s.play("exile")
        assertThat(offered.single()).containsExactly("questor-jarta")
        assertThat(s.p2.creatures.map { it.cardId }).containsExactly("questor-jarta", "gub")
        assertThat(s.p2.creature("questor-jarta").controllerIndex).isEqualTo(1)
        assertThat(s.p1.creatures).isEmpty()
    }

    // ---- cxo-taber
    private fun taber() = scenario {
        player1 {
            house(House.STAR_ALLIANCE); inPlay("cxo-taber"); inPlay("urchin")
            hand("wild-wormhole", "shadow-self", "navigator-ali", "safe-place", "rocket-boots", "armsmaster-molina"); deck(*filler)
        }
        player2 { inPlay("lamindra"); deck(*filler) }
    }

    private fun Scenario.playable() = ActionGenerator(CoreCardLibrary.create()).generate(game)
        .filterIsInstance<PlayCardAction>().map { it.cardId }

    @Test
    fun `cxo taber allows a non Star Alliance action, creature, artifact and upgrade to be played`() {
        val s = taber()
        s.reap("cxo-taber")
        assertThat(s.playable()).contains("wild-wormhole", "shadow-self", "safe-place", "rocket-boots")
    }

    @Test
    fun `cxo taber allows a non Star Alliance card in play to be used`() {
        val s = taber()
        s.reap("cxo-taber")
        val gen = ActionGenerator(CoreCardLibrary.create())
        val urchin = s.p1.creature("urchin")
        assertThat(gen.generate(s.game).filterIsInstance<UseCreatureAction>().any { it.instanceId == urchin.instanceId }).isTrue()
    }

    @Test
    fun `cxo taber's allowance is one card, played or used`() {
        val s = taber()
        s.reap("cxo-taber")
        s.reap("urchin")
        assertThat(s.playable()).doesNotContain("wild-wormhole", "shadow-self", "safe-place", "rocket-boots")
    }

    @Test
    fun `cxo taber's allowance is used up by a play too`() {
        val s = taber()
        s.reap("cxo-taber")
        s.play("safe-place")
        val gen = ActionGenerator(CoreCardLibrary.create())
        val urchin = s.p1.creature("urchin")
        assertThat(gen.generate(s.game).filterIsInstance<UseCreatureAction>().any { it.instanceId == urchin.instanceId }).isFalse()
        assertThat(s.playable()).doesNotContain("wild-wormhole", "shadow-self", "rocket-boots")
    }

    // ---- data-forge
    private fun dataForge() = scenario {
        player1 {
            house(House.LOGOS); hand("data-forge", "phase-shift", "virtuous-works", "chuff-ape", "dextre", "batdrone")
            inPlay("sequis"); inPlay("mindwarper"); inPlay("blypyp"); deck(*filler)
        }
        player2 { inPlay("zorg"); deck(*filler) }
    }

    @Test
    fun `data forge does not forge when the player has too little amber`() {
        val s = dataForge()
        s.play("data-forge")
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p1.keys).isEqualTo(0)
    }

    @Test
    fun `data forge forges at plus 10 minus the cards in hand`() {
        val s = dataForge()
        s.p1.amber = 10 // 6 + 10 - 5 cards left in hand = 11, with Data Forge's own amber icon
        s.play("data-forge")
        assertThat(s.p1.keys).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(0)
    }

    @Test
    fun `data forge may be declined`() {
        val s = dataForge()
        s.p1.amber = 10
        s.confirms(false)
        s.play("data-forge")
        assertThat(s.p1.keys).isEqualTo(0)
        assertThat(s.p1.amber).isEqualTo(11)
    }

    // ---- sci-officer-morpheus. BLOCKED: the Sea Urchin / Evil Twin case (neither card is in the catalog) and the
    // Mindlock case (Harland Mindlock takes the flank creature of its own choice and has no scripted prompt).
    private fun morpheus(house: House, vararg hand: String) = scenario {
        player1 { house(house); inPlay("sci-officer-morpheus"); inPlay("lamindra"); inPlay("redlock"); hand(*hand); deck(*filler) }
        player2 { amber(11); inPlay("mighty-tiger"); hand("dextre", "krump"); deck(*filler) }
    }

    @Test
    fun `morpheus triggers a play effect a second time and asks for its choice twice`() {
        val s = morpheus(House.STAR_ALLIANCE, "medic-ingram", "sensor-chief-garcia")
        val offered = s.picks("lamindra", "redlock")
        s.play("medic-ingram")
        assertThat(offered).hasSize(2)
        assertThat(s.p1.creature("lamindra").ward).isTrue()
        assertThat(s.p1.creature("redlock").ward).isTrue()
    }

    @Test
    fun `morpheus triggers a play effect without a choice`() {
        val s = morpheus(House.STAR_ALLIANCE, "medic-ingram", "sensor-chief-garcia")
        s.play("sensor-chief-garcia")
        s.endTurn() // keys cost 6 + 2 + 2: 11 amber forges once and keeps 1
        assertThat(s.p2.keys).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(1)
    }

    @Test
    fun `morpheus stacks the off-house allowance of a Helper Bot`() {
        val s = morpheus(House.LOGOS, "medic-ingram", "sensor-chief-garcia", "helper-bot")
        s.picks("lamindra", "redlock")
        s.play("helper-bot")
        assertThat(s.playable()).contains("medic-ingram", "sensor-chief-garcia")
        s.play("medic-ingram")
        assertThat(s.playable()).contains("sensor-chief-garcia")
        s.play("sensor-chief-garcia")
        assertThat(s.p1.creatures.map { it.cardId }).contains("medic-ingram", "sensor-chief-garcia")
    }

    private fun shrix() = scenario {
        player1 { house(House.SAURIAN); inPlay("sci-officer-morpheus"); hand("senator-shrix"); deck(*filler) }
        player2 { deck(*filler) }
    }

    @Test
    fun `morpheus and senator shrix can both be declined`() {
        val s = shrix()
        s.confirms(false, false)
        s.play("senator-shrix")
        assertThat(s.p1.creature("senator-shrix").capturedAmber).isEqualTo(0)
    }

    @Test
    fun `morpheus and senator shrix can exalt once`() {
        val s = shrix()
        s.confirms(true, false)
        s.play("senator-shrix")
        assertThat(s.p1.creature("senator-shrix").capturedAmber).isEqualTo(1)
    }

    @Test
    fun `morpheus and senator shrix can exalt twice`() {
        val s = shrix()
        s.confirms(true, true)
        s.play("senator-shrix")
        assertThat(s.p1.creature("senator-shrix").capturedAmber).isEqualTo(2)
    }

    @Test
    fun `mindlock triggers again once morpheus is taken control of`() {
        val s = scenario {
            player1 { house(House.LOGOS); hand("harland-mindlock"); deck(*filler) }
            player2 { inPlay("sci-officer-morpheus"); inPlay("lamindra"); deck(*filler) }
        }
        s.play("harland-mindlock")
        assertThat(s.p1.creatures.map { it.cardId }).contains("sci-officer-morpheus", "lamindra")
    }
}
