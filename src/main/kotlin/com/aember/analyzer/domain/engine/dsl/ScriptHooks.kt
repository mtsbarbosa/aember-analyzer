package com.aember.analyzer.domain.engine.dsl

import com.aember.analyzer.domain.model.BonusIcon
import com.aember.analyzer.domain.engine.effects.SelfRestriction
import com.aember.analyzer.domain.engine.effects.StaticBehavior
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.House

/**
 * The [com.aember.analyzer.domain.engine.CardScript] hooks that are not triggered abilities, so a DSL card can
 * use them without a handwritten script. Unset hooks keep the script's default.
 */
class ScriptHooks {
    var forbidsForge: ((GameState, InPlayCard, PlayerState) -> Boolean)? = null
    var hostWouldBeDestroyed: ((EffectResolver, GameState, PlayerState, InPlayCard, InPlayCard) -> Boolean)? = null
    var hostDestroyed: ((EffectResolver, GameState, PlayerState, InPlayCard, InPlayCard) -> Unit)? = null
    var neighborDestroyed: ((EffectResolver, GameState, PlayerState, InPlayCard, InPlayCard) -> Unit)? = null
    var hostFight: ((EffectResolver, GameState, PlayerState, InPlayCard, InPlayCard) -> Unit)? = null
    var armorPrevented: ((EffectResolver, GameState, InPlayCard, Int) -> Unit)? = null
    var poisonWhenAttacking: ((GameState, InPlayCard) -> Boolean)? = null
    var grantsEntersReady: ((InPlayCard, PlayerState, CardType) -> Boolean)? = null
    var blocksOpponentBonusIcons = false
    var bonusIconReplacement: ((BonusIcon) -> BonusIcon?)? = null
    var takesCopiedBonusIcons = false
    var refillPenalty: ((GameState, InPlayCard) -> Int)? = null
    var fightDamage: ((Boolean, Int, GameState?, InPlayCard?) -> Int)? = null
    var playable: ((GameState, PlayerState) -> Boolean)? = null
    var onReadyStepEnd: ((EffectResolver, GameState, PlayerState, InPlayCard) -> Unit)? = null
    var grantsActions: ((GameState, InPlayCard, InPlayCard) -> List<Pair<String, Effect>>)? = null
    var interceptsForge: ((EffectResolver, GameState, InPlayCard, PlayerState) -> Boolean)? = null
    var refillBonusIf: ((GameState, InPlayCard) -> Int)? = null
    var selfWouldBeDestroyed: ((EffectResolver, GameState, PlayerState, InPlayCard) -> Boolean)? = null
    var entersReadyIf: ((GameState, PlayerState) -> Boolean)? = null
    var targetsEnemyCreatures = false
    var targetsAnyCreature = false
    var readiesEntering: ((InPlayCard, PlayerState, House) -> Boolean)? = null
    var returnsFromDiscardOnHouse: House? = null
    var blanksArtifacts = false
    var partialArchivePickup = false
    var tauntsNeighborsNeighbors = false
    var hostRestrictions: List<SelfRestriction> = emptyList()
    var immuneToDamageFrom: ((InPlayCard) -> Boolean)? = null
    var stealsInsteadOfDamage = false
    var copiesNeighborFightDamage = false
    var blocksDestroyedAbilities = false
    var grantedDestroyed: ((EffectResolver, GameState, InPlayCard, InPlayCard) -> Unit)? = null
    var forbidsPlaying: ((InPlayCard, String) -> Boolean)? = null
    var paysFromSupply = false
    var entersReady = false
    var capturesOpponentAmberGains = false
    var stealsBecomeCaptures = false
    var capturesOpponentReapGains = false
    var redirectsNeighborDamage = false
    var protectsNeighbors = false
    var invulnerableWhileFighting = false
    /** The card changes as it is put into play by an effect (Mimic Gel). */
    var onPutIntoPlay: ((EffectResolver, GameState, PlayerState, InPlayCard) -> Unit)? = null
    var playAbilitiesAddReap = false
    var purgesDestroyedCreatures = false
    var staticBehaviors: List<StaticBehavior> = emptyList()

    /** True when any hook is set, i.e. the card does something beyond its triggered abilities. */
    val any: Boolean
        get() = listOf(
            forbidsForge, hostWouldBeDestroyed, hostDestroyed, neighborDestroyed, hostFight, armorPrevented,
            poisonWhenAttacking, grantsEntersReady, refillPenalty, fightDamage, playable, entersReadyIf, refillBonusIf, selfWouldBeDestroyed, grantsActions, interceptsForge, onReadyStepEnd,
            bonusIconReplacement, immuneToDamageFrom, grantedDestroyed, forbidsPlaying, readiesEntering, returnsFromDiscardOnHouse
        ).any { it != null } || targetsEnemyCreatures || targetsAnyCreature || paysFromSupply || entersReady || capturesOpponentAmberGains || stealsBecomeCaptures ||
            capturesOpponentReapGains || invulnerableWhileFighting || playAbilitiesAddReap || onPutIntoPlay != null ||
            redirectsNeighborDamage || protectsNeighbors || purgesDestroyedCreatures || staticBehaviors.isNotEmpty() ||
            blocksOpponentBonusIcons || takesCopiedBonusIcons || hostRestrictions.isNotEmpty() || stealsInsteadOfDamage ||
            copiesNeighborFightDamage || blocksDestroyedAbilities ||
            blanksArtifacts || partialArchivePickup || tauntsNeighborsNeighbors
}
