package com.aember.analyzer.domain.engine.effects

import com.aember.analyzer.domain.engine.CardLibrary
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState

/**
 * Collects and evaluates the persistent static effects of every card in play.
 *
 * The registry is stateless: it recomputes derived stats from scratch on every
 * [recalculate] call (which runs after each action, inside the engine's state
 * check). `InPlayCard` keeps its printed values in `basePower` / `baseArmor` /
 * `baseKeywords`; `power` / `armor` / `keywords` hold the effective values
 * while the effect is active.
 */
object EffectRegistry {

    /** All cards that can project static effects: creatures, artifacts and upgrades. */
    private fun sources(game: GameState): List<InPlayCard> {
        // Built directly: this is asked for after every action and by every key-cost check.
        val cards = ArrayList<InPlayCard>(16)
        for (player in game.players) {
            cards.addAll(player.creatures)
            cards.addAll(player.artifacts)
            for (creature in player.creatures) if (creature.upgrades.isNotEmpty()) cards.addAll(creature.upgrades)
        }
        return cards
    }

    fun recalculate(library: CardLibrary, game: GameState) {
        // Invalidate the key-cost cache before recomputing: a throw or an early return below must
        // not leave a stale value behind, and the fixpoint loop runs this repeatedly.
        game.players.forEach { it.keyCostModifierCache = null }
        game.players.forEach { p -> p.creatures.forEach { it.blanked = p.creaturesBlanked } }
        val artifactsBlank = game.players.any { p -> p.creatures.any { library.scriptOf(it).blanksArtifacts() } }
        game.players.forEach { p -> p.artifacts.forEach { it.blanked = artifactsBlank } }
        val projected = ArrayList<Pair<InPlayCard, StaticEffect>>(0)
        for (source in sources(game)) {
            for (effect in library.scriptOf(source).staticEffects()) {
                if (effect.requireFlank && !isFlank(game, source)) continue
                if (effect.onlyIf?.invoke(game, source) == false) continue
                projected.add(source to effect)
            }
        }

        game.players.forEach { it.amberCannotBeStolen = cannotBeStolenFrom(library, it) }
        // Upgrades that change the host's house while its owner controls the upgrade's host.
        game.players.forEach { player ->
            player.creatures.forEach { creature ->
                val controlled = creature.houseWhileControlled?.takeIf { creature.controllerIndex == creature.houseControllerIndex }
                if (controlled != null) {
                    creature.house = controlled
                    creature.counters["controlHouse"] = 1
                } else if (creature.counters.remove("controlHouse") != null) {
                    creature.house = creature.baseHouse
                }
                val house = creature.upgrades.firstNotNullOfOrNull { up ->
                    library.scriptOf(up).staticBehaviors().filterIsInstance<HostBelongsToHouse>().firstOrNull()
                        ?.takeIf { up.ownerIndex == creature.controllerIndex }?.house
                }
                if (house != null) {
                    creature.house = house
                    creature.counters["upgradeHouse"] = 1
                } else if (creature.counters.remove("upgradeHouse") != null) {
                    creature.house = creature.baseHouse
                }
            }
        }
        game.players.forEach { player ->
            player.creatures.forEach { creature ->
                applyTo(game, projected, creature)
                creature.upgrades.forEach { applyTo(game, projected, it) }
            }
        }
    }

    private fun applyTo(
        game: GameState,
        projected: List<Pair<InPlayCard, StaticEffect>>,
        target: InPlayCard
    ) {
        var power = target.basePower
        var armor = target.baseArmor + target.armorBonusThisTurn
        // Nothing projects onto anything and nothing changed this turn: the printed values, without copying them.
        target.timedGrants.forEach { if (it.trait !in target.traits) target.traits = target.traits + it.trait }
        if (projected.isEmpty() && !target.blanked && !game.creaturesReducedThisTurn && target.grantedKeywordsThisTurn.isEmpty() &&
            target.timedGrants.isEmpty() &&
            target.removedKeywordsThisTurn.isEmpty() && !game.player(target.controllerIndex).creaturesElusiveUntilNextTurn
        ) {
            target.power = power
            target.armor = armor
            target.keywords = target.baseKeywords
            return
        }
        val keywords = if (target.blanked) mutableMapOf() else target.baseKeywords.toMutableMap()
        // Turn-scoped keyword grants/removals (Scout's skirmish, Sniffer's elusive loss).
        target.grantedKeywordsThisTurn.forEach { (kw, amount) ->
            keywords[kw] = maxOf(keywords[kw] ?: 0, amount)
        }
        target.timedGrants.forEach { keywords[it.keyword] = maxOf(keywords[it.keyword] ?: 0, it.value) }
        if (game.player(target.controllerIndex).creaturesElusiveUntilNextTurn && !target.blanked && target.type == com.aember.analyzer.domain.model.CardType.CREATURE) {
            keywords.putIfAbsent("elusive", 1)
        }
        projected.forEach { (source, effect) ->
            if (effect.scope == null) return@forEach
            if (!matchesTarget(game, source, effect.scope, target)) return@forEach
            val amount = effect.perTarget?.invoke(game, source, target)
                ?: effect.dynamicAmount?.invoke(game, source) ?: effect.amount
            when (effect.kind) {
                StaticEffectKind.MODIFY_POWER -> power += amount
                StaticEffectKind.MODIFY_ARMOR -> armor += amount
                StaticEffectKind.ADD_KEYWORD -> {
                    val kw = effect.keyword!!
                    val name = kw.name.lowercase()
                    // a per-target amount of 0 grants nothing (Boss Zarek)
                    if (amount > 0) keywords[name] = maxOf(keywords[name] ?: 0, amount)
                }
                StaticEffectKind.KEY_COST_MODIFIER -> Unit
            }
        }
        target.removedKeywordsThisTurn.forEach { kw -> keywords.remove(kw) }
        val reduced = game.creaturesReducedThisTurn && target.type == com.aember.analyzer.domain.model.CardType.CREATURE
        target.power = if (reduced) 1 else power
        target.armor = if (reduced) 0 else armor
        target.keywords = keywords
    }

