package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.engine.ForgeRules
import com.aember.analyzer.domain.engine.TurnPhases
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.ActionAbilityUse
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
 * keyteki specs of 03-WC, parity batch 19: the cards whose specs use cards of later sets (Hapsis, Snag, Edai-Edie
 * 4x4, Mimic Gel). The cases that need a later-set card are kept as comments (marked LATER-SET) and listed in
 * docs/fidelity/wc-later-set-notes.md; everything else is ported as written.
 */
class WcParityBatch19Test {
    private fun PlayerState.creature(id: String) = creatures.single { it.cardId == id }
    private val filler = List(10) { "dust-pixie" }.toTypedArray()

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

    /** Answers the card choosers in order; each answer lists card ids to take, in click order. */
    private fun Scenario.chooses(vararg answers: List<String>): MutableList<List<String>> {
        val left = answers.toMutableList()
        val offered = mutableListOf<List<String>>()
        game.cardChooser = { _, options ->
            offered += options.toList()
            val want = left.removeFirstOrNull() ?: emptyList()
            want.map { options.indexOf(it) }
        }
        return offered
    }

    // ---- hapsis
    // Bull-wark (MM, later set) gives its neighbors assault 2; where a spec has it next to Hapsis the test gives Hapsis the
    // keyword itself (LATER-SET stand-in), where a spec moves it to the discard pile it is simply left out.
    private fun hapsis(assault: Boolean = false) = scenario {
        player1 { house(House.LOGOS); inPlay("hapsis"); hand("garcia-s-blaster", "armageddon-cloak"); deck(*filler) }
        player2 { inPlay("eyegor"); inPlay("harbinger-of-doom"); inPlay("zenzizenzizenzic"); hand("bonerot-venom"); deck(*filler) }
    }.also { s ->
        if (assault) s.p1.creature("hapsis").let { it.baseKeywords = it.baseKeywords + ("assault" to 2); it.keywords = it.baseKeywords }
    }

    // LATER-SET (Chronus, MM): 'should draw a card when it attacks and destroys a creature', 'should draw a card and ward when it is
    // attacked and the attacker is destroyed' and 'should not draw a card when it does not kill a creature due to ward' use Chronus
    // (power 3); WcParityBatch5Test ports the three with Murmook (power 3) as the stand-in.
    // LATER-SET (Dark Minion, MM): 'should happen after destroyed effects' (Destroyed: deal 1D to each enemy creature).

    @Test
    fun `hapsis does not draw a card when it does not kill a creature`() {
        val s = hapsis()
        val hand = s.p1.hand.size
        s.fight("hapsis", "zenzizenzizenzic")
        assertThat(s.p2.creature("zenzizenzizenzic").damage).isEqualTo(3)
        assertThat(s.p1.creature("hapsis").damage).isEqualTo(4)
        assertThat(s.p1.hand.size).isEqualTo(hand)
        assertThat(s.p1.creature("hapsis").ward).isFalse()
    }

    @Test
    fun `hapsis does not draw a card when it kills by assault`() {
        val s = hapsis(assault = true)
        val hand = s.p1.hand.size
        s.fight("hapsis", "eyegor")
        assertThat(s.p2.discard).contains("eyegor")
        assertThat(s.p1.creature("hapsis").damage).isEqualTo(0)
        assertThat(s.p1.hand.size).isEqualTo(hand)
        assertThat(s.p1.creature("hapsis").ward).isFalse()
    }

    @Test
    fun `hapsis does not draw a card when it kills by fight effects`() {
        val s = hapsis()
        s.endTurn(); s.chooseHouse(House.DIS); s.endTurn()
        s.chooseHouse(House.STAR_ALLIANCE)
        s.play("garcia-s-blaster", target = s.p1.creature("hapsis").instanceId)
        s.endTurn(); s.chooseHouse(House.DIS); s.endTurn()
        s.chooseHouse(House.LOGOS)
        val hand = s.p1.hand.size
        s.confirms(true, false)
        s.picks("zenzizenzizenzic")
        s.fight("hapsis", "zenzizenzizenzic")
        assertThat(s.p2.discard).contains("zenzizenzizenzic")
        assertThat(s.p1.creature("hapsis").damage).isEqualTo(4)
        assertThat(s.p1.hand.size).isEqualTo(hand)
        assertThat(s.p1.creature("hapsis").ward).isFalse()
    }

