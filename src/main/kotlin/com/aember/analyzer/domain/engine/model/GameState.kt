package com.aember.analyzer.domain.engine.model

import com.aember.analyzer.domain.engine.fidelity.FidelityLevel
import com.aember.analyzer.domain.model.CardKey

data class GameState(
    val players: List<PlayerState>,
    var activePlayerIndex: Int = 0,
    var firstPlayerIndex: Int = 0,
    var round: Int = 1,
    var turn: Int = 1,
    var winnerIndex: Int? = null,
    var endCause: EndCause? = null,
    val log: MutableList<LogEntry> = mutableListOf(),
    val fidelityLog: MutableList<FidelityEntry> = mutableListOf(),
    var maxRounds: Int = 40,
    var done: Boolean = false,
    var actionsThisPhase: Int = 0,
    /**
     * First-turn rule (keyteki SetupPhase.firstPlayerEffects): during the first player's first
     * turn, once a card has been played, used or discarded, the active house no longer allows
     * playing or discarding. Set by the engine at setup, cleared at the end of that main phase.
     */
    var firstTurnRule: Boolean = false,
    /** Ragnarok: no creature can reap for the rest of the turn. */
    var noReapThisTurn: Boolean = false,
    /** The Pale Star: every creature has 1 power and 0 armor for the rest of the turn. */
    var creaturesReducedThisTurn: Boolean = false,
    /** Into the Night: until the start of this player's next turn, non-Shadows creatures cannot be used to fight. */
    var noNonShadowsFightUntilTurnOf: Int? = null,
    /** Sow Salt: until the start of this player's next turn, creatures cannot be used to reap. */
    var noReapUntilTurnOf: Int? = null,
    /** We Can All Win: both players' keys cost this much less until the end of [keyDiscountOwner]'s next turn. */
    var keyDiscount: Int = 0,
    /** Diplo-Macy: until the start of this player's next turn every creature exalts itself before it fights. */
    var exaltBeforeFightUntilTurnOf: Int? = null,
    var keyDiscountOwner: Int = 0,
    var keyDiscountOwnerTurnStarted: Boolean = false,
    var endPhaseRightNow: Boolean = false,
    var keyColorChooser: ((PlayerState, List<KeyColor>) -> KeyColor?)? = null,
    /** Book of leQ: the turn that is ending has no ready or draw step. */
    var skipReadyAndDraw: Boolean = false,
    // Temporary state used inside a single effect resolution.
    var lastStealAmount: Int = 0,
    var lastDamageDestroyed: Boolean = false,
    var lastDamagedTargetId: String? = null,
    var lastHealAmount: Int = 0,
    var lastHealedTargetId: String? = null,
    var lastSacrificeSucceeded: Boolean = false,
    var lastPurgedFromDiscard: Int = 0,

    /** The creature currently being fought (Before Fight triggers read it: Lord Golgotha, Zorg). */
    var currentFightTargetId: String? = null,

    /** Creatures the current fight's damage kills: they are "destroyed fighting" (splash and redirects included). */
    var fightVictims: Set<String> = emptySet(),

    /** Neighbors of the last declared defender, taken before the fight resolved (Smite). */
    var lastFightDefenderNeighbors: List<String> = emptyList(),

    /** Creature reaps so far this turn (Æmber Conduction Unit). */
    var creatureReapsThisTurn: Int = 0,

    /**
     * Gabos Longarms: when set during a fight, the attacker's damage goes to this
     * creature instead of the fight target.
     */
    var fightDamageRedirectId: String? = null,

    /** Evasion Sigil: cancel the fight currently being resolved. */
    var cancelCurrentFight: Boolean = false,

    /** Mimicry: recursion guard for chained play-as-copy resolutions. */
    var playCopyDepth: Int = 0,

    /** Mimicry: the card physically being played while it resolves another card's play effect. */
    @get:com.fasterxml.jackson.annotation.JsonIgnore
    var copyingCard: InPlayCard? = null,

    /** Guards Replicators triggering each other's reap forever. */
    var reapCopyDepth: Int = 0,

    /** The event currently being dispatched by the EventBus, for event-aware effects. */
    var currentEvent: com.aember.analyzer.domain.engine.events.GameEvent? = null,

    /**
     * Turn-scoped event subscriptions (Phase 2.2, e.g. Looter Goblin / Loot the
     * Bodies); fired by the EventBus until the end of the activating turn.
     */
    val turnScopedReactions: MutableList<com.aember.analyzer.domain.engine.dsl.TurnScopedReaction> = mutableListOf(),

    // Tracks creatures temporarily controlled by an effect (instanceId -> original controller index).
    val temporaryControllers: MutableMap<String, Int> = mutableMapOf(),

    /**
     * Seeded per-match random source used for every in-game shuffle and random
     * pick so matches are reproducible from their seed. GameEngine seeds this
     * from the match seed; the default instance is only for ad-hoc usage.
     */
    var rng: java.util.Random = java.util.Random()
) {
    private var madeIds = 0

    /** Set once a gigantic creature has entered play, so games without one never look for halves to separate. */
    var giganticEnteredPlay = false

    /** A gigantic creature that left play is two cards again, side by side in the zone it went to. */
    fun splitGigantics() {
        if (!giganticEnteredPlay) return
        players.forEach { player ->
            listOf(player.library, player.hand, player.discard, player.archives, player.purged).forEach { split(it) }
            player.abductedCardIds.filter(CardKey::isComposed).forEach {
                player.abductedCardIds.remove(it)
                player.abductedCardIds.addAll(CardKey.parts(it))
            }
            player.cardsInPlay().forEach { split(it.beneathCardIds) }
        }
    }

    private fun split(zone: MutableList<String>) {
        var at = 0
        while (at < zone.size) {
            if (CardKey.isComposed(zone[at])) {
                // a card beneath another is written "owner:key"
                val owner = zone[at].substringBefore(':', "").let { if (it.isEmpty()) "" else "$it:" }
                val parts = CardKey.parts(zone[at].removePrefix(owner)).map { owner + it }
                zone[at] = parts.first()
                zone.addAll(at + 1, parts.drop(1))
            }
            at++
        }
    }

    /** The card whose ability is resolving, for "cannot be damaged by ..." and "would deal damage" rules. */
    var damageSource: InPlayCard? = null

    /** An id for a card an effect puts into play itself; counted, so a match replays with the same ids. */
    fun newInstanceId(): String = "made-${++madeIds}"

    /**
     * Per-match hook through which the seat's AI picks the card Masterplan tucks away
     * (null answer = the resolver's default pick). Wired by GameEngine; not part of the state.
     */
    @get:com.fasterxml.jackson.annotation.JsonIgnore
    var beneathChooser: ((PlayerState, List<String>) -> String?)? = null

    /** Arise-style house choice per player (null answer = the resolver's default). Wired by GameEngine; not part of the state. */
    @get:com.fasterxml.jackson.annotation.JsonIgnore
    var archiveCardChooser: ((PlayerState, List<String>) -> String?)? = null

    /** "You may archive a friendly card" picks per player (null answer = decline; unset = the resolver's default). */
    @get:com.fasterxml.jackson.annotation.JsonIgnore
    var archiveFromPlayChooser: ((PlayerState, List<InPlayCard>) -> InPlayCard?)? = null

    /**
     * Free card choices (source card id, offered card ids -> picked positions); null answer or unset = the card's
     * own fixed choice. Lets tests make the choices keyteki prompts for.
     */
    @get:com.fasterxml.jackson.annotation.JsonIgnore
    var creaturePicker: ((String, String, List<InPlayCard>) -> InPlayCard?)? = null

    /**
     * The seat's answer to a card's creature choice; null = the card's default. Apart from [creaturePicker], which
     * some scripts take to mean every choice is scripted (Zap, Quintrino Flux): the engine must leave that one empty.
     */
    var creatureChooser: ((PlayerState, String, List<InPlayCard>) -> InPlayCard?)? = null

    /** What the player resolves a bonus icon as, where a card allows others; null = the default. */
    var bonusIconChooser: ((PlayerState, com.aember.analyzer.domain.model.BonusIcon,
        List<com.aember.analyzer.domain.model.BonusIcon>) -> com.aember.analyzer.domain.model.BonusIcon?)? = null

    /** Yes/no choices (source card id, purpose); null answer or unset = the card's own fixed choice. Tests only. */
    @get:com.fasterxml.jackson.annotation.JsonIgnore
    var confirmChooser: ((String, String) -> Boolean?)? = null

    @get:com.fasterxml.jackson.annotation.JsonIgnore
    var cardChooser: ((String, List<String>) -> List<Int>?)? = null

    /** Whether the player turns down a "you may" fight worth this much (their AI's call). */
    var optionalFightDecliner: ((PlayerState, Double) -> Boolean)? = null

    /** Whether the player turns down an exalt that only pays through the opponent's key cost (their AI's call). */
    var keyTaxExaltDecliner: ((PlayerState) -> Boolean)? = null

    /** Not Finished with You: the only house whose creatures go back into the deck; null = all creatures. */
    var reshuffleHouseChooser: ((PlayerState, Map<com.aember.analyzer.domain.model.House, List<String>>) -> com.aember.analyzer.domain.model.House?)? = null

    /** Sloppy Labwork: the card of [hand] to discard; null = from the house with the fewest cards. */
    var handDiscardChooser: ((PlayerState, List<String>) -> String?)? = null

    /** Eyegor: the card of the looked-at [top] cards to keep; null = the card's default. */
    var topCardChooser: ((PlayerState, List<String>) -> String?)? = null

    /** House the player bans for their opponent (Tezmal, Restringuntus); null = the card's default. */
    var forcedHouseChooser: ((PlayerState) -> com.aember.analyzer.domain.model.House?)? = null
    var houseBanChooser: ((PlayerState) -> com.aember.analyzer.domain.model.House?)? = null

    /** House whose creatures Blinding Light stuns; null = the most creatures of both sides. */
    @get:com.fasterxml.jackson.annotation.JsonIgnore
    var keyforgeryChooser: ((PlayerState, PlayerState) -> com.aember.analyzer.domain.model.House?)? = null
    var stunHouseChooser: ((PlayerState) -> com.aember.analyzer.domain.model.House?)? = null

    /** Placement of a creature an effect puts into play (by card id); null = left flank. */
    var flankChooser: ((PlayerState, String) -> Int?)? = null

    /** Which of these discarded creatures the player plays; null = the card's default. */
    var playFromDiscardChooser: ((PlayerState, List<String>) -> String?)? = null

    /** Which of these creatures of theirs the player takes back to hand; null = the card's default. */
    var returnCreatureChooser: ((PlayerState, List<InPlayCard>) -> InPlayCard?)? = null

    /** Which of our own creatures an effect that makes us return one takes back (Hit and Run); null = the card's default. */
    var bounceChooser: ((PlayerState, List<InPlayCard>) -> InPlayCard?)? = null

    /** Creatures being destroyed at the same time: they do not react to each other's destruction. */
    @get:com.fasterxml.jackson.annotation.JsonIgnore
    val dyingTogether: MutableSet<String> = mutableSetOf()

    /** Lost in the Woods picks per player (null answer = the resolver's default). Wired by GameEngine; not part of the state. */
    @get:com.fasterxml.jackson.annotation.JsonIgnore
    var shuffleChooser: ((PlayerState, List<InPlayCard>, List<InPlayCard>, Int, Int) -> Pair<List<InPlayCard>, List<InPlayCard>>?)? = null

    /** Mimicry copy target and discard-return picks per player (null answer = the resolver's default). Wired by GameEngine. */
    @get:com.fasterxml.jackson.annotation.JsonIgnore
    var copyChooser: ((PlayerState, List<String>) -> String?)? = null

    /** Infurnace: (opponent's pile?, up to 2 cards of it) per player; null = the card's own default. Wired by GameEngine. */
    @get:com.fasterxml.jackson.annotation.JsonIgnore
    var infurnaceChooser: ((PlayerState) -> Pair<Boolean, List<String>>?)? = null

    @get:com.fasterxml.jackson.annotation.JsonIgnore
    var discardReturnChooser: ((PlayerState, List<String>) -> String?)? = null

    /** Damage "to a creature": which of [List] takes the [Int] damage; null = the default (the biggest enemy). */
    @get:com.fasterxml.jackson.annotation.JsonIgnore
    var damageTargetChooser: ((PlayerState, List<InPlayCard>, Int, Boolean) -> InPlayCard?)? = null

    /** The enemy card to destroy (Neutron Shark) or abduct (Uxlyx) - the [String] says which; null = the card's default. */
    @get:com.fasterxml.jackson.annotation.JsonIgnore
    var enemyTargetChooser: ((PlayerState, List<InPlayCard>, String) -> InPlayCard?)? = null

    /** "Archive a card from your discard pile" (Glyxl Proliferator); null = the card's own default. */
    @get:com.fasterxml.jackson.annotation.JsonIgnore
    var discardArchiveChooser: ((PlayerState, List<String>) -> String?)? = null

    /** "Return a card from your discard pile" (Glimmer, Gravid Cycle); null = the card's own default. */
    @get:com.fasterxml.jackson.annotation.JsonIgnore
    var recoverChooser: ((PlayerState, List<String>) -> String?)? = null

    @get:com.fasterxml.jackson.annotation.JsonIgnore
    var returnHouseChooser: ((PlayerState, Map<com.aember.analyzer.domain.model.House, List<String>>) -> com.aember.analyzer.domain.model.House?)? = null

    /** Per-match bridge to the real play/use path (the card library and its resolver are shared across concurrent matches). */
    @get:com.fasterxml.jackson.annotation.JsonIgnore internal var playBridge: com.aember.analyzer.domain.engine.dsl.CardPlayBridge? = null


    fun activePlayer(): PlayerState = players[activePlayerIndex]

    fun opponent(): PlayerState = players[1 - activePlayerIndex]

    fun opponent(of: PlayerState): PlayerState = players[1 - of.index]

    fun player(index: Int): PlayerState = players[index]

    fun log(message: String) {
        // lines that name an entry of a zone name the card, not the copy ([com.aember.analyzer.domain.model.CardKey])
        val shown = if ('#' in message) message.replace(KEY_SUFFIX, "") else message
        log.add(LogEntry(turn, round, activePlayerIndex, shown))
    }

    fun logFidelity(cardId: String, level: FidelityLevel, context: String) {
        fidelityLog.add(FidelityEntry(turn, cardId, level, context))
    }

    /**
     * Lambda used to find a card that redirects an opponent's amber gain.
     * Injected by the engine so GameState stays decoupled from specific card scripts.
     */
    var amberRedirector: ((player: PlayerState, amount: Int) -> InPlayCard?)? = null

    /**
     * Adds amber to a player, redirecting it if an opponent controls a redirector.
     */
    fun gainAmber(player: PlayerState, amount: Int, logMessage: String) {
        val redirector = amberRedirector?.invoke(player, amount)
        if (redirector != null && amount > 0) {
            val before = redirector.capturedAmber
            redirector.capturedAmber += amount
            log("$logMessage, but ${redirector.cardId} captures it (${redirector.cardId}: $before -> ${redirector.capturedAmber})")
        } else {
            val before = player.amber
            player.amber += amount
            log("$logMessage (${player.name}: $before -> ${player.amber})")
        }
    }

    /**
     * A ward stops one destroy, purge or leave-play of its creature, then it is gone (keyteki `Card.js`: an interrupt
     * on `onCardDestroyed`, `onCardPurged` and `onCardLeavesPlay` cancels the event and removes the ward).
     * Call before moving a creature out of play; true means "do not move it".
     */
    fun wardBlocks(card: InPlayCard, what: String = "leaving play"): Boolean {
        if (card.type != com.aember.analyzer.domain.model.CardType.CREATURE || !card.ward) return false
        card.spendWard()
        log("${card.cardId}'s ward prevents $what and is removed")
        return true
    }

    /** Marks [target] to be destroyed at the next state check unless its ward stops it. False when it did not. */
    fun markDestroyed(target: InPlayCard): Boolean {
        if (target.invulnerable) {
            log("${target.cardId} is invulnerable and cannot be destroyed")
            return false
        }
        if (wardBlocks(target, "being destroyed")) return false
        if (target.damage != Int.MAX_VALUE) target.damageWhenMarked = target.damage
        target.damage = Int.MAX_VALUE
        return true
    }

    /**
     * A creature leaving play gives the amber captured on it to the opponent of its controller
     * (keyteki `Card.onLeavesPlay`). Call right after removing the creature from play.
     */
    fun releaseCapturedAmber(card: InPlayCard) {
        if (card.type != com.aember.analyzer.domain.model.CardType.CREATURE || card.capturedAmber <= 0) return
        val amount = card.capturedAmber
        card.capturedAmber = 0
        val receiver = players[1 - card.controllerIndex]
        gainAmber(receiver, amount, "${receiver.name} gains $amount captured amber from ${card.cardId} leaving play")
    }
}

