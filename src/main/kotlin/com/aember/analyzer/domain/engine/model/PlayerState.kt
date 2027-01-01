package com.aember.analyzer.domain.engine.model

import com.aember.analyzer.domain.engine.dsl.TurnTrigger
import com.aember.analyzer.domain.model.Deck
import com.aember.analyzer.domain.model.House

/**
 * Mutable game state for one player.
 */
data class PlayerState(
    val index: Int,
    val name: String,
    val deck: Deck,
    val library: MutableList<String> = mutableListOf(),
    val hand: MutableList<String> = mutableListOf(),
    val discard: MutableList<String> = mutableListOf(),
    val archives: MutableList<String> = mutableListOf(),
    val purged: MutableList<String> = mutableListOf(),
    val creatures: MutableList<InPlayCard> = mutableListOf(),
    val artifacts: MutableList<InPlayCard> = mutableListOf(),
    var keys: Int = 0,
    /** The colors of the forged keys, in the order forged. */
    val forgedColors: MutableList<KeyColor> = mutableListOf(),
    /** Livia the Elder: fight effects and reap effects are fight/reap effects for the rest of the turn. */
    var fightReapShared: Boolean = false,
    var amber: Int = 0,
    var chains: Int = 0,
    val statistics: MatchStatistics = MatchStatistics(),
    var activeHouse: House? = null,
    /** The house this player called on their most recent turn; everyone at the table saw it. */
    var lastChosenHouse: House? = null,
    /** Every house was denied or banned: this turn is played without an active house (keyteki `HousePhase`). */
    var noActiveHouse: Boolean = false,
    var canForgeSecondKey: Boolean = false,
    val cardNamesPlayedOrUsedThisRound: MutableMap<String, Int> = mutableMapOf(),
    val turnTriggerAmber: MutableMap<TurnTrigger, Int> = mutableMapOf(),
    var creaturesPlayedThisTurn: Int = 0,
    /** Creatures this player played on their most recent turn (Lifeweb reads the opponent's). */
    var creaturesPlayedPreviousTurn: Int = 0,
    val deniedHousesNextTurn: MutableSet<House> = mutableSetOf(),
    /** Control the Weak: this player must choose this house as their active house next turn (if able). */
    var forcedHouseNextTurn: House? = null,
    /** Imperial Road: the creature being played by it enters play stunned. */
    var nextCreatureEntersStunned: Boolean = false,
    /** Snag: this player must choose one of these houses as their active house next turn (if able); empty = none. */
    var forcedHousesNextTurn: Set<House> = emptySet(),
    /** One entry per "draw when you play another card" effect in play this turn; null = any house. */
    var drawOnCardPlayHouses: List<House?> = emptyList(),
    var forgedKeyThisTurn: Boolean = false,
    var forgedKeyLastTurn: Boolean = false,
    var skipsForgeNextTurn: Boolean = false,
    var keyCostNextTurnBonus: Int = 0,
    /** Lucky Dice: set when used, active during the opponent's next turn. */
    var damageShieldNextOpponentTurn: Boolean = false,
    var creaturesCannotBeDamaged: Boolean = false,
    var creaturesUsedThisTurn: Boolean = false,
    /** Waking Nightmare, per copy played: forging during this player's next turn costs +1 per Dis creature in play. */
    var keyCostPerDisCreatureNextTurn: Int = 0,
    /**
     * Derived by [com.aember.analyzer.domain.engine.ForgeRules.keyCost] on the first read after the engine
     * settled the state (EffectRegistry.recalculate, endMainPhase), so the AI's many per-decision reads and
     * the forge check do not each walk every card in play. Cleared by those points; never set anywhere else.
     */
    var keyCostModifierCache: Int? = null,
    var cannotFightNextTurn: Boolean = false,
    var cannotUseCardsNextTurn: Boolean = false,
    /** United Action: houses this player may play cards of for the rest of the turn. */
    var playsHousesInPlayThisTurn: Boolean = false,
    var deniedCardTypeNextTurn: com.aember.analyzer.domain.model.CardType? = null,
    /** Soft Landing: the next N creatures/artifacts this player plays enter play ready. */
    var nextPlaysEnterReady: Int = 0,
    /** Extra times each bonus icon of the next card played this turn resolves (Fission Bloom, Wild Bounty). */
    var nextPlayIconRepeats: Int = 0,
    /** Phase Shift: this player may play one card of a house other than this one this turn. */
    var mayPlayNonHouseThisTurn: House? = null,
    /** How many such plays are left (Phase Shift and Helper Bot stack). */
    var nonHousePlaysLeft: Int = 0,
    /** Com. Officer Kirby: plays of cards of certain types that are not of a house (each entry is used up once). */
    val typedNonHousePlays: MutableList<TypedNonHousePlay> = mutableListOf(),
    /** The Warchest: enemy creatures (from this player's view) destroyed in fights this turn. */
    var enemyCreaturesDestroyedInFightThisTurn: Int = 0,
    /** Treasure Map: no further plays this turn. */
    var cannotPlayCardsThisTurn: Boolean = false,
    /** Sigil of Brotherhood: this player may use creatures of this house for the remainder of the turn. */
    var mayUseHouseThisTurn: House? = null,
    /** Combat Pheromones: specific cards this player may use for the remainder of the turn. */
    val mayUseCardIdsThisTurn: MutableSet<String> = mutableSetOf(),
    /** Interdimensional Graft: when this player next forges a key, all remaining amber goes to this player index. */
    var nextForgeGivesAmberTo: Int? = null,
    /** Blypyp: the next creature of this house the player plays enters play ready. */
    var nextCreatureOfHouseEntersReady: House? = null,
    /** Dimension Door: amber the player gains from reaping is taken from the opponent instead. */
    var reapAmberStolenFromOpponent: Boolean = false,
    /** Follow the Leader: every friendly creature may fight for the remainder of the turn. */
    var allMayFightThisTurn: Boolean = false,
    /** Brothers in Battle: friendly creatures of this house may fight for the remainder of the turn. */
    var mayFightHouseThisTurn: House? = null,
    /** Horseman of War: every friendly creature is usable as the active house but can only fight. */
    var allCreaturesFightOnlyThisTurn: Boolean = false,
    /** Mass Abduction: card ids archived from the enemy board; leaving the archives returns them to their owner's hand. */
    val abductedCardIds: MutableList<String> = mutableListOf(),
    /** Derived by EffectRegistry.recalculate (e.g. The Vaultkeeper): amber cannot be stolen. */
    var amberCannotBeStolen: Boolean = false,
    /** Houses of cards this player discarded from hand this turn (Giant Sloth). */
    val discardedHousesThisTurn: MutableSet<House> = mutableSetOf(),
    /** Creatures that draw a card when they reap this turn (Spectral Tunneler). */
    val reapDrawCreatureIds: MutableSet<String> = mutableSetOf(),
    val cardsPlayedThisTurnByHouse: MutableMap<House, Int> = mutableMapOf()
) {

    /** Creatures this player controlled that were destroyed this turn (Foozle). */
    var creaturesDestroyedThisTurn: Int = 0
    /** Creatures this player used to fight this turn (Alaka). */
    var creaturesFoughtThisTurn: Int = 0
    /** A creature of this player reaped this turn (Bramble Lynx). */
    var reapedThisTurn: Boolean = false
    /** Amber was stolen by this player during their latest turn (Information Exchange). */
    var stoleAmberThisTurn: Boolean = false
    /** Seismo-Entangler: creatures of this house cannot reap during this player's next turn. */
    var cannotReapHouseNextTurn: House? = null
    /** Inky Gloom: this player cannot use creatures to reap during their next turn. */
    var cannotReapNextTurn: Boolean = false
    /** Ambassadors: off-house cards of a house that may still be played or used this turn. */
    val offHouseAllowance: MutableMap<House, Int> = mutableMapOf()
    /** Signal Fire: creatures of this house may fight (only) as though in the active house. */
    var fightOnlyHouseThisTurn: House? = null
    var artifactsUsableThisTurn: Boolean = false
    /** Hideaway Hole: this player's creatures are elusive until their next turn starts. */
    var creaturesElusiveUntilNextTurn: Boolean = false
    /** Shadow of Dis: this player's creatures have blank text boxes until the opponent's next turn starts. */
    var creaturesBlanked: Boolean = false


    fun cardsInPlay(): List<InPlayCard> = creatures + artifacts

    fun battleline(): List<InPlayCard> = creatures

    /** Total cards played this turn (all houses). */
    val cardsPlayedThisTurn: Int get() = cardsPlayedThisTurnByHouse.values.sum()

    fun hasWon(): Boolean = keys >= 3
}