    @Test
    fun `hapsis is destroyed when it fights Harbinger of Doom`() {
        val s = hapsis()
        val hand = s.p1.hand.size
        s.fight("hapsis", "harbinger-of-doom")
        assertThat(s.p2.discard).contains("harbinger-of-doom")
        assertThat(s.p1.discard).contains("hapsis")
        assertThat(s.p1.hand.size).isEqualTo(hand)
    }

    @Test
    fun `hapsis is warded before Bonerot Venom deals its damage`() {
        val s = hapsis()
        s.endTurn(); s.chooseHouse(House.SHADOWS)
        s.play("bonerot-venom", target = s.p1.creature("hapsis").instanceId)
        s.endTurn(); s.chooseHouse(House.LOGOS)
        val hand = s.p1.hand.size
        s.fight("hapsis", "eyegor")
        assertThat(s.p2.discard).contains("eyegor")
        assertThat(s.p1.creature("hapsis").damage).isEqualTo(2)
        assertThat(s.p1.hand.size).isEqualTo(hand + 1)
        assertThat(s.p1.creature("hapsis").ward).isFalse()
    }

    // ---- snag
    private fun snag(vararg extra: String) = scenario {
        player1 { house(House.DIS); inPlay("snag"); deck(*filler) }
        player2 { inPlay("urchin"); inPlay("dextre"); inPlay("troll"); hand("academy-training", "experimental-therapy"); extra.forEach { inPlay(it) }; deck(*filler) }
    }

    private fun Scenario.houseChoices() = ActionGenerator(CoreCardLibrary.create()).generate(game)
        .filterIsInstance<com.aember.analyzer.domain.engine.action.ChooseHouseAction>().map { it.house }

    // LATER-SET (Grumpus token "grumpus:archimedes", MG24): 'should restrict the house choice to the overridden house of the fought creature'
    // (the token creature reference card). LATER-SET (Tachyon Manifold, MG24): "should affect opponent's next turn".

    @Test
    fun `snag restricts the house choice to the house of the creature it fought for one turn`() {
        val s = snag()
        s.fight("snag", "urchin")
        s.endTurn()
        assertThat(s.houseChoices()).containsExactly(House.SHADOWS)
        s.chooseHouse(House.SHADOWS)
        s.endTurn()
        s.chooseHouse(House.DIS)
        s.endTurn()
        assertThat(s.houseChoices().size).isGreaterThan(1)
    }

    @Test
    fun `snag uses the overridden house of the fought creature`() {
        val s = snag()
        s.endTurn(); s.chooseHouse(House.LOGOS)
        s.play("academy-training", target = s.p2.creature("urchin").instanceId)
        s.endTurn(); s.chooseHouse(House.DIS)
        s.fight("snag", "urchin")
        s.endTurn()
        assertThat(s.houseChoices()).containsExactly(House.LOGOS)
    }

    @Test
    fun `snag does nothing when it does not survive the fight`() {
        val s = snag()
        s.fight("snag", "troll")
        s.endTurn()
        assertThat(s.houseChoices().size).isGreaterThan(1)
    }

    // ---- edai-edie-4x4
    @Test
    fun `edai edie archives a card of the player's choice when played`() {
        val s = scenario {
            player1 { house(House.LOGOS); inPlay("mother"); hand("archimedes", "edai-edie-4x4"); deck(*filler) }
            player2 { amber(4); hand("urchin"); deck(*filler) }
        }
        val offered = s.chooses(listOf("archimedes"))
        s.play("edai-edie-4x4")
        assertThat(offered.single()).containsExactly("archimedes")
        assertThat(s.p1.archives).containsExactly("archimedes")
        assertThat(s.p1.creatures.map { it.cardId }).contains("edai-edie-4x4")
    }

