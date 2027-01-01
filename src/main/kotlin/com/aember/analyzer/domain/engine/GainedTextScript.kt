package com.aember.analyzer.domain.engine

import com.aember.analyzer.domain.engine.events.GameEvent
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.CardType

/**
 * A creature that has gained other creatures' text boxes (Creed of Nurture): its own abilities and the gained ones.
 * An action ability whose id the creature already has is not offered twice (its own one wins).
 */
class GainedTextScript(private val own: CardScript, gained: List<CardScript>) : CardScript by own {
    private val all = listOf(own) + gained

    override fun onPlay(game: GameState, player: PlayerState, card: InPlayCard) = all.forEach { it.onPlay(game, player, card) }
    override fun onReap(game: GameState, player: PlayerState, card: InPlayCard) = all.forEach { it.onReap(game, player, card) }
    override fun onBeforeReap(game: GameState, player: PlayerState, card: InPlayCard) = all.forEach { it.onBeforeReap(game, player, card) }
    override fun onAfterReap(game: GameState, player: PlayerState, card: InPlayCard) = all.forEach { it.onAfterReap(game, player, card) }
    override fun onReapAlso(game: GameState, player: PlayerState, card: InPlayCard, play: Boolean, fight: Boolean) =
        all.forEach { it.onReapAlso(game, player, card, play, fight) }
    override fun onFight(game: GameState, player: PlayerState, card: InPlayCard, target: InPlayCard) =
        all.forEach { it.onFight(game, player, card, target) }
    override fun onBeforeFight(game: GameState, player: PlayerState, card: InPlayCard, target: InPlayCard) =
        all.forEach { it.onBeforeFight(game, player, card, target) }
    override fun onAfterFight(game: GameState, player: PlayerState, card: InPlayCard, target: InPlayCard) =
        all.forEach { it.onAfterFight(game, player, card, target) }
    override fun onFightAlso(game: GameState, player: PlayerState, card: InPlayCard, reap: Boolean, play: Boolean) =
        all.forEach { it.onFightAlso(game, player, card, reap, play) }
    override fun immuneToDamageFrom(source: InPlayCard) = all.any { it.immuneToDamageFrom(source) }
    override fun stealsInsteadOfDamage() = all.any { it.stealsInsteadOfDamage() }
    override fun copiesNeighborFightDamage() = all.any { it.copiesNeighborFightDamage() }
    override fun blocksDestroyedAbilities() = all.any { it.blocksDestroyedAbilities() }
    override fun grantedDestroyed(game: GameState, source: InPlayCard, creature: InPlayCard) =
        all.forEach { it.grantedDestroyed(game, source, creature) }
    override fun forbidsPlaying(source: InPlayCard, cardId: String) = all.any { it.forbidsPlaying(source, cardId) }
    override fun readiesEntering(source: InPlayCard, controller: PlayerState, house: com.aember.analyzer.domain.model.House) =
        all.any { it.readiesEntering(source, controller, house) }
    override fun blanksArtifacts() = all.any { it.blanksArtifacts() }
    override fun tauntsNeighborsNeighbors() = all.any { it.tauntsNeighborsNeighbors() }
    override fun onDestroyed(game: GameState, player: PlayerState, card: InPlayCard) = all.forEach { it.onDestroyed(game, player, card) }
    override fun onNeighborDestroyed(game: GameState, player: PlayerState, card: InPlayCard, neighbor: InPlayCard) =
        all.forEach { it.onNeighborDestroyed(game, player, card, neighbor) }
    override fun onEvent(game: GameState, player: PlayerState, card: InPlayCard, event: GameEvent) =
        all.forEach { it.onEvent(game, player, card, event) }
    override fun onReadyStepEnd(game: GameState, player: PlayerState, card: InPlayCard) =
        all.forEach { it.onReadyStepEnd(game, player, card) }
    override fun onArmorPrevented(game: GameState, card: InPlayCard, amount: Int) = all.forEach { it.onArmorPrevented(game, card, amount) }
    override fun selfWouldBeDestroyed(game: GameState, player: PlayerState, card: InPlayCard) =
        all.any { it.selfWouldBeDestroyed(game, player, card) }