    /**
     * All use restrictions currently projected by cards in play, paired with
     * their source card (for controller checks).
     */
    fun collectUseRestrictions(
        library: CardLibrary,
        game: GameState
    ): List<Pair<InPlayCard, UseRestriction>> {
        return sources(game).flatMap { source ->
            library.scriptOf(source).useRestrictions().map { source to it }
        }
    }

    /** True when `owner` (the prospective victim) has a no-steal restriction in play. */
    fun cannotBeStolenFrom(library: CardLibrary, owner: PlayerState): Boolean {
        fun forbids(card: InPlayCard) = library.scriptOf(card).useRestrictions().any {
            it == UseRestriction.NoSteal || it is UseRestriction.NoStealWhileAmberAtLeast && owner.amber >= it.amount
        }
        return owner.creatures.any(::forbids) || owner.artifacts.any(::forbids) ||
            owner.creatures.any { creature -> creature.upgrades.any(::forbids) } ||
            owner.creatures.any { it.capturedAmber > 0 && NoStealWhileHoldingAmber in library.scriptOf(it).staticBehaviors() }
    }

    /** True when the amber on [creature] goes to the common supply as it is destroyed (Praefectus Ludo, Imperial Scutum). */
    fun amberGoesToSupplyOnDestroy(library: CardLibrary, game: GameState, creature: InPlayCard): Boolean {
        if (creature.capturedAmber <= 0) return false
        if (creature.upgrades.any { AmberToSupplyOnHostDestroyed in library.scriptOf(it).staticBehaviors() }) return true
        return game.player(creature.controllerIndex).creatures.any {
            it !== creature && AmberToSupplyOnFriendlyDestroyed in library.scriptOf(it).staticBehaviors()
        }
    }

    fun skipsForgeStep(library: CardLibrary, game: GameState, player: PlayerState): Boolean =
        sources(game).any { source ->
            source.controllerIndex == player.index &&
                library.scriptOf(source).staticBehaviors().contains(SkipOwnForgeStep)
        }

    /** The player that receives the opponent's forge amber (The Sting), or null. */
    fun forgeAmberRedirectTarget(library: CardLibrary, game: GameState, forgingPlayer: PlayerState): PlayerState? =
        sources(game).firstOrNull { source ->
            source.controllerIndex != forgingPlayer.index &&
                library.scriptOf(source).staticBehaviors().contains(RedirectOpponentForgeAmber)
        }?.let { game.player(it.controllerIndex) }

    /**
     * Amber on `player`'s own cards spendable when forging keys (Pocket Universe,
     * Safe Place), paired with the card holding it.
     */
    fun keyForgeAmberOnCards(library: CardLibrary, game: GameState, player: PlayerState): List<Pair<InPlayCard, Int>> {
        val spendable = linkedMapOf<String, InPlayCard>()
        sources(game).forEach { source ->
            val behaviors = library.scriptOf(source).staticBehaviors()
            if (behaviors.isEmpty()) return@forEach
            if (source.controllerIndex == player.index &&
                (SpendCapturedAmberOnKeys in behaviors || SpendOwnAmberOnKeys in behaviors) && source.capturedAmber > 0
            ) spendable[source.instanceId] = source
            if (source.controllerIndex == player.index && SpendFriendlyCreatureAmberOnKeys in behaviors) {
                player.creatures.filter { it.capturedAmber > 0 }.forEach { spendable[it.instanceId] = it }
            }
            if (OpponentMaySpendHostAmber in behaviors) {
                game.players.filter { it.index != player.index }.flatMap { it.creatures }
                    .find { it.instanceId == source.hostId }?.takeIf { it.capturedAmber > 0 }
                    ?.let { spendable[it.instanceId] = it }
            }
            if (SpendHostAmberOnKeys in behaviors) {
                player.creatures.find { it.instanceId == source.hostId }?.takeIf { it.capturedAmber > 0 }
                    ?.let { spendable[it.instanceId] = it }
            }
        }
        return spendable.values.map { it to it.capturedAmber }
    }

