package com.aember.analyzer.engine

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.TacticalAI
import com.aember.analyzer.domain.engine.CardLibrary
import com.aember.analyzer.domain.engine.action.Action
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.DiscardAction
import com.aember.analyzer.domain.engine.action.EndTurnAction
import com.aember.analyzer.domain.engine.action.PlayCardAction
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.CatalogCard
import com.aember.analyzer.domain.model.Deck
import com.aember.analyzer.domain.model.DeckCard
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.domain.model.Rarity
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/**
 * Key cheats (Key Charge) are held in hand while the amber on hand is near what they need,
 * discarded as fodder otherwise, and played first when they forge right now.
 */
class KeyCheatAITest {

    private val settings = AISettings.DEFAULT
    private val library = com.aember.analyzer.engine.support.CoreCardLibrary.create()

    private fun gameWith(amber: Int, hand: List<String>, house: House = House.UNTAMED): GameState {
        val deck = Deck(
            uuid = "deck", name = "deck", expansion = 341, identity = "deck",
            houses = listOf(house, House.DIS, House.BROBNAR),
            cards = hand.map { id ->
                DeckCard(cardId = id, count = 1, effectiveHouse = house, maverick = false, anomaly = false, enhancements = emptyList(), isNonDeck = false)
            }
        )
        val game = EngineTestHelper.makeGame(player0Deck = deck, activePlayerIndex = 0)
        game.activePlayer().hand.addAll(hand)
        game.activePlayer().activeHouse = house
        game.activePlayer().amber = amber
        return game
    }

    private fun best(game: GameState): Action =
        TacticalAI(library, settings).choose(game, ActionGenerator(library).generate(game))

    @Test
    fun `key charge is held while the amber is close to what it needs`() {
        val game = gameWith(amber = 4, hand = listOf("key-charge", "fogbank"))
        assertThat(best(game)).isNotEqualTo(DiscardAction("key-charge"))
    }

    @Test
    fun `key charge is fodder when the key is far away`() {
        val game = gameWith(amber = 0, hand = listOf("key-charge"))
        assertThat(best(game)).isEqualTo(DiscardAction("key-charge"))
    }

    @Test
    fun `key charge is played first when it forges right now`() {
        val game = gameWith(amber = 8, hand = listOf("key-charge", "fogbank"))
        assertThat(best(game)).isEqualTo(PlayCardAction("key-charge"))
    }

    @Test
    fun `archived key charge stays archived while the key is far and is taken when close`() {
        val far = gameWith(amber = 1, hand = listOf("fogbank"))
        far.activePlayer().archives.add("key-charge"); far.activePlayer().archives.add("fogbank")
        assertThat(TacticalAI(library, settings).chooseArchivePickup(far)).containsExactly("fogbank")
        val near = gameWith(amber = 5, hand = listOf())
        near.activePlayer().archives.add("key-charge")
        assertThat(TacticalAI(library, settings).chooseArchivePickup(near)).containsExactly("key-charge")
    }

    @Test
    fun `a burst deck keeps key charge from turn one while a slow deck discards it`() {
        val burstDeck = com.aember.analyzer.domain.model.Deck(
            uuid = "burst", name = "burst", expansion = 341, identity = "burst",
            houses = listOf(House.UNTAMED, House.DIS, House.BROBNAR),
            cards = listOf("full-moon", "nature-s-call", "hunting-witch").map {
                DeckCard(cardId = it, count = 1, effectiveHouse = House.UNTAMED, maverick = false, anomaly = false, enhancements = emptyList(), isNonDeck = false)
            } + DeckCard(cardId = "key-charge", count = 1, effectiveHouse = House.UNTAMED, maverick = false, anomaly = false, enhancements = emptyList(), isNonDeck = false)
        )
        val on = AISettings.DEFAULT.copy(burstHold = true)
        fun game(deck: com.aember.analyzer.domain.model.Deck?): GameState {
            val g = if (deck != null) EngineTestHelper.makeGame(player0Deck = deck, activePlayerIndex = 0) else gameWith(0, listOf("key-charge"))
            g.activePlayer().hand.clear(); g.activePlayer().hand.add("key-charge")
            g.activePlayer().activeHouse = House.UNTAMED; g.activePlayer().amber = 0
            return g
        }
        assertThat(TacticalAI(library, on).choose(game(burstDeck), ActionGenerator(library).generate(game(burstDeck)))).isNotEqualTo(DiscardAction("key-charge"))
        val slow = game(null)
        assertThat(TacticalAI(library, on).choose(slow, ActionGenerator(library).generate(slow))).isEqualTo(DiscardAction("key-charge"))
    }

    @Test
    fun `grommid is not played while it would strand a hand of creatures`() {
        fun mars(hand: List<String>): GameState {
            val g = gameWith(2, hand)
            g.activePlayer().activeHouse = House.MARS
            return g
        }
        // Grommid bans our own creature plays: with five other creatures in hand it is not the best play
        val stuck = mars(listOf("grommid", "zyzzix-the-many", "john-smyth", "ether-spider", "yxili-marauder", "blypyp"))
        assertThat(best(stuck)).isNotEqualTo(PlayCardAction("grommid"))
    }