enum class EndCause {
    KEYS,
    TIMEOUT,
}

/**
 * Picks a random element using the given (seeded) random source, or null when empty.
 */
fun <T> List<T>.randomWith(rng: java.util.Random): T? =
    if (isEmpty()) null else this[rng.nextInt(size)]

/**
 * Aggregate counts of in-match actions, useful for analyzing AI behavior and match dynamics.
 */
data class MatchStatistics(
    var reaps: Int = 0,
    var fights: Int = 0,
    var actionAbilitiesUsed: Int = 0,
    var omniAbilitiesUsed: Int = 0,
    var cardsPlayed: Int = 0,
    var cardsDiscarded: Int = 0,
    var keysForged: Int = 0,
    var housesChosen: MutableMap<String, Int> = mutableMapOf()
) {
    fun totalActions(): Int = reaps + fights + actionAbilitiesUsed + omniAbilitiesUsed + cardsPlayed + cardsDiscarded
}

/** The suffix of a copy key, as it follows a card id; the "#id" of an instance follows a space and is kept. */
private val KEY_SUFFIX = Regex("(?<=[a-z0-9\\-])#[acdrs]*(?![a-z0-9\\-#])")

data class LogEntry(
    val turn: Int,
    val round: Int,
    val activePlayerIndex: Int,
    val message: String
)

data class FidelityEntry(
    val turn: Int,
    val cardId: String,
    val level: FidelityLevel,
    val context: String
)