    /** Houses the opponent bans for `player`'s house choice (Restringuntus). */
    fun bannedHouseChoices(library: CardLibrary, game: GameState, player: PlayerState): Set<com.aember.analyzer.domain.model.House> =
        sources(game).filter { it.controllerIndex != player.index }
            .mapNotNull { library.scriptOf(it).bansHouseChoice(it) }
            .toSet()

    /**
     * Sum of active key-cost modifiers for `payer` (the player trying to forge).
     */
    fun keyCostModifier(library: CardLibrary, game: GameState, payer: PlayerState): Int {
        var modifier = -game.keyDiscount
        for (source in sources(game)) {
            for (effect in library.scriptOf(source).staticEffects()) {
                if (effect.kind != StaticEffectKind.KEY_COST_MODIFIER || effect.onlyIf?.invoke(game, source) == false) continue
                if (effect.requireFlank && !isFlank(game, source)) continue
                // "Your opponent" on an upgrade refers to the host creature's
                // controller (the card text is granted to the host).
                val effectiveController = (selfOf(game, source) ?: source).controllerIndex
                val applies = when (effect.payer) {
                    PayerScope.CONTROLLER -> effectiveController == payer.index
                    PayerScope.OPPONENT_OF_CONTROLLER -> effectiveController != payer.index
                    PayerScope.OPPONENT_OF_OWNER -> source.controllerIndex != payer.index
                    PayerScope.ANY -> true
                }
                if (applies) modifier += effect.dynamicAmount?.invoke(game, source) ?: effect.amount
            }
        }
        return modifier
    }

    private fun matchesTarget(
        game: GameState,
        source: InPlayCard,
        scope: CreatureScope,
        target: InPlayCard
    ): Boolean {
        val self = selfOf(game, source) ?: return false
        val friendly = target.controllerIndex == source.controllerIndex
        return when (scope) {
            is SelfScope -> target.instanceId == self.instanceId
            is NeighborsOfSelfScope -> {
                val neighbors = neighborsOf(game, self)
                neighbors.any { it.instanceId == target.instanceId }
            }
            is FriendlyCreaturesScope -> friendly
            is OtherFriendlyCreaturesScope -> friendly && target.instanceId != self.instanceId &&
                (scope.house == null || target.house == scope.house) &&
                (scope.trait == null || target.traits.contains(scope.trait))
            is EnemyCreaturesScope -> !friendly
            is AllCreaturesScope -> true
            is FriendlyFlankCreaturesScope -> friendly && isFlank(game, target)
            is FriendlyOfHouseScope -> friendly && target.house == scope.house
            is EnemyOfHouseScope -> !friendly && target.house == scope.house
            is FriendlyWithTraitScope -> friendly && target.traits.contains(scope.trait)
            is HostCreatureScope -> target.instanceId == self.instanceId
            is HostAndNeighborsScope -> target.instanceId == self.instanceId ||
                neighborsOf(game, self).any { it.instanceId == target.instanceId }
            is RightOfSelfScope -> friendly && indexIn(game, target) > indexIn(game, self)
            is LeftOfSelfScope -> friendly && indexIn(game, target) in 0 until indexIn(game, self)
            is AllOtherWithTraitScope -> target.instanceId != self.instanceId && target.traits.contains(scope.trait)
        }
    }

    private fun indexIn(game: GameState, card: InPlayCard): Int =
        game.player(card.controllerIndex).creatures.indexOfFirst { it.instanceId == card.instanceId }

    /** True when some card in play stops `payer` from forging (the key imps, Heart of the Forest). */
    /** An "interrupt: when [payer] would forge" card (Keyforgery) cancels the forge. Has side effects. */
    fun forgeIntercepted(library: CardLibrary, game: GameState, payer: PlayerState): Boolean =
        sources(game).toList().any { library.scriptOf(it).interceptsForge(game, it, payer) }

    fun forgeForbidden(library: CardLibrary, game: GameState, payer: PlayerState): Boolean =
        sources(game).any { library.scriptOf(it).forbidsForge(game, it, payer) }

    /** For upgrades the effective "self" is the host creature. */
    private fun selfOf(game: GameState, source: InPlayCard): InPlayCard? {
        val hostId = source.hostId ?: return source
        return game.players.asSequence()
            .flatMap { it.creatures.asSequence() }
            .find { it.instanceId == hostId }
    }

    private fun neighborsOf(game: GameState, card: InPlayCard): List<InPlayCard> {
        val controller = game.player(card.controllerIndex)
        val idx = controller.creatures.indexOfFirst { it.instanceId == card.instanceId }
        if (idx == -1) return emptyList()
        return listOfNotNull(
            controller.creatures.getOrNull(idx - 1),
            controller.creatures.getOrNull(idx + 1)
        )
    }

    fun isFlank(game: GameState, card: InPlayCard): Boolean {
        val effective = selfOf(game, card) ?: return false
        val controller = game.player(effective.controllerIndex)
        val battleline = controller.creatures
        return battleline.size <= 1 || battleline.first().instanceId == effective.instanceId ||
                battleline.last().instanceId == effective.instanceId
    }
}
