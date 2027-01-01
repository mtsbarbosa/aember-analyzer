package com.aember.analyzer.domain.engine.effects

import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.Keyword
import com.aember.analyzer.domain.model.House

/**
 * Kinds of persistent static effects a card in play can project.
 */
enum class StaticEffectKind {
    MODIFY_POWER,
    MODIFY_ARMOR,
    ADD_KEYWORD,
    KEY_COST_MODIFIER
}

/** CardScript-level static behaviors consulted by the engine while the card is in play. */
sealed interface StaticBehavior

/** Narp: the neighbors of this creature cannot reap. */
/** Upgrade: "If you control this creature, it belongs to house [house]" (Academy Training). */
data class HostBelongsToHouse(val house: House) : StaticBehavior

object NeighborsCannotReap : StaticBehavior

/** The-sting: its controller skips their forge step entirely. */
object SkipOwnForgeStep : StaticBehavior

/** The-sting: the opponent's forge amber goes to this card's controller instead of the supply. */
object RedirectOpponentForgeAmber : StaticBehavior

/** Pocket Universe / Safe Place: amber captured on this card may be spent when forging keys. */
object SpendCapturedAmberOnKeys : StaticBehavior

/** Senator Shrix: amber on this creature may be spent as if it were in its controller's pool. */
object SpendOwnAmberOnKeys : StaticBehavior

/** Senator Bracchus: amber on each friendly creature may be spent as if it were in the pool. */
object SpendFriendlyCreatureAmberOnKeys : StaticBehavior

/** Praefectus Ludo: when another friendly creature is destroyed, the amber on it goes to the supply, not the opponent. */
object AmberToSupplyOnFriendlyDestroyed : StaticBehavior

/** Imperial Scutum: when the host is destroyed, the amber on it goes to the supply. */
object AmberToSupplyOnHostDestroyed : StaticBehavior

/** Odoac the Patrician: while this creature has amber on it, its controller's amber cannot be stolen. */
object NoStealWhileHoldingAmber : StaticBehavior

/** The Callipygian Ideal: amber on the creature this upgrade is attached to may be spent. */
object SpendHostAmberOnKeys : StaticBehavior

/** Mole: the opponent of the host's controller may spend the amber on the creature this upgrade is attached to. */
object OpponentMaySpendHostAmber : StaticBehavior

/**
 * Which creatures a card-targeted static effect applies to.
 */
sealed interface CreatureScope

object SelfScope : CreatureScope
object NeighborsOfSelfScope : CreatureScope
object FriendlyCreaturesScope : CreatureScope
data class OtherFriendlyCreaturesScope(val house: House? = null, val trait: String? = null) : CreatureScope
object EnemyCreaturesScope : CreatureScope
object AllCreaturesScope : CreatureScope
object FriendlyFlankCreaturesScope : CreatureScope
data class FriendlyOfHouseScope(val house: House) : CreatureScope
data class EnemyOfHouseScope(val house: House) : CreatureScope
data class FriendlyWithTraitScope(val trait: String) : CreatureScope

/** For upgrades: the creature this upgrade is attached to. */
object HostCreatureScope : CreatureScope

/** Creatures to the right / left of the source in its controller's battleline (Panpaca). */
object RightOfSelfScope : CreatureScope
object LeftOfSelfScope : CreatureScope

/** The creature an upgrade is attached to and each of its neighbors (Cloaking Dongle). */
object HostAndNeighborsScope : CreatureScope

/** Every other creature with the trait, both sides (Ixxyxli Fixfinger). */
data class AllOtherWithTraitScope(val trait: String) : CreatureScope

/**
 * Who pays the modified key cost.
 */
enum class PayerScope {
    CONTROLLER,

    /** The opponent of the card's controller; for an upgrade, of the host's controller (text granted to the host). */
    OPPONENT_OF_CONTROLLER,

    /** The opponent of the player who played an upgrade, whoever controls the host (the upgrade's own text). */
    OPPONENT_OF_OWNER,
    ANY
}

/**
 * A single persistent static effect projected by a card in play.
 * The registry evaluates these on every state change (see [EffectRegistry]).
 */
data class StaticEffect(
    val kind: StaticEffectKind,
    val scope: CreatureScope? = null,
    val keyword: Keyword? = null,
    val amount: Int = 0,
    /** Optional dynamic amount (e.g. "+1 power for each amber on it"). */
    val dynamicAmount: ((GameState, InPlayCard) -> Int)? = null,
    /** Amount that depends on the creature it is applied to ("+2 power for each A on it"): game, source, target. */
    val perTarget: ((GameState, InPlayCard, InPlayCard) -> Int)? = null,
    val payer: PayerScope = PayerScope.CONTROLLER,
    /** Require the source (or its host) to be on a flank of its controller's battleline. */
    val requireFlank: Boolean = false,
    val onlyIf: ((GameState, InPlayCard) -> Boolean)? = null
)

/**
 * DSL builder for static effects, used from `persistent { ... }` card definitions.
 */
class StaticEffectsBuilder {
    val effects = mutableListOf<StaticEffect>()

    fun modifyPower(amount: Int, scope: CreatureScope, requireFlank: Boolean = false) {
        effects += StaticEffect(StaticEffectKind.MODIFY_POWER, scope = scope, amount = amount, requireFlank = requireFlank)
    }

    fun modifyPower(scope: CreatureScope, dynamic: (GameState, InPlayCard) -> Int) {
        effects += StaticEffect(StaticEffectKind.MODIFY_POWER, scope = scope, dynamicAmount = dynamic)
    }

    fun modifyPowerPerTarget(scope: CreatureScope, perTarget: (GameState, InPlayCard, InPlayCard) -> Int) {
        effects += StaticEffect(StaticEffectKind.MODIFY_POWER, scope = scope, perTarget = perTarget)
    }

    fun modifyArmor(amount: Int, scope: CreatureScope, requireFlank: Boolean = false) {
        effects += StaticEffect(StaticEffectKind.MODIFY_ARMOR, scope = scope, amount = amount, requireFlank = requireFlank)
    }

    fun modifyArmor(scope: CreatureScope, dynamic: (GameState, InPlayCard) -> Int) {
        effects += StaticEffect(StaticEffectKind.MODIFY_ARMOR, scope = scope, dynamicAmount = dynamic)
    }

    fun addKeyword(keyword: Keyword, value: Int = 1, scope: CreatureScope) {
        effects += StaticEffect(StaticEffectKind.ADD_KEYWORD, scope = scope, keyword = keyword, amount = value)
    }

    /** A modifier with a condition on the source ("while Gub is not on a flank"). */
    fun conditional(effect: StaticEffect, onlyIf: (GameState, InPlayCard) -> Boolean) {
        effects += effect.copy(onlyIf = onlyIf)
    }

    fun modifyKeyCost(amount: Int, payer: PayerScope, requireFlank: Boolean = false) {
        effects += StaticEffect(
            StaticEffectKind.KEY_COST_MODIFIER,
            amount = amount,
            payer = payer,
            requireFlank = requireFlank
        )
    }

    /** Key-cost modifier whose amount is computed per state (e.g. Iron Obelisk). */
    fun modifyKeyCostDynamic(
        payer: PayerScope,
        dynamic: (GameState, InPlayCard) -> Int
    ) {
        effects += StaticEffect(
            StaticEffectKind.KEY_COST_MODIFIER,
            payer = payer,
            dynamicAmount = dynamic
        )
    }
}
