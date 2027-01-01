package com.aember.analyzer.domain.engine.dsl

import com.aember.analyzer.domain.engine.CardScript
import com.aember.analyzer.domain.engine.effects.SelfRestriction
import com.aember.analyzer.domain.engine.effects.StaticEffect
import com.aember.analyzer.domain.engine.effects.UseRestriction
import com.aember.analyzer.domain.engine.events.GameEvent
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState

import com.aember.analyzer.domain.engine.fidelity.CardFidelity

class DslCardScript(
    internal val definition: CardDefinition,
    private val resolver: EffectResolver
) : CardScript {

    override fun fidelity(): CardFidelity = definition.fidelity

    override fun upgradeMode(): CardScript? = definition.upgradeMode?.let { DslCardScript(it, resolver) }

    override fun staticEffects(): List<StaticEffect> = definition.staticEffects

    override fun cardEntersStunned(): Boolean = definition.entersPlayStunned

    override fun ignoresTauntAndElusiveWhenAttacking(): Boolean = definition.ignoresTauntElusive

    override fun drawRefillBonus(): Int = definition.drawRefillBonusAmount

    override fun onReadyStepEnd(game: GameState, player: PlayerState, card: InPlayCard) {
        hooks.onReadyStepEnd?.invoke(resolver, game, player, card)
    }

    override fun grantedActions(game: GameState, source: InPlayCard, target: InPlayCard): List<String> =
        hooks.grantsActions?.invoke(game, source, target)?.map { it.first } ?: emptyList()

    override fun resolveGrantedAction(abilityId: String, game: GameState, player: PlayerState, source: InPlayCard, target: InPlayCard) {
        val effect = hooks.grantsActions?.invoke(game, source, target)?.find { it.first == abilityId }?.second ?: return
        resolver.resolve(game, player, target, effect)
    }

    override fun interceptsForge(game: GameState, source: InPlayCard, payer: PlayerState): Boolean =
        hooks.interceptsForge?.invoke(resolver, game, source, payer) ?: false

    override fun drawRefillBonusFor(game: GameState, card: InPlayCard): Int =
        definition.drawRefillBonusAmount + (hooks.refillBonusIf?.invoke(game, card) ?: 0)

    override fun selfWouldBeDestroyed(game: GameState, player: PlayerState, card: InPlayCard): Boolean =
        hooks.selfWouldBeDestroyed?.invoke(resolver, game, player, card) ?: false

    override fun drawRefillOpponentPenalty(): Int = definition.opponentRefillPenaltyAmount

    override fun useRestrictions(): List<UseRestriction> = definition.useRestrictions

    override fun selfRestrictions(): List<SelfRestriction> = definition.selfRestrictions

    override fun onEvent(game: GameState, player: PlayerState, card: InPlayCard, event: GameEvent) {
        definition.reactions
            .filter { !it.subscription && it.matches(game, player, card, event) }
            .forEach { reaction ->
                game.log("${card.cardId} reacts: ${reaction.notes.ifEmpty { event::class.simpleName }}")
                resolver.resolve(game, player, card, reaction.effect)
            }
    }

    override fun subscriptionReactions(card: InPlayCard): List<Reaction> =
        definition.reactions.filter { it.subscription }

    override fun hasReapAbility(): Boolean =
        definition.reapEffect != NoEffect || definition.beforeReapEffect != NoEffect || definition.afterReapEffect != NoEffect

    override fun hasPlayAbility(): Boolean = definition.playEffect != NoEffect

    override fun grantsReapAbility(): Boolean = definition.grantsReap

    override fun onPlay(game: GameState, player: PlayerState, card: InPlayCard) {
        if (definition.playEffect != NoEffect) {
            game.log("${card.cardId} effect resolves")
            resolver.resolve(game, player, card, definition.playEffect)
        }
    }

    override fun onReap(game: GameState, player: PlayerState, card: InPlayCard) {
        if (definition.reapEffect != NoEffect) {
            resolver.resolve(game, player, card, definition.reapEffect)
        }
    }

    override fun onFight(game: GameState, player: PlayerState, card: InPlayCard, target: InPlayCard) {
        if (definition.fightEffect != NoEffect) {
            resolver.resolve(game, player, card, definition.fightEffect)
        }
    }

    override fun playAbilitiesAddReap(): Boolean = hooks.playAbilitiesAddReap

    override fun onPutIntoPlay(game: GameState, player: PlayerState, card: InPlayCard) {
        hooks.onPutIntoPlay?.invoke(resolver, game, player, card)
    }

    // "Play/Reap:" is one ability, written here as the same effect under each trigger: it must not resolve twice.
    override fun onReapAlso(game: GameState, player: PlayerState, card: InPlayCard, play: Boolean, fight: Boolean) {
        val extra = listOfNotNull(definition.playEffect.takeIf { play }, definition.fightEffect.takeIf { fight })
        resolveAlso(game, player, card, extra, definition.reapEffect)
    }

    override fun onFightAlso(game: GameState, player: PlayerState, card: InPlayCard, reap: Boolean, play: Boolean) {
        val extra = listOfNotNull(definition.reapEffect.takeIf { reap }, definition.playEffect.takeIf { play })
        resolveAlso(game, player, card, extra, definition.fightEffect)
    }

    private fun resolveAlso(game: GameState, player: PlayerState, card: InPlayCard, extra: List<Effect>, printed: Effect) {
        extra.distinct().filter { it != NoEffect && it != printed }.forEach { resolver.resolve(game, player, card, it) }
    }

    override fun onBeforeFight(game: GameState, player: PlayerState, card: InPlayCard, target: InPlayCard) {
        if (definition.beforeFightEffect != NoEffect) {
            resolver.resolve(game, player, card, definition.beforeFightEffect)
        }
    }

    override fun onAfterFight(game: GameState, player: PlayerState, card: InPlayCard, target: InPlayCard) {
        if (definition.afterFightEffect != NoEffect) {
            resolver.resolve(game, player, card, definition.afterFightEffect)
        }
    }

    override fun onBeforeReap(game: GameState, player: PlayerState, card: InPlayCard) {
        if (definition.beforeReapEffect != NoEffect) {
            resolver.resolve(game, player, card, definition.beforeReapEffect)
        }
    }

    override fun onAfterReap(game: GameState, player: PlayerState, card: InPlayCard) {
        if (definition.afterReapEffect != NoEffect) {
            resolver.resolve(game, player, card, definition.afterReapEffect)
        }
    }

    override fun onDestroyed(game: GameState, player: PlayerState, card: InPlayCard) {
        if (definition.destroyedEffect != NoEffect) {
            resolver.resolve(game, player, card, definition.destroyedEffect)
        }
    }

    private val hooks get() = definition.hooks

    override fun forbidsForge(game: GameState, card: InPlayCard, payer: PlayerState): Boolean =
        hooks.forbidsForge?.invoke(game, card, payer) ?: false

    override fun onHostWouldBeDestroyed(game: GameState, player: PlayerState, upgrade: InPlayCard, host: InPlayCard): Boolean =
        hooks.hostWouldBeDestroyed?.invoke(resolver, game, player, upgrade, host) ?: false

    override fun onHostDestroyed(game: GameState, player: PlayerState, upgrade: InPlayCard, host: InPlayCard) {
        hooks.hostDestroyed?.invoke(resolver, game, player, upgrade, host)
    }

    override fun onNeighborDestroyed(game: GameState, player: PlayerState, card: InPlayCard, neighbor: InPlayCard) {
        hooks.neighborDestroyed?.invoke(resolver, game, player, card, neighbor)
    }

    override fun onHostFight(game: GameState, player: PlayerState, upgrade: InPlayCard, host: InPlayCard) {
        hooks.hostFight?.invoke(resolver, game, player, upgrade, host)
    }

    override fun onArmorPrevented(game: GameState, card: InPlayCard, amount: Int) {
        hooks.armorPrevented?.invoke(resolver, game, card, amount)
    }

    override fun poisonWhenAttacking(game: GameState, target: InPlayCard): Boolean =
        hooks.poisonWhenAttacking?.invoke(game, target) ?: false

    override fun grantsEntersReady(card: InPlayCard, controller: PlayerState, type: com.aember.analyzer.domain.model.CardType): Boolean =
        hooks.grantsEntersReady?.invoke(card, controller, type) ?: false

    override fun drawRefillOpponentPenalty(game: GameState, card: InPlayCard): Int =
        hooks.refillPenalty?.invoke(game, card) ?: drawRefillOpponentPenalty()

    override fun modifyFightDamage(isAttacker: Boolean, baseDamage: Int, game: GameState?, fightTarget: InPlayCard?): Int =
        hooks.fightDamage?.invoke(isAttacker, baseDamage, game, fightTarget) ?: baseDamage

    override fun targetsEnemyCreatures(): Boolean = hooks.targetsEnemyCreatures

    override fun targetsAnyCreature(): Boolean = hooks.targetsAnyCreature

    override fun hostRestrictions() = hooks.hostRestrictions
    override fun readiesEntering(source: InPlayCard, controller: PlayerState, house: com.aember.analyzer.domain.model.House): Boolean =
        hooks.readiesEntering?.invoke(source, controller, house) ?: false
    override fun returnsFromDiscardOnHouse() = hooks.returnsFromDiscardOnHouse
    override fun blanksArtifacts(): Boolean = hooks.blanksArtifacts
    override fun allowsPartialArchivePickup(): Boolean = hooks.partialArchivePickup

    override fun tauntsNeighborsNeighbors(): Boolean = hooks.tauntsNeighborsNeighbors
    override fun immuneToDamageFrom(source: InPlayCard): Boolean = hooks.immuneToDamageFrom?.invoke(source) ?: false
    override fun stealsInsteadOfDamage(): Boolean = hooks.stealsInsteadOfDamage
    override fun copiesNeighborFightDamage(): Boolean = hooks.copiesNeighborFightDamage
    override fun blocksDestroyedAbilities(): Boolean = hooks.blocksDestroyedAbilities
    override fun grantedDestroyed(game: GameState, source: InPlayCard, creature: InPlayCard) {
        hooks.grantedDestroyed?.invoke(resolver, game, source, creature)
    }
    override fun forbidsPlaying(source: InPlayCard, cardId: String): Boolean = hooks.forbidsPlaying?.invoke(source, cardId) ?: false

    override fun paysFromSupply(): Boolean = hooks.paysFromSupply

    override fun cardEntersReady(): Boolean = hooks.entersReady

    override fun entersReadyNow(game: GameState, player: PlayerState): Boolean =
        hooks.entersReady || hooks.entersReadyIf?.invoke(game, player) == true

    override fun capturesOpponentAmberGains(): Boolean = hooks.capturesOpponentAmberGains
    override fun blocksOpponentBonusIcons(): Boolean = hooks.blocksOpponentBonusIcons
    override fun replacesBonusIcon(icon: com.aember.analyzer.domain.model.BonusIcon) = hooks.bonusIconReplacement?.invoke(icon)
    override fun takesCopiedBonusIcons(): Boolean = hooks.takesCopiedBonusIcons

    override fun stealsBecomeCaptures(): Boolean = hooks.stealsBecomeCaptures

    override fun capturesOpponentReapGains(): Boolean = hooks.capturesOpponentReapGains

    override fun redirectsNeighborDamage(): Boolean = hooks.redirectsNeighborDamage

    override fun invulnerableWhileFighting(): Boolean = hooks.invulnerableWhileFighting

    override fun protectsNeighbors(): Boolean = hooks.protectsNeighbors

    override fun purgesDestroyedCreatures(): Boolean = hooks.purgesDestroyedCreatures

    override fun staticBehaviors(): List<com.aember.analyzer.domain.engine.effects.StaticBehavior> = hooks.staticBehaviors

    override fun playable(game: GameState, player: PlayerState): Boolean {
        if (hooks.playable?.invoke(game, player) == false) return false
        val condition = definition.playCondition ?: return true
        return resolver.evaluateCondition(game, player, condition)
    }

    override fun actionAbilities(): List<String> {
        return definition.actionAbilities.map { it.first } +
            if (definition.omniEffect != NoEffect) listOf("Omni") else emptyList()
    }

    override fun resolveActionAbility(abilityId: String, game: GameState, player: PlayerState, card: InPlayCard) {
        if (abilityId == "Omni" && definition.omniEffect != NoEffect) {
            resolver.resolve(game, player, card, definition.omniEffect)
            return
        }
        val effect = definition.actionAbilities.find { it.first == abilityId }?.second ?: return
        resolver.resolve(game, player, card, effect)
    }
}