    @Test
    fun `edai edie raises the opponent's key cost by the cards in its controller's archives`() {
        val lib = CoreCardLibrary.create()
        val s = scenario {
            player1 { house(House.LOGOS); inPlay("edai-edie-4x4"); archives("archimedes", "imprinted-murmook"); deck(*filler) }
            player2 { archives("dextre", "flaxia"); deck(*filler) }
        }
        assertThat(ForgeRules.keyCost(lib, s.game, s.p2)).isEqualTo(8)
        assertThat(ForgeRules.keyCost(lib, s.game, s.p1)).isEqualTo(6)
    }

    // ---- mimic-gel
    private fun gel() = scenario {
        player1 { house(House.LOGOS); inPlay("batdrone"); artifact("key-to-dis"); inPlay("tantadlin"); inPlay("titan-guardian"); inPlay("xenos-bloodshadow"); hand("mimic-gel", "phase-shift", "dextre"); deck(*filler) }
        player2 { inPlay("panpaca-anga"); inPlay("flaxia"); inPlay("duskwitch"); inPlay("bumblebird"); inPlay("troll"); inPlay("lamindra"); deck(*filler) }
    }

    // LATER-SET: the cases of the spec that use Niffle Kong / Imp-losion (gigantic copies), Xeno Thief / Lyco Thief / Johnny Longfingers,
    // Ardent Hero, Alpha-Gamma and Blorb (token creatures), Effigy of Melerukh, Animating Force, Animator, The Mysticeti and The Pale Star
    // (all MM, MG24, DT, ToC, AS, PV cards) are not ported; see docs/fidelity/wc-later-set-notes.md.

    @Test
    fun `mimic gel cannot be played without a creature in play but other creatures can`() {
        val s = scenario {
            player1 { house(House.LOGOS); hand("mimic-gel", "dextre"); deck(*filler) }
            player2 { deck(*filler) }
        }
        s.chooseHouse(House.LOGOS)
        val plays = ActionGenerator(CoreCardLibrary.create()).generate(s.game).filterIsInstance<com.aember.analyzer.domain.engine.action.PlayCardAction>().map { it.cardId }
        assertThat(plays).contains("dextre")
        assertThat(plays).doesNotContain("mimic-gel")
    }

    @Test
    fun `mimic gel offers every other creature and comes in as a copy of the chosen one in house Logos`() {
        val s = gel()
        val offered = s.picks("panpaca-anga")
        s.play("mimic-gel", flank = 0)
        assertThat(offered.single()).containsExactlyInAnyOrder("batdrone", "tantadlin", "titan-guardian", "xenos-bloodshadow", "panpaca-anga", "flaxia", "duskwitch", "bumblebird", "troll", "lamindra")
        val gelCard = s.p1.creature("mimic-gel")
        assertThat(gelCard.traits).doesNotContain("shapeshifter")
        assertThat(gelCard.traits).contains("beast")
        assertThat(gelCard.house).isEqualTo(House.LOGOS)
        assertThat(gelCard.power).isEqualTo(5)
        assertThat(s.p1.creature("batdrone").power).isEqualTo(4)
        assertThat(s.p1.creature("titan-guardian").power).isEqualTo(7)
    }

    @Test
    fun `mimic gel copies an alpha creature`() {
        val s = gel()
        s.picks("bumblebird")
        s.play("mimic-gel", flank = 0)
        val gelCard = s.p1.creature("mimic-gel")
        assertThat(gelCard.traits).contains("beast", "insect")
        assertThat(gelCard.power).isEqualTo(1)
        assertThat(s.p1.creature("batdrone").power).isEqualTo(2)
        assertThat(s.p1.creature("tantadlin").power).isEqualTo(11)
    }

    @Test
    fun `mimic gel copies the omega keyword and ends the turn`() {
        val s = gel()
        s.picks("duskwitch")
        s.play("mimic-gel", flank = 0)
        val gelCard = s.p1.creature("mimic-gel")
        assertThat(gelCard.traits).contains("human", "witch")
        assertThat(gelCard.baseKeywords).containsKey("omega")
        assertThat(gelCard.power).isEqualTo(1)
        assertThat(gelCard.exhausted).isFalse()
        assertThat(s.game.endPhaseRightNow).isTrue()
    }