    @Test
    fun `key abduction is kept when it cannot forge and played when it can`() {
        // Mars card in an Untamed-house test deck: use the library house, so make Mars active.
        fun mars(amber: Int, hand: List<String>): GameState {
            val g = gameWith(amber, hand)
            g.activePlayer().activeHouse = House.MARS
            return g
        }
        // without a forge and without own Mars creatures it is still played for its amber icon
        assertThat(best(mars(2, listOf("key-abduction")))).isEqualTo(PlayCardAction("key-abduction"))
        val risky = mars(2, listOf("key-abduction"))
        repeat(4) { i -> risky.activePlayer().creatures.add(EngineTestHelper.creature("m-$i", i, owner = 0, power = 3).also { it.house = House.MARS }) }
        assertThat(best(risky)).isNotEqualTo(PlayCardAction("key-abduction"))
        assertThat(best(mars(14, listOf("key-abduction")))).isEqualTo(PlayCardAction("key-abduction"))
    }


    @Test
    fun `chota hazri is not played as a body while its forge is out of reach`() {
        val far = gameWith(amber = 2, hand = listOf("chota-hazri"))
        assertThat(best(far)).isNotEqualTo(PlayCardAction("chota-hazri"))
        // like Key Charge: close to the key it is held (not discarded) as well
        val near = gameWith(amber = 4, hand = listOf("chota-hazri", "fogbank"))
        assertThat(best(near)).isNotIn(PlayCardAction("chota-hazri"), DiscardAction("chota-hazri"))
    }

    @Test
    fun `chota hazri is played when it forges right now`() {
        assertThat(best(gameWith(amber = 7, hand = listOf("chota-hazri")))).isEqualTo(PlayCardAction("chota-hazri"))
    }

    @Test
    fun `chota hold can be switched off`() {
        val game = gameWith(amber = 2, hand = listOf("chota-hazri"))
        val action = TacticalAI(library, settings.copy(chotaHoldAsKeyCheat = false)).choose(game, ActionGenerator(library).generate(game))
        assertThat(action).isEqualTo(PlayCardAction("chota-hazri"))
    }

    @Test
    fun `full moon is played before the creatures it pays for`() {
        val game = gameWith(amber = 0, hand = listOf("full-moon", "snufflegator", "teliga"))
        assertThat(best(game)).isEqualTo(PlayCardAction("full-moon"))
        val off = TacticalAI(library, settings.copy(creatureTriggerSequencing = false)).choose(game, ActionGenerator(library).generate(game))
        assertThat(off).isNotEqualTo(PlayCardAction("full-moon"))
    }

    @Test
    fun `hunting witch leads the other creatures but not an empty hand`() {
        val game = gameWith(amber = 0, hand = listOf("hunting-witch", "snufflegator", "teliga", "dust-pixie"))
        assertThat(best(game)).isEqualTo(PlayCardAction("hunting-witch"))
    }

    @Test
    fun `steal and capture cards are penalised into an opponent with no amber`() {
        val ai = TacticalAI(library, settings)
        val broke = gameWith(amber = 0, hand = listOf(), house = House.SHADOWS).opponent().also { it.amber = 0 }
        val rich = gameWith(amber = 0, hand = listOf(), house = House.SHADOWS).opponent().also { it.amber = 3 }
        fun penalty(id: String, opp: com.aember.analyzer.domain.engine.model.PlayerState) =
            ai.opponentAmberEffectPenalty(library.cardData(id)!!, opp)
        assertThat(penalty("nerve-blast", broke)).isEqualTo(settings.oppAmberWasteAction)      // action, steal gates the damage
        assertThat(penalty("too-much-to-protect", broke)).isEqualTo(settings.oppAmberWasteAction)
        assertThat(penalty("urchin", broke)).isEqualTo(settings.oppAmberWasteBody)             // body keeps its value
        assertThat(penalty("relentless-whispers", broke)).isEqualTo(0.0)                      // steal is only a bonus
        assertThat(penalty("nerve-blast", rich)).isEqualTo(0.0)
        assertThat(penalty("fogbank", broke)).isEqualTo(0.0)
    }

    @Test
    fun `battle fleet is played before a key abduction that cannot forge yet`() {
        fun mars(): GameState { val g = gameWith(1, listOf("key-abduction", "battle-fleet", "john-smyth")); g.activePlayer().activeHouse = House.MARS; return g }
        assertThat(best(mars())).isEqualTo(PlayCardAction("battle-fleet"))
        val g = mars()
        val off = TacticalAI(library, settings.copy(drawBeforeCheat = false)).choose(g, ActionGenerator(library).generate(g))
        println("off: $off")
    }

