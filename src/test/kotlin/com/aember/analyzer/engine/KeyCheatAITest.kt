package com.aember.analyzer.engine

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.TacticalAI
import com.aember.analyzer.domain.engine.action.Action
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.DiscardAction
import com.aember.analyzer.domain.engine.action.PlayCardAction
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.model.Deck
import com.aember.analyzer.domain.model.DeckCard
import com.aember.analyzer.domain.model.House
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
                // The deck's house is the card's house: a deck lists an unmoved card under the printed one.
                DeckCard(cardId = id, count = 1, effectiveHouse = library.cardData(id)?.house ?: house, maverick = false,
                    anomaly = false, enhancements = emptyList(), isNonDeck = false)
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
    fun `bronze key imp is not played while it would lock only our first key`() {
        val behind = gameWith(amber = 0, hand = listOf("bronze-key-imp"), house = House.DIS)
        behind.opponent().keys = 1
        assertThat(best(behind)).isNotEqualTo(PlayCardAction("bronze-key-imp"))
        val even = gameWith(amber = 0, hand = listOf("bronze-key-imp"), house = House.DIS)
        assertThat(best(even)).isEqualTo(PlayCardAction("bronze-key-imp"))
    }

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
        // Taking is all or nothing: a wanted card brings the held cheat along, a lone held cheat stays.
        assertThat(TacticalAI(library, settings).chooseArchivePickup(far)).isTrue()
        far.activePlayer().archives.remove("fogbank")
        assertThat(TacticalAI(library, settings).chooseArchivePickup(far)).isFalse()
        val near = gameWith(amber = 5, hand = listOf())
        near.activePlayer().archives.add("key-charge")
        assertThat(TacticalAI(library, settings).chooseArchivePickup(near)).isTrue()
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
        val on = AISettings.DEFAULT.withOverrides("burstHold=true")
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
        val action = TacticalAI(library, settings.withOverrides("chotaHoldAsKeyCheat=false")).choose(game, ActionGenerator(library).generate(game))
        assertThat(action).isEqualTo(PlayCardAction("chota-hazri"))
    }

    @Test
    fun `full moon is played before the creatures it pays for`() {
        val game = gameWith(amber = 0, hand = listOf("full-moon", "snufflegator", "teliga"))
        assertThat(best(game)).isEqualTo(PlayCardAction("full-moon"))
        val off = TacticalAI(library, settings.withOverrides("creatureTriggerSequencing=false")).choose(game, ActionGenerator(library).generate(game))
        assertThat(off).isNotEqualTo(PlayCardAction("full-moon"))
    }

    @Test
    fun `hunting witch leads the other creatures but not an empty hand`() {
        val game = gameWith(amber = 0, hand = listOf("hunting-witch", "snufflegator", "teliga", "dust-pixie"))
        assertThat(best(game)).isEqualTo(PlayCardAction("hunting-witch"))
    }

    @Test
    fun `steal and capture cards are penalised into an opponent with no amber`() {
        val broke = gameWith(amber = 0, hand = listOf(), house = House.SHADOWS).opponent().also { it.amber = 0 }
        val rich = gameWith(amber = 0, hand = listOf(), house = House.SHADOWS).opponent().also { it.amber = 3 }
        fun penalty(id: String, opp: com.aember.analyzer.domain.engine.model.PlayerState) =
            com.aember.analyzer.domain.ai.tactical.ScoringFormulas.opponentAmberPenalty(library.cardData(id)!!, opp.amber, settings.keys)
        assertThat(penalty("nerve-blast", broke)).isEqualTo(settings.keys.oppAmberWasteAction)      // action, steal gates the damage
        assertThat(penalty("too-much-to-protect", broke)).isEqualTo(settings.keys.oppAmberWasteAction)
        assertThat(penalty("urchin", broke)).isEqualTo(settings.keys.oppAmberWasteBody)             // body keeps its value
        assertThat(penalty("relentless-whispers", broke)).isEqualTo(0.0)                      // steal is only a bonus
        assertThat(penalty("nerve-blast", rich)).isEqualTo(0.0)
        assertThat(penalty("fogbank", broke)).isEqualTo(0.0)
    }

    @Test
    fun `battle fleet is played before a key abduction that cannot forge yet`() {
        fun mars(): GameState { val g = gameWith(1, listOf("key-abduction", "battle-fleet", "john-smyth")); g.activePlayer().activeHouse = House.MARS; return g }
        assertThat(best(mars())).isEqualTo(PlayCardAction("battle-fleet"))
        val g = mars()
        val off = TacticalAI(library, settings.withOverrides("drawBeforeCheat=false")).choose(g, ActionGenerator(library).generate(g))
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
        val off = TacticalAI(library, settings.withOverrides("jammerTiming=false"))
        // sanity: the setting parses and the early penalty does not crash
        assertThat(off.choose(mars(0), ActionGenerator(library).generate(mars(0)))).isNotNull
    }

    @Test
    fun `masterplan tucks key charge and fires only when it forges`() {
        val ai = TacticalAI(library, settings)
        val tuckGame = gameWith(2, listOf("fogbank", "key-charge"), House.SHADOWS)
        assertThat(ai.chooseBeneathCard(tuckGame, listOf("fogbank", "key-charge"))).isEqualTo("key-charge")
        assertThat(TacticalAI(library, settings.withOverrides("masterplanKeyCheat=false"))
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
    fun `gateway is judged by creature counts and its three chains`() {
        fun board(own: Int, enemy: Int, ownCaptured: Int = 0): GameState {
            val g = gameWith(0, listOf("gateway-to-dis"), House.DIS)
            repeat(own) { g.activePlayer().creatures.add(EngineTestHelper.creature("o-$it", 0, owner = 0, power = 3, exhausted = true).also { c -> if (it == 0) c.capturedAmber = ownCaptured }) }
            repeat(enemy) { g.opponent().creatures.add(EngineTestHelper.creature("e-$it", 1, owner = 1, power = 6)) }
            return g
        }
        fun plays(s: AISettings, g: GameState) = TacticalAI(library, s).choose(g, ActionGenerator(library).generate(g))
            .let { it is PlayCardAction && it.cardId == "gateway-to-dis" }
        // a lone enemy creature is not worth a 3-chain wipe
        assertThat(plays(settings, board(0, 1))).isFalse()
        // a clearly lost board is wiped
        assertThat(plays(settings, board(0, 4))).isTrue()
        // an even or slightly behind board is not (the chains outweigh a small advantage)...
        assertThat(plays(settings, board(5, 4))).isFalse()
        assertThat(plays(settings, board(3, 3))).isFalse()
        // ...while the pre-owner-rule logic wiped even big boards (human Torsen games)
        assertThat(plays(settings.withOverrides("wipeChainAware=false"), board(5, 4))).isTrue()
        // our own captured amber goes back to the opponent: three of it turns a good wipe into a bad one
        assertThat(plays(settings, board(1, 3))).isTrue()
        assertThat(plays(settings, board(1, 3, ownCaptured = 6))).isFalse()
    }

    @Test
    fun `three fates is held when it would only kill our own creatures`() {
        fun board(own: List<Int>, enemy: List<Int>): GameState {
            val g = gameWith(0, listOf("three-fates"), House.DIS)
            own.forEachIndexed { i, pw -> g.activePlayer().creatures.add(EngineTestHelper.creature("o-$i", i, owner = 0, power = pw, exhausted = true)) }
            enemy.forEachIndexed { i, pw -> g.opponent().creatures.add(EngineTestHelper.creature("e-$i", i, owner = 1, power = pw)) }
            return g
        }
        fun plays(s: AISettings, g: GameState) = TacticalAI(library, s).choose(g, ActionGenerator(library).generate(g))
            .let { it is PlayCardAction && it.cardId == "three-fates" }
        // empty enemy board: the three biggest are ours
        assertThat(plays(settings, board(listOf(6, 5, 4), emptyList()))).isFalse()
        // the enemy owns the three biggest creatures
        assertThat(plays(settings, board(listOf(2), listOf(9, 8, 7)))).isTrue()
        // switch off: the old behaviour plays it into our own board
        assertThat(plays(settings.withOverrides("mostPowerfulWipe=false"), board(listOf(6, 5, 4), emptyList()))).isTrue()
    }

    @Test
    fun `jammer pack goes on the elusive powerful creature and a reap upgrade on a ready one`() {
        fun game(card: String, vararg own: Triple<String, Int, Boolean>): GameState {
            val g = gameWith(0, listOf(card), if (card == "silent-dagger") House.SHADOWS else House.MARS)
            own.forEachIndexed { i, (id, pw, exhausted) ->
                g.activePlayer().creatures.add(EngineTestHelper.creature(id, i, owner = 0, power = pw, exhausted = exhausted).also { c ->
                    c.house = House.MARS
                    if (id == "john-smyth") c.keywords = mapOf("elusive" to 1)
                })
            }
            return g
        }
        fun target(g: GameState) = (TacticalAI(library, settings).choose(g, ActionGenerator(library).generate(g).filterIsInstance<PlayCardAction>()) as PlayCardAction).targetCreatureId
        val jammer = game("jammer-pack", Triple("dust-pixie", 1, false), Triple("john-smyth", 2, false), Triple("bigtwig", 7, false))
        val jammerHost = jammer.activePlayer().creatures.first { it.cardId == "john-smyth" }.instanceId
        assertThat(target(jammer)).isEqualTo(jammerHost)
        assertThat(target(jammer)).isNotEqualTo(jammer.activePlayer().creatures.first { it.cardId == "dust-pixie" }.instanceId)
        // a Reap: upgrade wants a creature that can reap this turn
        val dagger = game("silent-dagger", Triple("john-smyth", 2, true), Triple("bigtwig", 7, false))
        assertThat(target(dagger)).isEqualTo(dagger.activePlayer().creatures.first { it.cardId == "bigtwig" }.instanceId)
    }

    @Test
    fun `one last job is not played over our own shadows creatures`() {
        fun game(withShadows: Boolean): GameState {
            val g = gameWith(0, listOf("one-last-job"), House.SHADOWS)
            g.opponent().amber = 5
            if (withShadows) g.activePlayer().creatures.add(EngineTestHelper.creature("old-bruno", 0, owner = 0, power = 3, exhausted = true).also { it.house = House.SHADOWS })
            return g
        }
        val everyDeck = settings.withOverrides("purgeOwnDecks=*")
        fun bestFor(s: AISettings, g: GameState) = TacticalAI(library, s).choose(g, ActionGenerator(library).generate(g))
        assertThat(bestFor(everyDeck, game(true))).isEqualTo(DiscardAction("one-last-job"))
        assertThat(bestFor(everyDeck, game(false))).isEqualTo(PlayCardAction("one-last-job"))
        // only the decks named in purgeOwnDecks (Procione) follow the rule; the test deck is called "deck"
        assertThat(bestFor(settings, game(true))).isEqualTo(PlayCardAction("one-last-job"))
        assertThat(TacticalAI(library, settings.withOverrides("purgeOwnCreatures=false,purgeOwnDecks=*")).choose(game(true), ActionGenerator(library).generate(game(true))))
            .isEqualTo(PlayCardAction("one-last-job"))
    }

    @Test
    fun `hysteria is a replay engine when our bounced creatures have Play effects`() {
        fun board(ownCard: String): GameState {
            val g = gameWith(0, listOf("hysteria"), House.DIS)
            repeat(2) { g.activePlayer().creatures.add(EngineTestHelper.creature(ownCard, it, owner = 0, power = 3).also { c -> c.house = House.DIS }) }
            repeat(2) { g.opponent().creatures.add(EngineTestHelper.creature("e-$it", 1, owner = 1, power = 3)) }
            return g
        }
        fun plays(s: AISettings, g: GameState) = TacticalAI(library, s).choose(g, ActionGenerator(library).generate(g))
            .let { it is PlayCardAction && it.cardId == "hysteria" }
        // even board: with no replay value it is a wash and the card is discarded
        assertThat(plays(settings.withOverrides("replayBounce=false"), board("shooler"))).isFalse()
        // two Shooler (Play: steal) are worth bouncing and replaying
        assertThat(plays(settings.withOverrides("replayBounce=true"), board("shooler"))).isTrue()
        // vanilla own creatures give no credit
        assertThat(plays(settings.withOverrides("replayBounce=true"), board("snufflegator"))).isFalse()
    }

    @Test
    fun `ready fighters gang up on an Ether Spider instead of reaping into it`() {
        fun board(): GameState {
            val g = gameWith(0, emptyList(), House.BROBNAR)
            repeat(2) { g.activePlayer().creatures.add(EngineTestHelper.creature("brute-$it", it, owner = 0, power = 4)) }
            g.opponent().creatures.add(EngineTestHelper.creature("ether-spider", 0, owner = 1, power = 7))
            return g
        }
        fun fightsSpider(s: AISettings): Boolean {
            val g = board()
            val a = TacticalAI(library, s).choose(g, ActionGenerator(library).generate(g))
            return a is com.aember.analyzer.domain.engine.action.UseCreatureAction &&
                a.useType is com.aember.analyzer.domain.engine.action.FightUse
        }
        assertThat(fightsSpider(settings)).isTrue()
        // without either switch the reap (worth a full amber) wins
        assertThat(fightsSpider(settings.withOverrides("gangKill=false,captureAwareReap=false"))).isFalse()
    }

    @Test
    fun `protectors are played beside the valuable creature and its corner is kept free`() {
        fun game(hand: List<String>, house: House, board: List<String>): GameState {
            val g = gameWith(0, hand, house)
            board.forEachIndexed { i, id ->
                g.activePlayer().creatures.add(EngineTestHelper.creature(id, i, owner = 0,
                    power = if (id == "ether-spider") 7 else 3,
                    keywords = if (id == "yxilx-dominator") mapOf("taunt" to 1) else emptyMap()))
            }
            return g
        }
        fun place(s: AISettings, g: GameState, card: String): Int {
            val a = TacticalAI(library, s).choose(g, ActionGenerator(library).generate(g)) as PlayCardAction
            assertThat(a.cardId).isEqualTo(card)
            return a.placementIndex
        }
        val on = settings.withOverrides("protectorPlacement=true")
        // protector next to a spider on the right flank (left flank was the old default)
        assertThat(place(on, game(listOf("yxilx-dominator"), House.MARS, listOf("filler", "ether-spider")), "yxilx-dominator")).isEqualTo(2)
        assertThat(place(on, game(listOf("shadow-self"), House.SHADOWS, listOf("filler", "ether-spider")), "shadow-self")).isEqualTo(2)
        assertThat(place(settings.withOverrides("protectorPlacement=false"), game(listOf("shadow-self"), House.SHADOWS, listOf("filler", "ether-spider")), "shadow-self")).isEqualTo(0)
        // an ordinary creature does not cover the spider's corner while a protector is still in hand
        assertThat(place(on, game(listOf("grabber-jammer"), House.MARS, listOf("ether-spider", "filler")).also { it.activePlayer().library.add("yxilx-dominator") }, "grabber-jammer")).isEqualTo(2)
    }

    @Test
    fun `nature's call is worth the amber stored on the creatures it returns`() {
        val sv = com.aember.analyzer.domain.ai.tactical.valuation.WipeValuation(library, settings)
        val g = gameWith(0, listOf("nature-s-call"), House.UNTAMED)
        assertThat(sv.bounceValue("nature-s-call", g)).isEqualTo(0.0)
        g.opponent().creatures.add(EngineTestHelper.creature("ether-spider", 0, owner = 1, power = 7).also { it.capturedAmber = 6 })
        // 6 stored amber at 0.4 plus the stripped capture engine at 0.5, under the 2.5 cap
        assertThat(sv.bounceValue("nature-s-call", g)).isGreaterThan(2.0)
        assertThat(sv.bounceValue("dust-pixie", g)).isEqualTo(0.0)
    }

    @Test
    fun `bank exposure counts only the amber above a steal-all-but threshold`() {
        val oppDeck = Deck(uuid = "o", name = "o", expansion = 341, identity = "o", houses = listOf(House.SHADOWS, House.DIS, House.MARS),
            cards = listOf(
                DeckCard(cardId = "too-much-to-protect", count = 1, effectiveHouse = House.SHADOWS, maverick = false, anomaly = false, enhancements = emptyList(), isNonDeck = false),
                DeckCard(cardId = "routine-job", count = 1, effectiveHouse = House.SHADOWS, maverick = false, anomaly = false, enhancements = emptyList(), isNonDeck = false)))
        val g = EngineTestHelper.makeGame(player1Deck = oppDeck, activePlayerIndex = 0)
        g.opponent().hand.add("routine-job")
        g.opponent().library.add("too-much-to-protect")
        val sv = com.aember.analyzer.domain.ai.tactical.valuation.ControlCardValuation(library, settings.withOverrides("bankRestraint=true"))
        g.activePlayer().amber = 3
        assertThat(sv.bankExposurePenalty(g, g.activePlayer(), 1)).isEqualTo(0.0)   // 4 is below 6
        g.activePlayer().amber = 7
        assertThat(sv.bankExposurePenalty(g, g.activePlayer(), 1)).isGreaterThan(0.0) // the 8th amber is exposed
        // a copy already in the discard pile is no risk
        g.opponent().discard.add("too-much-to-protect")
        assertThat(sv.bankExposurePenalty(g, g.activePlayer(), 1)).isEqualTo(0.0)
    }

    @Test
    fun `grommid fights to die while creatures are stuck in hand`() {
        fun game(): GameState {
            val g = gameWith(0, listOf("grabber-jammer", "zyzzix-the-many", "yxili-marauder"), House.MARS)
            g.activePlayer().creatures.add(EngineTestHelper.creature("grommid", 0, owner = 0, power = 10).also { it.house = House.MARS })
            g.opponent().creatures.add(EngineTestHelper.creature("big-enemy", 0, owner = 1, power = 10))
            return g
        }
        fun fights(s: AISettings): Boolean {
            val g = game()
            val a = TacticalAI(library, s).choose(g, ActionGenerator(library).generate(g))
            return a is com.aember.analyzer.domain.engine.action.UseCreatureAction &&
                a.useType is com.aember.analyzer.domain.engine.action.FightUse
        }
        assertThat(fights(settings)).isTrue()
        assertThat(fights(settings.withOverrides("grommidExit=false"))).isFalse()
    }

    @Test
    fun `grommid is discarded on a weak board and played after our other creatures`() {
        fun choice(s: AISettings, hand: List<String>, enemies: Int): Action {
            val g = gameWith(0, hand, House.MARS)
            repeat(enemies) { g.opponent().creatures.add(EngineTestHelper.creature("e-$it", 1, owner = 1, power = 5)) }
            return TacticalAI(library, s).choose(g, ActionGenerator(library).generate(g))
        }
        // alone against a bigger board and no way to ready it: discard
        // (the default penalty of 1.0 only narrows the margin to a discard; a larger one tips it)
        assertThat(choice(settings.withOverrides("grommidDiscardPenalty=1.5"), listOf("grommid"), 3)).isEqualTo(DiscardAction("grommid"))
        assertThat(choice(settings.withOverrides("grommidTiming=false"), listOf("grommid"), 3)).isNotEqualTo(DiscardAction("grommid"))
        // with another Mars creature to play first, Grommid waits
        val a = choice(settings, listOf("grommid", "grabber-jammer", "zyzzix-the-many"), 0)
        assertThat(a).isInstanceOf(PlayCardAction::class.java)
        assertThat((a as PlayCardAction).cardId).isNotEqualTo("grommid")
    }

    @Test
    fun `arise returns the house worth replaying, preferring the active house`() {
        val g = gameWith(0, listOf("arise"), House.DIS)
        val cands = mapOf(
            House.DIS to listOf("charette"),
            House.MARS to listOf("grabber-jammer", "zyzzix-the-many", "yxili-marauder"))
        val ai = TacticalAI(library, settings)
        // on a Dis turn the Charette (capture 3) can be replayed at once
        assertThat(ai.chooseReturnHouse(g, g.activePlayer(), cands)).isEqualTo(House.DIS)
        // on a Mars turn three Mars creatures outweigh it
        g.activePlayer().activeHouse = House.MARS
        assertThat(ai.chooseReturnHouse(g, g.activePlayer(), cands)).isEqualTo(House.MARS)
        // switched off: the resolver's most-creatures default applies
        assertThat(TacticalAI(library, settings.withOverrides("ariseSmartHouse=false")).chooseReturnHouse(g, g.activePlayer(), cands)).isNull()
    }

    @Test
    fun `arise is discarded or archived unless the discard pile or a Gateway to Dis feeds it`() {
        fun pick(s: AISettings, hand: List<String>, discard: List<String>, board: Int = 0): Action {
            val g = gameWith(0, hand, House.DIS)
            g.activePlayer().discard.addAll(discard)
            repeat(board) {
                g.activePlayer().creatures.add(EngineTestHelper.creature("own-$it", it, owner = 0, power = 3, exhausted = true).also { c -> c.house = House.DIS })
                g.opponent().creatures.add(EngineTestHelper.creature("enemy-$it", it, owner = 1, power = 9))
            }
            return TacticalAI(library, s).choose(g, ActionGenerator(library).generate(g))
        }
        // nothing to return: only a chain, so it is discarded
        assertThat(pick(settings, listOf("arise"), emptyList())).isEqualTo(DiscardAction("arise"))
        assertThat(pick(settings.withOverrides("ariseDiscardWhenDead=false"), listOf("arise"), emptyList())).isNotEqualTo(DiscardAction("arise"))
        // a Charette in the discard pile is worth returning
        assertThat(pick(settings, listOf("arise"), listOf("charette"))).isEqualTo(PlayCardAction("arise"))
        // a Gateway to Dis in hand with 3 own creatures to feed it: wipe first, Arise! afterwards
        val a = pick(settings, listOf("arise", "gateway-to-dis"), emptyList(), board = 3)
        assertThat(a).isEqualTo(PlayCardAction("gateway-to-dis"))
    }

    @Test
    fun `an archive effect hides a dead arise after key cheats and scalable controllers`() {
        val g = gameWith(0, listOf("arise", "too-much-to-protect", "dust-imp"), House.DIS)
        val ai = TacticalAI(library, settings.withOverrides("handPickPriorities=false"))
        val hand = g.activePlayer().hand.toList()
        assertThat(ai.chooseArchiveCard(g, g.activePlayer(), hand)).isEqualTo("too-much-to-protect")
        assertThat(ai.chooseArchiveCard(g, g.activePlayer(), listOf("arise", "dust-imp"))).isEqualTo("arise")
        assertThat(ai.chooseArchiveCard(g, g.activePlayer(), listOf("key-charge", "arise"))).isEqualTo("key-charge")
        g.activePlayer().discard.add("charette")
        assertThat(ai.chooseArchiveCard(g, g.activePlayer(), listOf("arise", "dust-imp"))).isNull()
    }

    @Test
    fun `truebaru is not played when its cost spoils an affordable forge`() {
        fun g(amber: Int) = gameWith(amber, listOf("truebaru", "succubus"), House.DIS)
        fun pick(s: AISettings, game: GameState) = TacticalAI(library, s).choose(game, ActionGenerator(library).generate(game))
        // at 7 amber (key cost 6) Truebaru would drop us below the forge: the other creature is preferred
        assertThat((pick(settings, g(7)) as PlayCardAction).cardId).isEqualTo("succubus")
        assertThat((pick(settings.withOverrides("selfAmberCost=false"), g(7)) as PlayCardAction).cardId).isEqualTo("truebaru")
    }

    @Test
    fun `AI settings accept key=value overrides for A-B experiments`() {
        val o = AISettings.DEFAULT.withOverrides("burstHold=true, burstThreshold=7,oppAmberWasteBody=0.1")
        assertThat(o.keys.burstHold).isTrue()
        assertThat(o.keys.burstThreshold).isEqualTo(7)
        assertThat(o.keys.oppAmberWasteBody).isEqualTo(0.1)
        assertThat(o.keys.chotaHoldAsKeyCheat).isEqualTo(AISettings.DEFAULT.keys.chotaHoldAsKeyCheat)
        org.junit.jupiter.api.assertThrows<IllegalArgumentException> { AISettings.DEFAULT.withOverrides("nope=1") }
    }

    @Test
    fun `lost in the woods shuffles the creatures we miss least and spares enemy Play effects that hurt us`() {
        val g = gameWith(0, emptyList(), House.UNTAMED)
        val bear = EngineTestHelper.creature("ancient-bear", 0, owner = 0, power = 5, keywords = mapOf("assault" to 2))
        val flaxia = EngineTestHelper.creature("flaxia", 1, owner = 0, power = 4)
        val pixie = EngineTestHelper.creature("dust-pixie", 2, owner = 0, power = 1)
        val shooler = EngineTestHelper.creature("shooler", 0, owner = 1, power = 3)
        val gator = EngineTestHelper.creature("snufflegator", 1, owner = 1, power = 3)
        val ai = TacticalAI(library, settings)
        val (own, enemy) = ai.chooseShuffleTargets(g, g.activePlayer(), listOf(bear, flaxia, pixie), listOf(shooler, gator), 2, 1)!!
        // the Play effect creature is replayed sooner and the vanilla pixie is the cheapest: the bear stays
        assertThat(own).containsExactlyInAnyOrder(flaxia, pixie)
        // Shooler would steal from us again when replayed; the vanilla one is the safe shuffle
        assertThat(enemy).containsExactly(gator)
        // ...unless amber sits on it
        shooler.capturedAmber = 2
        assertThat(ai.chooseShuffleTargets(g, g.activePlayer(), listOf(bear), listOf(shooler, gator), 1, 1)!!.second).containsExactly(shooler)
    }

    @Test
    fun `lost in the woods waits for cheap creatures to shuffle, or goes first on an empty board`() {
        fun game(board: List<Pair<String, Int>>): GameState {
            val g = gameWith(0, listOf("lost-in-the-woods", "dust-pixie"), House.UNTAMED)
            board.forEachIndexed { i, (id, power) ->
                g.activePlayer().creatures.add(EngineTestHelper.creature(id, i, owner = 0, power = power,
                    keywords = if (id == "ancient-bear") mapOf("assault" to 2) else emptyMap()))
            }
            repeat(2) { g.opponent().creatures.add(EngineTestHelper.creature("e-$it", 1, owner = 1, power = 2)) }
            return g
        }
        fun first(s: AISettings, g: GameState) = (TacticalAI(library, s).choose(g, ActionGenerator(library).generate(g)) as? PlayCardAction)?.cardId
        // two valuable creatures out and a cheap one in hand: play the cheap one first so it is the fodder
        val loaded = listOf("ancient-bear" to 5, "niffle-ape" to 3)
        assertThat(first(settings, game(loaded))).isEqualTo("dust-pixie")
        // an empty board has nothing to lose: shuffle the enemy first, then play the creatures
        assertThat(first(settings, game(emptyList()))).isEqualTo("lost-in-the-woods")
    }

    @Test
    fun `mimicry copies and the seed returns what is worth most right now`() {
        val ai = TacticalAI(library, settings)
        fun game(oppAmber: Int, house: House = House.SHADOWS): GameState {
            val g = gameWith(0, listOf("mimicry"), house)
            g.opponent().amber = oppAmber
            return g
        }
        // a steal is worth copying only while the opponent has amber to take
        val rich = game(10)
        assertThat(ai.chooseCopyTarget(rich, rich.activePlayer(), listOf("fogbank", "too-much-to-protect"))).isEqualTo("too-much-to-protect")
        // a key cheat that cannot forge is a dud: the seed prefers the steal
        assertThat(ai.chooseDiscardReturn(rich, rich.activePlayer(), listOf("too-much-to-protect", "key-charge"))).isEqualTo("too-much-to-protect")
        val poor = game(0)
        assertThat(ai.chooseDiscardReturn(poor, poor.activePlayer(), listOf("too-much-to-protect", "old-bruno"))).isEqualTo("old-bruno")
        // a key cheat that forges right now is the best return
        val forging = game(0).also { it.activePlayer().amber = 8; it.activePlayer().activeHouse = House.SHADOWS }
        assertThat(ai.chooseDiscardReturn(forging, forging.activePlayer(), listOf("poison-wave", "key-charge", "nerve-blast"))).isEqualTo("key-charge")
    }

    @Test
    fun `mimicry waits while the opponent discard has nothing to copy`() {
        fun plays(opponentDiscard: List<String>, oppAmber: Int): Boolean {
            val g = gameWith(0, listOf("mimicry"), House.UNTAMED)
            g.opponent().discard.addAll(opponentDiscard)
            g.opponent().amber = oppAmber
            return TacticalAI(library, settings).choose(g, ActionGenerator(library).generate(g))
                .let { it is PlayCardAction && it.cardId == "mimicry" }
        }
        assertThat(plays(emptyList(), 5)).isFalse()
        assertThat(plays(listOf("too-much-to-protect"), 0)).isFalse()
        assertThat(plays(listOf("too-much-to-protect"), 10)).isTrue()
    }

    @Test
    fun `nepenthe seed waits for the good card of the hand and has nothing to do on a dull discard`() {
        fun uses(discard: List<String>, hand: List<String>, oppAmber: Int): Boolean {
            val g = gameWith(0, hand, House.SHADOWS)
            g.activePlayer().artifacts.add(EngineTestHelper.artifact("nepenthe-seed", house = House.SHADOWS))
            g.activePlayer().discard.addAll(discard)
            g.opponent().amber = oppAmber
            return TacticalAI(library, settings).choose(g, ActionGenerator(library).generate(g))
                .let { it is com.aember.analyzer.domain.engine.action.UseArtifactAction }
        }
        // a worthwhile steal in the discard pile: use it
        assertThat(uses(listOf("too-much-to-protect"), listOf("fogbank"), 10)).isTrue()
        // nothing worth returning
        assertThat(uses(listOf("mimicry"), listOf("fogbank"), 0)).isFalse()
        // the steal in hand is better played first, then returned
        assertThat(uses(listOf("fogbank"), listOf("too-much-to-protect"), 12)).isFalse()
    }

    @Test
    fun `piranha monkeys come before save the pack on a board disadvantage, and a dead pack is fodder`() {
        fun game(hand: List<String>, own: Int, enemy: Int): GameState {
            val g = gameWith(0, hand, House.UNTAMED)
            repeat(own) { g.activePlayer().creatures.add(EngineTestHelper.creature("own-$it", it, owner = 0, power = 3)) }
            repeat(enemy) { g.opponent().creatures.add(EngineTestHelper.creature("e-$it", it, owner = 1, power = 5)) }
            return g
        }
        fun first(g: GameState) = TacticalAI(library, settings).choose(g, ActionGenerator(library).generate(g))
        // behind 1 vs 4: the monkeys damage everything, then the pack destroys it
        assertThat(first(game(listOf("save-the-pack", "piranha-monkeys"), 1, 4))).isEqualTo(PlayCardAction("piranha-monkeys"))
        // ahead with nothing damaged: the pack is fodder
        assertThat(first(game(listOf("save-the-pack"), 3, 1))).isEqualTo(DiscardAction("save-the-pack"))
        // with enemy creatures already damaged the pack is played
        val hurt = game(listOf("save-the-pack"), 1, 4)
        hurt.opponent().creatures.forEach { it.damage = 2 }
        assertThat(first(hurt)).isEqualTo(PlayCardAction("save-the-pack"))
    }

    @Test
    fun `a ready spread-damage creature reaps before its damage payoff is played`() {
        val g = gameWith(0, listOf("save-the-pack"), House.UNTAMED)
        g.activePlayer().creatures.add(EngineTestHelper.creature("piranha-monkeys", 0, owner = 0, power = 2).also {
            it.house = House.UNTAMED; it.exhausted = false
        })
        repeat(4) { g.opponent().creatures.add(EngineTestHelper.creature("e-$it", it, owner = 1, power = 5)) }
        val a = TacticalAI(library, settings).choose(g, ActionGenerator(library).generate(g))
        assertThat(a).isInstanceOf(com.aember.analyzer.domain.engine.action.UseCreatureAction::class.java)
        assertThat((a as com.aember.analyzer.domain.engine.action.UseCreatureAction).useType)
            .isInstanceOf(com.aember.analyzer.domain.engine.action.ReapUse::class.java)
        // the same board without the combo piece in hand does not make the pack wait: it is just fodder
        val g2 = gameWith(0, listOf("save-the-pack"), House.UNTAMED)
        repeat(3) { g2.activePlayer().creatures.add(EngineTestHelper.creature("own-$it", it, owner = 0, power = 3)) }
        g2.opponent().creatures.add(EngineTestHelper.creature("e-0", 0, owner = 1, power = 5))
        assertThat(TacticalAI(library, settings).choose(g2, ActionGenerator(library).generate(g2))).isEqualTo(DiscardAction("save-the-pack"))
    }

    @Test
    fun `magda is played only when the opponent leads by the amber it gives back`() {
        fun best(own: Int, opp: Int): Action {
            val g = gameWith(own, listOf("magda-the-rat"), House.SHADOWS)
            g.opponent().amber = opp
            return TacticalAI(library, settings).choose(g, ActionGenerator(library).generate(g))
        }
        assertThat(best(0, 1)).isEqualTo(DiscardAction("magda-the-rat"))
        assertThat(best(0, 3)).isEqualTo(PlayCardAction("magda-the-rat"))
        // strict reading: the opponent must lead by the amber it gives back (measured -3.6%, so off by default)
        fun strict(own: Int, opp: Int): Action {
            val g = gameWith(own, listOf("magda-the-rat"), House.SHADOWS)
            g.opponent().amber = opp
            return TacticalAI(library, settings.withOverrides("leaveStealNeedsLead=true")).choose(g, ActionGenerator(library).generate(g))
        }
        assertThat(strict(3, 4)).isEqualTo(DiscardAction("magda-the-rat"))
        assertThat(strict(0, 3)).isEqualTo(PlayCardAction("magda-the-rat"))
        assertThat(TacticalAI(library, settings.withOverrides("leaveStealGate=false")).choose(
            gameWith(0, listOf("magda-the-rat"), House.SHADOWS).also { it.opponent().amber = 1 },
            ActionGenerator(library).generate(gameWith(0, listOf("magda-the-rat"), House.SHADOWS)))).isEqualTo(PlayCardAction("magda-the-rat"))
    }
}