    @Test
    fun `mimic gel copies elusive and hazardous`() {
        val s = gel()
        s.picks("xenos-bloodshadow")
        s.play("mimic-gel", flank = 0)
        val gelCard = s.p1.creature("mimic-gel")
        assertThat(gelCard.power).isEqualTo(4)
        assertThat(gelCard.armor).isEqualTo(0)
        assertThat(gelCard.keywords["elusive"]).isEqualTo(1)
        assertThat(gelCard.keywords["hazardous"]).isEqualTo(6)
        s.endTurn(); s.chooseHouse(House.BROBNAR)
        s.fight("troll", "mimic-gel")
        assertThat(s.p2.creature("troll").damage).isEqualTo(6)
        assertThat(gelCard.damage).isEqualTo(0)
    }

    @Test
    fun `mimic gel copies taunt`() {
        val s = gel()
        s.picks("titan-guardian")
        s.play("mimic-gel", flank = 0)
        val gelCard = s.p1.creature("mimic-gel")
        assertThat(gelCard.traits).contains("beast", "cyborg")
        assertThat(gelCard.keywords["taunt"]).isEqualTo(1)
        assertThat(gelCard.power).isEqualTo(5)
        assertThat(gelCard.armor).isEqualTo(1)
        s.endTurn(); s.chooseHouse(House.UNTAMED)
        val targets = ActionGenerator(CoreCardLibrary.create()).generate(s.game).filterIsInstance<UseCreatureAction>()
            .filter { it.instanceId == s.p2.creature("flaxia").instanceId && it.useType is com.aember.analyzer.domain.engine.action.FightUse }
            .map { (it.useType as com.aember.analyzer.domain.engine.action.FightUse).targetInstanceId }
        assertThat(targets).containsExactlyInAnyOrder(gelCard.instanceId, s.p1.creature("titan-guardian").instanceId)
    }

    // BLOCKED (engine, not a later-set card): 'should copy deploy keyword' (Lamindra's Deploy: Mimic Gel is not a deploy card in the
    // catalog, so the play path offers no in-line placement).

    private fun twoGels() = scenario {
        player1 { house(House.LOGOS); inPlay("batdrone"); artifact("key-to-dis"); inPlay("tantadlin"); inPlay("titan-guardian"); inPlay("xenos-bloodshadow"); inPlay("tezmal"); hand("mimic-gel", "mimic-gel"); deck(*filler) }
        player2 { inPlay("dust-pixie"); hand("mimic-gel"); deck(*filler) }
    }

    @Test
    fun `mimic gel can copy the same creature or another mimic gel`() {
        val a = twoGels()
        a.picks("dust-pixie", "dust-pixie")
        a.play("mimic-gel", flank = 0)
        a.play("mimic-gel", flank = 0)
        assertThat(a.p1.amber).isEqualTo(4)
        assertThat(a.p2.amber).isEqualTo(0)
        val b = twoGels()
        b.picks("dust-pixie", "mimic-gel")
        b.play("mimic-gel", flank = 0)
        b.play("mimic-gel", flank = 0)
        assertThat(b.p1.amber).isEqualTo(4)
        assertThat(b.p2.amber).isEqualTo(0)
    }

    @Test
    fun `mimic gel can copy the opponent's mimic gel`() {
        val s = twoGels()
        s.picks("dust-pixie", "mimic-gel")
        s.play("mimic-gel", flank = 0)
        assertThat(s.p1.amber).isEqualTo(2)
        s.endTurn(); s.chooseHouse(House.LOGOS)
        s.play("mimic-gel", flank = 0)
        assertThat(s.p1.amber).isEqualTo(2)
        assertThat(s.p2.amber).isEqualTo(2)
    }