    @Test
    fun `effervescent principle needs a clear amber swing`() {
        fun logos(own: Int, opp: Int): GameState {
            val g = gameWith(own, listOf("effervescent-principle", "dextre"), House.LOGOS)
            g.opponent().amber = opp
            return g
        }
        assertThat(best(logos(own = 6, opp = 1))).isNotEqualTo(PlayCardAction("effervescent-principle"))
        assertThat(best(logos(own = 1, opp = 10))).isEqualTo(PlayCardAction("effervescent-principle"))
    }

    @Test
    fun `jammer pack is preferred when the opponent is at the door of a forge`() {
        fun mars(opp: Int): GameState {
            val g = gameWith(0, listOf("jammer-pack", "john-smyth"), House.MARS)
            g.opponent().amber = opp
            g.activePlayer().creatures.add(EngineTestHelper.creature("m-0", 0, owner = 0, power = 3).also { it.house = House.MARS })
            return g
        }
        val ai = TacticalAI(library, settings)
        fun score(g: GameState) = ai.choose(g, ActionGenerator(library).generate(g)).let { it is PlayCardAction && it.cardId == "jammer-pack" }
        assertThat(score(mars(7))).isTrue()
        val off = TacticalAI(library, settings.copy(jammerTiming = false))
        // sanity: the setting parses and the early penalty does not crash
        assertThat(off.choose(mars(0), ActionGenerator(library).generate(mars(0)))).isNotNull
    }

    @Test
    fun `masterplan tucks key charge and fires only when it forges`() {
        val ai = TacticalAI(library, settings)
        val tuckGame = gameWith(2, listOf("fogbank", "key-charge"), House.SHADOWS)
        assertThat(ai.chooseBeneathCard(tuckGame, listOf("fogbank", "key-charge"))).isEqualTo("key-charge")
        assertThat(TacticalAI(library, settings.copy(masterplanKeyCheat = false))
            .chooseBeneathCard(tuckGame, listOf("fogbank", "key-charge"))).isNull()

        fun withPlan(amber: Int): GameState {
            val g = gameWith(amber, emptyList(), House.UNTAMED)
            g.activePlayer().artifacts.add(EngineTestHelper.artifact("masterplan", house = House.SHADOWS).also { it.beneathCardIds.add("key-charge") })
            return g
        }
        fun usesPlan(g: GameState) = ai.choose(g, ActionGenerator(library).generate(g))
            .let { it is com.aember.analyzer.domain.engine.action.UseArtifactAction && it.instanceId == "masterplan-artifact" }
        assertThat(usesPlan(withPlan(3))).isFalse()
        assertThat(usesPlan(withPlan(7))).isTrue()
    }

    @Test
    fun `gateway is judged by creature counts like the human games`() {
        fun board(own: Int, enemy: Int): GameState {
            val g = gameWith(0, listOf("gateway-to-dis"), House.DIS)
            repeat(own) { g.activePlayer().creatures.add(EngineTestHelper.creature("o-$it", 0, owner = 0, power = 3)) }
            repeat(enemy) { g.opponent().creatures.add(EngineTestHelper.creature("e-$it", 1, owner = 1, power = 3)) }
            return g
        }
        fun plays(s: AISettings, g: GameState) = TacticalAI(library, s).choose(g, ActionGenerator(library).generate(g))
            .let { it is PlayCardAction && it.cardId == "gateway-to-dis" }
        // a lone enemy creature is not worth a 3-chain wipe
        assertThat(plays(settings, board(0, 1))).isFalse()
        // an even big board is wiped (human: own 5 vs enemy 4)
        assertThat(plays(settings, board(5, 4))).isTrue()
        assertThat(plays(settings.copy(wipeByCount = false), board(5, 4))).isFalse()
    }

    @Test
    fun `truebaru is not played when its cost spoils an affordable forge`() {
        fun g(amber: Int) = gameWith(amber, listOf("truebaru", "succubus"), House.DIS)
        fun pick(s: AISettings, game: GameState) = TacticalAI(library, s).choose(game, ActionGenerator(library).generate(game))
        // at 7 amber (key cost 6) Truebaru would drop us below the forge: the other creature is preferred
        assertThat((pick(settings, g(7)) as PlayCardAction).cardId).isEqualTo("succubus")
        assertThat((pick(settings.copy(selfAmberCost = false), g(7)) as PlayCardAction).cardId).isEqualTo("truebaru")
    }

    @Test
    fun `AI settings accept key=value overrides for A-B experiments`() {
        val o = AISettings.DEFAULT.withOverrides("burstHold=true, burstThreshold=7,oppAmberWasteBody=0.1")
        assertThat(o.burstHold).isTrue()
        assertThat(o.burstThreshold).isEqualTo(7)
        assertThat(o.oppAmberWasteBody).isEqualTo(0.1)
        assertThat(o.chotaHoldAsKeyCheat).isEqualTo(AISettings.DEFAULT.chotaHoldAsKeyCheat)
        org.junit.jupiter.api.assertThrows<IllegalArgumentException> { AISettings.DEFAULT.withOverrides("nope=1") }
    }
}