/** "You may play a non-[notHouse] [types] card this turn" (Com. Officer Kirby). */
class TypedNonHousePlay(
    val notHouse: House,
    val types: Set<com.aember.analyzer.domain.model.CardType>,
    var left: Int = 1,
    /** keyteki `canPlayOrUseNonHouse` (CXO Taber): the same allowance may instead use a card in play. */
    val allowsUse: Boolean = false,
    /** Instance id of the card granting it, to grant it only once a turn. */
    val source: String? = null,
    /** "While ..." allowances only count while this holds (Captain Val Jericho in the center). */
    val live: () -> Boolean = { true }
) {
    fun allows(house: House, type: com.aember.analyzer.domain.model.CardType) =
        left > 0 && house != notHouse && type in types && live()

    fun allowsUseOf(house: House) = allowsUse && left > 0 && house != notHouse && live()
}

/**
 * Records the color of the key just forged. The forger may choose among the unforged ones; by default red goes first, or
 * last when only the opponent's deck holds The Red Baron, which gains elusive from it.
 */
fun GameState.forgeColor(player: PlayerState) {
    val unforged = KeyColor.entries.filter { it !in player.forgedColors }
    if (unforged.isEmpty()) return
    fun PlayerState.hasBaron() = deck.cards.any { it.cardId == "the-red-baron" }
    val redLast = opponent(player).hasBaron() && !player.hasBaron()
    val default = if (redLast) unforged.last() else unforged.first()
    player.forgedColors += keyColorChooser?.invoke(player, unforged)?.takeIf { it in unforged } ?: default
}