    override fun staticEffects() = all.flatMap { it.staticEffects() }
    override fun staticBehaviors() = all.flatMap { it.staticBehaviors() }
    override fun useRestrictions() = all.flatMap { it.useRestrictions() }
    override fun selfRestrictions() = all.flatMap { it.selfRestrictions() }
    override fun subscriptionReactions(card: InPlayCard) = all.flatMap { it.subscriptionReactions(card) }

    override fun actionAbilities() = all.flatMap { it.actionAbilities() }.distinct()
    override fun resolveActionAbility(abilityId: String, game: GameState, player: PlayerState, card: InPlayCard) {
        all.firstOrNull { abilityId in it.actionAbilities() }?.resolveActionAbility(abilityId, game, player, card)
    }
    override fun grantedActions(game: GameState, source: InPlayCard, target: InPlayCard) =
        all.flatMap { it.grantedActions(game, source, target) }.distinct()
    override fun resolveGrantedAction(abilityId: String, game: GameState, player: PlayerState, source: InPlayCard, target: InPlayCard) {
        all.firstOrNull { abilityId in it.grantedActions(game, source, target) }
            ?.resolveGrantedAction(abilityId, game, player, source, target)
    }

    override fun modifyFightDamage(isAttacker: Boolean, baseDamage: Int, game: GameState?, fightTarget: InPlayCard?) =
        all.fold(baseDamage) { damage, script -> script.modifyFightDamage(isAttacker, damage, game, fightTarget) }
    override fun bansHouseChoice(card: InPlayCard) = all.firstNotNullOfOrNull { it.bansHouseChoice(card) }
    override fun redirectsNeighborDamage() = all.any { it.redirectsNeighborDamage() }
    override fun invulnerableWhileFighting() = all.any { it.invulnerableWhileFighting() }
    override fun playAbilitiesAddReap() = all.any { it.playAbilitiesAddReap() }
    override fun ignoresTauntAndElusiveWhenAttacking() = all.any { it.ignoresTauntAndElusiveWhenAttacking() }
    override fun drawRefillBonus() = all.sumOf { it.drawRefillBonus() }
    override fun drawRefillBonusFor(game: GameState, card: InPlayCard) = all.sumOf { it.drawRefillBonusFor(game, card) }
    override fun drawRefillOpponentPenalty() = all.sumOf { it.drawRefillOpponentPenalty() }
    override fun drawRefillOpponentPenalty(game: GameState, card: InPlayCard) = all.sumOf { it.drawRefillOpponentPenalty(game, card) }
    override fun interceptsForge(game: GameState, source: InPlayCard, payer: PlayerState) =
        all.any { it.interceptsForge(game, source, payer) }
    override fun forbidsForge(game: GameState, card: InPlayCard, payer: PlayerState) = all.any { it.forbidsForge(game, card, payer) }
    override fun capturesOpponentAmberGains() = all.any { it.capturesOpponentAmberGains() }
    override fun blocksOpponentBonusIcons() = all.any { it.blocksOpponentBonusIcons() }
    override fun replacesBonusIcon(icon: com.aember.analyzer.domain.model.BonusIcon) =
        all.firstNotNullOfOrNull { it.replacesBonusIcon(icon) }
    override fun takesCopiedBonusIcons() = all.any { it.takesCopiedBonusIcons() }
    override fun capturesOpponentReapGains() = all.any { it.capturesOpponentReapGains() }
    override fun stealsBecomeCaptures() = all.any { it.stealsBecomeCaptures() }
    override fun hasReapAbility() = all.any { it.hasReapAbility() }
    override fun hasPlayAbility() = all.any { it.hasPlayAbility() }
    override fun grantsReapAbility() = all.any { it.grantsReapAbility() }
    override fun protectsNeighbors() = all.any { it.protectsNeighbors() }
    override fun purgesDestroyedCreatures() = all.any { it.purgesDestroyedCreatures() }
    override fun paysFromSupply() = all.any { it.paysFromSupply() }
    override fun readiesFirstCreatureEachTurn() = all.any { it.readiesFirstCreatureEachTurn() }
    override fun grantsEntersReady(card: InPlayCard, controller: PlayerState, type: CardType) =
        all.any { it.grantsEntersReady(card, controller, type) }
    override fun poisonWhenAttacking(game: GameState, target: InPlayCard) = all.any { it.poisonWhenAttacking(game, target) }
}