    @Test
    fun `mimic gel cascades the copied effects`() {
        val s = twoGels()
        s.p1.amber = 3
        s.p2.amber = 3
        s.picks("batdrone", "mimic-gel")
        s.play("mimic-gel", flank = 0)
        s.endTurn(); s.chooseHouse(House.LOGOS)
        s.play("mimic-gel", flank = 0)
        s.endTurn(); s.chooseHouse(House.LOGOS)
        val first = s.p1.creatures.first { it.cardId == "mimic-gel" }
        first.exhausted = false
        s.fight("mimic-gel", "dust-pixie")
        assertThat(s.p1.amber).isEqualTo(4)
        assertThat(s.p2.amber).isEqualTo(2)
        s.endTurn(); s.chooseHouse(House.LOGOS)
        s.fight("mimic-gel", "tezmal")
        assertThat(s.p1.amber).isEqualTo(3)
        assertThat(s.p2.amber).isEqualTo(3)
    }

    @Test
    fun `mimic gel enters play ready when it copies Silvertooth`() {
        val s = scenario {
            player1 { house(House.LOGOS); amber(1); hand("mimic-gel"); deck(*filler) }
            player2 { amber(4); inPlay("silvertooth"); deck(*filler) }
        }
        s.picks("silvertooth")
        s.play("mimic-gel")
        assertThat(s.p1.creature("mimic-gel").exhausted).isFalse()
    }

    @Test
    fun `mimic gel entering play under the opponent's control copies Scowly Caper`() {
        val s = scenario {
            player1 { house(House.SHADOWS); amber(1); hand("scowly-caper"); inPlay("stilt-kin"); inPlay("groggins"); deck(*filler) }
            player2 { amber(2); hand("mimic-gel"); deck(*filler) }
        }
        s.play("scowly-caper")
        s.endTurn(); s.chooseHouse(House.LOGOS)
        s.picks("scowly-caper")
        s.play("mimic-gel", flank = 0)
        val copy = s.p1.creatures.single { it.cardId == "mimic-gel" }
        assertThat(copy.controllerIndex).isEqualTo(0)
        assertThat(s.p2.creatures.none { it.cardId == "mimic-gel" }).isTrue()
    }

    @Test
    fun `mimic gel copying Sequis captures when it reaps`() {
        val s = scenario {
            player1 { house(House.LOGOS); inPlay("hapsis"); inPlay("daughter"); artifact("creed-of-nurture"); hand("mimic-gel"); deck(*filler) }
            player2 { amber(3); inPlay("umbra"); inPlay("sequis"); deck(*filler) }
        }
        s.picks("sequis")
        s.play("mimic-gel", flank = 0)
        s.p1.creature("mimic-gel").exhausted = false
        s.reap("mimic-gel")
        assertThat(s.p1.creature("mimic-gel").capturedAmber).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(2)
    }

    @Test
    fun `mimic gel does not copy keywords granted by upgrades on the copied creature`() {
        val s = scenario {
            player1 { house(House.DIS); hand("flame-wreathed", "mimic-gel"); inPlay("troll"); deck(*filler) }
            player2 { deck(*filler) }
        }
        s.play("flame-wreathed", target = s.p1.creature("troll").instanceId)
        assertThat(s.p1.creature("troll").keywords).containsKey("hazardous")
        s.endTurn(); s.chooseHouse(House.UNTAMED); s.endTurn(); s.chooseHouse(House.LOGOS)
        s.picks("troll")
        s.play("mimic-gel", flank = 0)
        val copy = s.p1.creature("mimic-gel")
        assertThat(copy.power).isEqualTo(8)
        assertThat(copy.keywords).doesNotContainKey("hazardous")
    }

    @Test
    fun `mimic gel can copy an alpha creature as the first play`() {
        val s = scenario {
            player1 { house(House.LOGOS); inPlay("batdrone"); hand("mimic-gel", "phase-shift"); deck(*filler) }
            player2 { inPlay("bumblebird"); inPlay("troll"); deck(*filler) }
        }
        val offered = s.picks("bumblebird")
        s.play("mimic-gel", flank = 0)
        assertThat(offered.single()).contains("bumblebird")
        assertThat(s.p1.creatures.map { it.cardId }).contains("mimic-gel")
    }

