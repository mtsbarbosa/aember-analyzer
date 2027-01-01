package com.aember.analyzer.domain.engine.events

import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.House

/**
 * Typed game events used by the reaction system (Phase 2.2). Emitted by the
 * engine after the underlying state change resolves; dispatched by
 * [EventBus] to every card currently in play.
 */
sealed interface GameEvent

/** An action card was played and its play effect has not resolved yet (keyteki interrupt on `onCardPlayed`). */
data class ActionCardPlaying(val playerIndex: Int, val cardId: String) : GameEvent

data class CardPlayed(
    val playerIndex: Int,
    val cardId: String,
    val type: CardType,
    val house: House,
    /** The bonus icons on the copy played (Adaptoid). */
    val icons: Int = 0
) : GameEvent

/** [playerIndex] resolved one bonus icon; [damagedInstanceId] is the creature a damage icon hurt, if it did. */
data class BonusIconResolved(
    val playerIndex: Int,
    val icon: com.aember.analyzer.domain.model.BonusIcon,
    val damagedInstanceId: String? = null
) : GameEvent

/** An upgrade was attached to the creature [hostInstanceId] (Commander Dhrxgar). */
data class UpgradeAttached(val playerIndex: Int, val hostInstanceId: String) : GameEvent

data class CreatureEnteredPlay(
    val playerIndex: Int,
    val instanceId: String,
    val cardId: String,
    val house: House,
    /** False when the creature was put into play without being played. */
    val played: Boolean = true
) : GameEvent

data class CreatureReaped(
    val playerIndex: Int,
    val instanceId: String,
    val cardId: String
) : GameEvent

/**
 * A fight fully resolved, after the creatures that died in it were destroyed and the Fight abilities ran.
 * `defenderDestroyed` / `attackerDestroyed` flag creatures that lethal damage removed from play.
 */
data class FightResolved(
    val attackerInstanceId: String,
    val attackerCardId: String,
    val attackerController: Int,
    val defenderInstanceId: String,
    val defenderCardId: String,
    val defenderController: Int,
    val defenderDestroyed: Boolean,
    val attackerDestroyed: Boolean,
    val attackerOwner: Int = attackerController,
    val defenderOwner: Int = defenderController,
    /** The houses the defender belonged to when the fight started (all of them under Experimental Therapy). */
    val defenderHouses: Set<House> = emptySet()
) : GameEvent

/**
 * A creature was used to fight (keyteki `onUseCard` with a fight event), emitted after every fight that was carried out, including
 * one cut short because assault or hazardous destroyed a participant. [FightResolved] is not emitted for those.
 */
data class FightUsed(
    val attackerInstanceId: String,
    val attackerCardId: String,
    val attackerController: Int
) : GameEvent

/**
 * A creature was destroyed and removed from play. Emitted after removal;
 * the destroyed card itself no longer receives reactions.
 */
data class CreatureDestroyed(
    val instanceId: String,
    val cardId: String,
    val controllerIndex: Int,
    val ownerIndex: Int,
    val destroyedFighting: Boolean = false
) : GameEvent

/** A card left play (destroyed, returned to hand, purged, sacrificed). */
data class CardLeftPlay(
    val instanceId: String,
    val cardId: String,
    val ownerIndex: Int,
    val controllerIndex: Int
) : GameEvent

data class KeyForged(
    val playerIndex: Int,
    val cost: Int
) : GameEvent

/** A player used an artifact's Action/Omni ability (Veylan Analyst: gain 1A per use). */
data class ArtifactUsed(
    val playerIndex: Int,
    val instanceId: String,
    val cardId: String,
    val abilityId: String
) : GameEvent

/** [amount] amber was stolen from [victimIndex] by the other player. */
data class AmberStolen(val victimIndex: Int, val thiefIndex: Int, val amount: Int) : GameEvent

data class TurnStarted(
    val playerIndex: Int
) : GameEvent

/** A creature was used (reap, fight, action or removing a stun). */
data class CreatureUsed(
    val playerIndex: Int,
    val instanceId: String,
    val cardId: String,
    val fought: Boolean
) : GameEvent

data class TurnEnded(
    val playerIndex: Int
) : GameEvent

data class HouseChosen(
    val playerIndex: Int,
    val house: House
) : GameEvent

data class CardDiscarded(
    val playerIndex: Int,
    val cardId: String,
    val house: House
) : GameEvent

/**
 * A fight is about to resolve (Evasion Sigil: discard the top card of the
 * attacker's controller's deck and possibly cancel the fight).
 */
/** An attacker's assault damage destroyed the defender (Sköll). */
data class AssaultKill(
    val attackerInstanceId: String,
    val attackerController: Int,
    val victimInstanceId: String,
    val victimCardId: String
) : GameEvent

data class FightDeclared(
    val attackerInstanceId: String,
    val attackerCardId: String,
    val defenderInstanceId: String,
    val defenderCardId: String,
    val attackerController: Int
) : GameEvent