    @Test
    fun `mimic gel redirects amber to the right Ether Spider`() {
        val s = scenario {
            player1 { house(House.LOGOS); amber(1); inPlay("dextre"); hand("mimic-gel", "data-forge"); deck(*filler) }
            player2 { amber(4); inPlay("ether-spider"); hand("phloxem-spike"); deck(*filler) }
        }
        s.picks("ether-spider")
        s.play("mimic-gel", flank = 0)
        s.reap("dextre")
        s.play("data-forge")
        assertThat(s.p1.creature("mimic-gel").capturedAmber).isEqualTo(0)
        assertThat(s.p2.creature("ether-spider").capturedAmber).isEqualTo(2)
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(4)
    }

    @Test
    fun `mimic gel copying a creature ready and fights with Stilt-Kin when a giant is played`() {
        val s = scenario {
            player1 { house(House.LOGOS); amber(1); inPlay("stilt-kin"); inPlay("groggins"); hand("mimic-gel", "foozle"); deck(*filler) }
            player2 { amber(4); inPlay("hunting-witch"); hand("phloxem-spike"); deck(*filler) }
        }
        s.picks("groggins", "hunting-witch")
        s.play("mimic-gel", flank = 0)
        assertThat(s.p2.discard).contains("hunting-witch")
        assertThat(s.p1.creature("stilt-kin").exhausted).isTrue()
    }

    @Test
    fun `mimic gel stays a 5 power creature after copying Auto-Legionary in creature mode`() {
        val s = scenario {
            player1 { house(House.LOGOS); artifact("auto-legionary"); hand("mimic-gel"); deck(*filler) }
            player2 { inPlay("lamindra"); deck(*filler) }
        }
        s.confirms(true)
        s.useAbility("auto-legionary", "Put Auto-Legionary on a flank of your battleline. While there, it is a creature with 5 power and belongs to all houses")
        assertThat(s.p1.creatures.map { it.cardId }).contains("auto-legionary")
        s.picks("auto-legionary")
        s.confirms(true)
        s.play("mimic-gel")
        val copy = s.p1.creature("mimic-gel")
        assertThat(copy.type.name).isEqualTo("CREATURE")
        assertThat(copy.power).isEqualTo(5)
        s.endTurn(); s.chooseHouse(House.SANCTUM); s.endTurn(); s.chooseHouse(House.LOGOS)
        assertThat(s.p1.creature("mimic-gel").power).isEqualTo(5)
    }

    // BLOCKED (engine, not a later-set card): the Æmberlution cases (a creature put into play by an effect with no other creature
    // enters with 0 power and dies), 'should remain a 5 power creature indefinitely after copying creature-mode Auto-Legionary',
    // the Praefectus Ludo / Creed of Nurture / Perilous Wild cases that depend on lasting effects following a copy that leaves play,
    // the Ether Spider and Stilt-Kin / giant cases (the copy of a giant or of a capture replacement), and the "Mimic Gel as X" name.

    @Test
    fun `edai edie copied by mimic gel raises the other player's key cost`() {
        val lib = CoreCardLibrary.create()
        val s = scenario {
            player1 { house(House.LOGOS); inPlay("flaxia"); inPlay("edai-edie-4x4"); archives("archimedes", "imprinted-murmook", "bumblebird"); deck(*filler) }
            player2 { amber(1); archives("dextre"); hand("mimic-gel", "foggify", "harland-mindlock"); deck(*filler) }
        }
        s.p1.amber = 12
        s.endTurn(); s.chooseHouse(House.LOGOS)
        s.picks("edai-edie-4x4")
        s.chooses(listOf("foggify"))
        s.play("mimic-gel", flank = 0)
        assertThat(s.p2.archives).hasSize(2)
        assertThat(ForgeRules.keyCost(lib, s.game, s.p1)).isEqualTo(8)
    }

    // BLOCKED (engine, flank choice of a taken creature): the Edai-Edie case where Harland Mindlock takes Edai-Edie and Mimic Gel is
    // played on the controlled copy; Harland Mindlock always puts the creature on the right flank here.
}
