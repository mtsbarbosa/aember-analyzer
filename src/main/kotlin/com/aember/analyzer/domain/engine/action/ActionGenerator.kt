package com.aember.analyzer.domain.engine.action

import com.aember.analyzer.domain.model.CardKey
import com.aember.analyzer.domain.model.holdsCard
import com.aember.analyzer.domain.model.Gigantic
import com.aember.analyzer.domain.engine.CardLibrary
import com.aember.analyzer.domain.engine.effects.EffectRegistry
import com.aember.analyzer.domain.engine.effects.NeighborsCannotReap
import com.aember.analyzer.domain.engine.effects.SelfRestriction
import com.aember.analyzer.domain.engine.effects.UseRestriction
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.engine.model.hasKeyword
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.CatalogCard
import com.aember.analyzer.domain.model.House

/**
 * Generates the legal actions available to the active player in the current game state.
 */
class ActionGenerator(
    private val library: CardLibrary
) {
    private val fightRules = FightRules(library)

    fun generate(game: GameState): List<Action> {
        val player = game.activePlayer()
        return when {
            player.activeHouse == null && !player.noActiveHouse -> generateHouseChoices(game, player)
            else -> generateMainPhaseActions(game, player)
        }
    }

    private fun generateHouseChoices(game: GameState, player: PlayerState): List<Action> {
        val forced = EffectRegistry.collectUseRestrictions(library, game)
            .filter { (source, restriction) ->
                restriction is UseRestriction.ForcedHouse && source.controllerIndex == player.index
            }
            .map { (_, restriction) -> (restriction as UseRestriction.ForcedHouse).house }
        val banned = EffectRegistry.bannedHouseChoices(library, game, player)
        val available = player.deck.houses.distinct().filter { it !in player.deniedHousesNextTurn && it !in banned }
        // A forced house only applies when it is actually choosable; otherwise the
        // restriction is ignored so the turn can never be left without a legal choice
        // (e.g. Pitlord controlled by a player without Dis, or Dis denied this turn).
        val restricted = available.filter { it in forced || it == player.forcedHouseNextTurn || it in player.forcedHousesNextTurn }
        val restricting = forced.isNotEmpty() || player.forcedHouseNextTurn != null || player.forcedHousesNextTurn.isNotEmpty()
        return (if (restricting && restricted.isNotEmpty()) restricted else available)
            .map { ChooseHouseAction(it) }
    }

    /**
     * Whether [player] could play [cardId] from an effect (Wild Wormhole's top card): every play restriction applies
     * except the house, and an Alpha card never can (it must be the first thing done in a turn). keyteki leaves a
     * card that cannot be played on the deck. [playingNow] counts the card whose effect asks (it is not counted as played
     * until its effect is over).
     */
    fun mayPlayByEffect(game: GameState, player: PlayerState, cardId: String, playingNow: Int = 0): Boolean {
        val card = library.cardData(cardId, player.deck) ?: return false
        if (card.keywords.any { it.startsWith("alpha") } || player.cannotPlayCardsThisTurn || player.deniedCardTypeNextTurn == card.type) return false
        if (!canUseCardName(player, cardId) || nameForbidden(game, cardId) || Gigantic.isHalf(CardKey.id(cardId))) return false
        val restrictions = EffectRegistry.collectUseRestrictions(library, game)
        val blocked = restrictions.any { (source, restriction) ->
            (restriction is UseRestriction.CannotPlay && restriction.type == card.type && source.controllerIndex == player.index) ||
                (restriction is UseRestriction.CannotPlayCreaturesWhenAhead && card.type == CardType.CREATURE &&
                    player.creatures.size > game.opponent(player).creatures.size) ||
                (restriction is UseRestriction.PlayLimit && source.controllerIndex != player.index &&
                    player.cardsPlayedThisTurn + playingNow >= restriction.maxPerTurn)
        }
        return !blocked && library.scriptFor(cardId).playable(game, player)
    }

    /** Etan's Jar: a card with the named name cannot be played, by either player. */
    private fun nameForbidden(game: GameState, cardId: String): Boolean =
        game.players.any { p -> p.artifacts.any { library.scriptFor(it.cardId).forbidsPlaying(it, CardKey.id(cardId)) } }

    private fun generateMainPhaseActions(game: GameState, player: PlayerState): List<Action> {
        val actions = mutableListOf<Action>()
        val activeHouse = player.activeHouse
        val restrictions = EffectRegistry.collectUseRestrictions(library, game)

        fun blockedByCannotPlay(type: CardType): Boolean =
            restrictions.any { (source, restriction) ->
                (restriction is UseRestriction.CannotPlay &&
                    restriction.type == type && source.controllerIndex == player.index) ||
                    (restriction is UseRestriction.CannotPlayCreaturesWhenAhead && type == CardType.CREATURE &&
                        player.creatures.size > game.opponent(player).creatures.size)
            }

        fun playLimitReached(): Boolean =
            restrictions.any { (source, restriction) ->
                restriction is UseRestriction.PlayLimit &&
                    source.controllerIndex != player.index &&
                    player.cardsPlayedThisTurn >= restriction.maxPerTurn
            }

        fun mayPlayHouse(house: House): Boolean =
            restrictions.any { (source, restriction) ->
                restriction is UseRestriction.MayPlayHouse &&
                    restriction.house == house &&
                    activeHouse != house &&
                    source.controllerIndex == player.index &&
                    (player.cardsPlayedThisTurnByHouse[house] ?: 0) < restriction.perTurn
            }

        /** Phase Shift / Helper Bot: plays of cards of another house, as long as any are left. */
        fun mayPlayNonHouse(cardHouse: House): Boolean {
            val notHouse = player.mayPlayNonHouseThisTurn ?: return false
            return cardHouse != notHouse && player.nonHousePlaysLeft > 0
        }

        // United Action: any house among the cards the player controls, upgrades included, as they stand now.
        fun houseInPlay(house: House): Boolean =
            player.creatures.any { it.house == house } || player.artifacts.any { it.house == house } ||
                game.players.any { side ->
                    (side.creatures + side.artifacts).any { host ->
                        host.upgrades.any { it.controllerIndex == player.index && it.house == house }
                    }
                }

        fun mayPlayTyped(card: CatalogCard): Boolean =
            player.typedNonHousePlays.any { it.allows(card.house, card.type) } ||
                (player.playsHousesInPlayThisTurn && houseInPlay(card.house))

        val playLimitReached = playLimitReached()

        // Tentacus/Customs Office: the opponent's auras charge amber for playing
        // or using artifacts; an unpayable cost suppresses the action entirely.
        fun artifactPlayCost(): Int =
            restrictions.filter { (source, restriction) ->
                restriction is UseRestriction.ArtifactPlayCost && source.controllerIndex != player.index
            }.sumOf { (_, restriction) -> (restriction as UseRestriction.ArtifactPlayCost).amount }

        fun artifactUseCost(): Int =
            restrictions.filter { (source, restriction) ->
                restriction is UseRestriction.ArtifactUseCost && source.controllerIndex != player.index
            }.sumOf { (_, restriction) -> (restriction as UseRestriction.ArtifactUseCost).amount }

        val artifactPlayCharge = artifactPlayCost()
        val artifactUseCharge = artifactUseCost()

        // First-turn rule: after the first play/use/discard the active house no longer counts.
        val activeHouseOpen = !(game.firstTurnRule && game.actionsThisPhase > 0)

        // Play cards from hand
        if (!playLimitReached) {
            player.hand.distinct().forEach { cardId ->
                if (nameForbidden(game, cardId)) return@forEach
                val id = CardKey.id(cardId)
                if (Gigantic.isHalf(id) && (Gigantic.isTop(id) || !player.hand.holdsCard(Gigantic.otherHalf(id)))) return@forEach
                val card = library.cardData(cardId, player.deck) ?: return@forEach
                val houseOk = (activeHouseOpen && isHouseMatch(card.house, activeHouse)) || mayPlayHouse(card.house) || mayPlayNonHouse(card.house) || mayPlayTyped(card) ||
                    (player.offHouseAllowance[card.house] ?: 0) > 0
                val typeDenied = player.deniedCardTypeNextTurn == card.type
                val costTooHigh = card.type == CardType.ARTIFACT && player.amber < artifactPlayCharge
                if (houseOk && !typeDenied && !costTooHigh && canUseCardName(player, cardId) && !blockedByCannotPlay(card.type) && !player.cannotPlayCardsThisTurn) {
                    if (!card.keywords.any { it.startsWith("alpha") } || game.actionsThisPhase == 0) {
                        if (library.scriptFor(cardId).playable(game, player)) {
                            actions.addAll(generatePlayActions(game, player, cardId, card))
                        }
                    }
                }
                // "May be played as an upgrade": the same card as an upgrade, bound by the rules of an upgrade play (Lifeward and
                // Quixxle Stone stop creature plays only). It needs a creature to attach to.
                if (library.scriptFor(cardId).upgradeMode() != null && card.type == CardType.CREATURE && player.creatures.isNotEmpty()) {
                    val asUpgrade = card.copy(type = CardType.UPGRADE, power = null, armor = null, keywords = emptyList())
                    val upgradeHouseOk = (activeHouseOpen && isHouseMatch(card.house, activeHouse)) || mayPlayHouse(card.house) ||
                        mayPlayNonHouse(card.house) || mayPlayTyped(asUpgrade) || (player.offHouseAllowance[card.house] ?: 0) > 0
                    if (upgradeHouseOk && player.deniedCardTypeNextTurn != CardType.UPGRADE && canUseCardName(player, cardId) &&
                        !blockedByCannotPlay(CardType.UPGRADE) && !player.cannotPlayCardsThisTurn
                    ) {
                        player.creatures.forEach { actions.add(PlayCardAction(cardId, it.instanceId, asUpgrade = true)) }
                    }
                }
            }
        }

        // Use creatures. Fight allowances (Follow the Leader, Brothers in Battle,
        // Horseman of War) only waive the house requirement: the creature must still be ready.
        val fightOnlyAll = player.allCreaturesFightOnlyThisTurn
        val mayFightHouse = player.mayFightHouseThisTurn
        player.creatures.filter { !it.exhausted || it.stun }
            .forEach { creature ->
                val script = library.scriptOf(creature)
                val usableAsActiveHouse = script.selfRestrictions().any { it is SelfRestriction.UsableAsActiveHouse } ||
                    creature.upgrades.any { upgrade ->
                        library.scriptOf(upgrade).selfRestrictions().any { it is SelfRestriction.UsableAsActiveHouse }
                    }
                val mayUseAllowance = creature.house == player.mayUseHouseThisTurn || creature.instanceId in player.mayUseCardIdsThisTurn
                val fightAllowance = player.allMayFightThisTurn || creature.house == mayFightHouse || fightOnlyAll
                val offHouseUse = (player.offHouseAllowance[creature.house] ?: 0) > 0
                val signalled = creature.house == player.fightOnlyHouseThisTurn
                val typedUse = player.typedNonHousePlays.any { it.allowsUseOf(creature.house) }
                val fullUse = isHouseMatch(creature.house, activeHouse) || usableAsActiveHouse || mayUseAllowance || offHouseUse || typedUse
                val inHouse = fullUse || fightAllowance
                val houseOk = inHouse || signalled
                val needsDiscard = script.selfRestrictions().filterIsInstance<SelfRestriction.RequiresDiscardedHouse>()
                    .any { it.house !in player.discardedHousesThisTurn }
                if (houseOk && !needsDiscard && canUseCardName(player, creature.cardId)) {
                    if (fightOnlyAll || !fullUse) {
                        // A fight allowance (or Horseman of War) grants fighting only (keyteki `canFight`).
                        actions.addAll(generateCreatureUses(game, creature, script, fightOnly = true))
                    } else {
                        actions.addAll(generateCreatureUses(game, creature, script))
                    }
                }
            }
        // Omni abilities may be used as if the card belonged to the active house.
        player.creatures.filter { !it.exhausted && !it.stun }.forEach { creature ->
            if (creature.house != player.fightOnlyHouseThisTurn && canUseCardName(player, creature.cardId)) {
                library.scriptOf(creature).actionAbilities()
                    .filter { it == "Omni" }
                    .forEach { ability ->
                        actions.add(UseCreatureAction(creature.instanceId, ActionAbilityUse(ability)))
                    }
            }
        }
        if (player.cannotFightNextTurn) {
            actions.removeAll { it is UseCreatureAction && it.useType is FightUse }
        }

        // Barrister Joya / Seismo-Entangler: reaping is off the table.
        val reapBanned = restrictions.any { (source, restriction) ->
            restriction is UseRestriction.OpponentCannotReap && source.controllerIndex != player.index
        }
        actions.removeAll { action ->
            action is UseCreatureAction && action.useType is ReapUse &&
                (reapBanned || game.noReapThisTurn || game.noReapUntilTurnOf != null || player.cannotReapNextTurn || player.creatures.any { it.instanceId == action.instanceId && it.house == player.cannotReapHouseNextTurn })
        }
        // Xanthyx Harvester, Earthbind: the creature cannot be used at all.
        val unusable = player.creatures.filter { cannotUse(game, player, it) }.map { it.instanceId }.toSet()
        actions.removeAll { it is UseCreatureAction && it.instanceId in unusable }
        // Enrage (keyteki `mustFightIfAble`): an enraged creature that can fight has no other use. A stunned creature
        // has no legal fight, so it may still remove its stun.
        val enragedFighters = actions.filterIsInstance<UseCreatureAction>()
            .filter { it.useType is FightUse && player.creatures.any { c -> c.instanceId == it.instanceId && c.enraged } }
            .map { it.instanceId }.toSet()
        actions.removeAll { it is UseCreatureAction && it.instanceId in enragedFighters && it.useType !is FightUse }
        // Little Rapscal: a creature that can fight has no other use.
        if (restrictions.any { it.second is UseRestriction.CreaturesMustFight }) {
            val fighters = actions.filterIsInstance<UseCreatureAction>().filter { it.useType is FightUse }.map { it.instanceId }.toSet()
            actions.removeAll { it is UseCreatureAction && it.instanceId in fighters && it.useType !is FightUse }
        }

        // Use artifacts (non-Omni abilities require the artifact's house)
        player.artifacts.filter { !it.exhausted }.forEach { artifact ->
            val mayUseAllowance = artifact.instanceId in player.mayUseCardIdsThisTurn
            val costTooHigh = player.amber < artifactUseCharge
            val inHouse = isHouseMatch(artifact.house, activeHouse) || mayUseAllowance || player.artifactsUsableThisTurn ||
                (player.offHouseAllowance[artifact.house] ?: 0) > 0 || player.typedNonHousePlays.any { it.allowsUseOf(artifact.house) }
            if (inHouse && !costTooHigh &&
                canUseCardName(player, artifact.cardId)
            ) {
                library.scriptOf(artifact).actionAbilities()
                    .filter { it != "Omni" }
                    .forEach { ability ->
                        actions.add(UseArtifactAction(artifact.instanceId, ability))
                    }
            }
        }

        player.artifacts.filter { !it.exhausted }.forEach { artifact ->
            if (canUseCardName(player, artifact.cardId) && player.amber >= artifactUseCharge) {
                library.scriptOf(artifact).actionAbilities()
                    .filter { it == "Omni" }
                    .forEach { ability ->
                        actions.add(UseArtifactAction(artifact.instanceId, ability))
                    }
            }
        }

        // Skippy Timehog: "cannot use any cards next turn" — plays and discards
        // are still allowed, creature/artifact uses (incl. Omni) are not. Applied
        // after all use generation so it strips every use action.
        if (player.cannotUseCardsNextTurn) {
            actions.removeAll { it is UseCreatureAction || it is UseArtifactAction }
        }

        // Discard from hand
        player.hand.distinct().forEach { cardId ->
            val card = library.cardData(cardId, player.deck) ?: return@forEach
            if (activeHouseOpen && isHouseMatch(card.house, activeHouse) && canUseCardName(player, cardId)) {
                actions.add(DiscardAction(cardId))
            }
        }

        actions.add(EndTurnAction)
        return actions
    }

    private fun cannotUse(game: GameState, player: PlayerState, creature: InPlayCard): Boolean =
        (listOf(creature) + creature.upgrades).any { source ->
            library.scriptOf(source).selfRestrictions()
                .filterIsInstance<SelfRestriction.CannotUseWhile>()
                .any { it.condition(game, player, creature) }
        }

    private fun generatePlayActions(game: GameState, player: PlayerState, cardId: String, card: CatalogCard): List<Action> {
        return when (card.type) {
            CardType.CREATURE -> {
                // Placement is a player choice: left flank (0) or right flank (size).
                // If the battleline is empty both options resolve to index 0, so de-duplicate.
                val rightIndex = player.creatures.size
                if (rightIndex == 0) {
                    listOf(PlayCardAction(cardId, placementIndex = 0))
                } else if (card.keywords.any { it.startsWith("deploy") }) {
                    // Deploy: anywhere in the battleline.
                    (0..rightIndex).map { PlayCardAction(cardId, placementIndex = it) }
                } else {
                    listOf(
                        PlayCardAction(cardId, placementIndex = 0),
                        PlayCardAction(cardId, placementIndex = rightIndex)
                    )
                }
            }
            CardType.ARTIFACT -> listOf(PlayCardAction(cardId))
            CardType.ACTION -> listOf(PlayCardAction(cardId))
            CardType.UPGRADE -> {
                // Friendly creatures; harmful upgrades go on enemy creatures, and a few may go on either.
                val script = library.scriptFor(cardId)
                val hosts = when {
                    script.targetsAnyCreature() -> player.creatures + game.opponent(player).creatures
                    script.targetsEnemyCreatures() -> game.opponent(player).creatures
                    else -> player.creatures
                }
                hosts.map { PlayCardAction(cardId, it.instanceId) }
            }
            else -> emptyList()
        }
    }

    internal fun generateCreatureUses(
        game: GameState,
        creature: InPlayCard,
        script: com.aember.analyzer.domain.engine.CardScript,
        fightOnly: Boolean = false
    ): List<Action> {
        val actions = mutableListOf<Action>()
        // Signal Fire: the creatures it calls up may only fight, on their own house's turn too.
        val onlyFights = fightOnly || creature.house == game.activePlayer().fightOnlyHouseThisTurn
        if (creature.stun) {
            actions.add(UseCreatureAction(creature.instanceId, RemoveStunUse))
            return actions
        }
        val line = game.player(creature.controllerIndex).creatures
        val at = line.indexOfFirst { it.instanceId == creature.instanceId }
        val neighborBlocks = at >= 0 && listOfNotNull(line.getOrNull(at - 1), line.getOrNull(at + 1)).any {
            NeighborsCannotReap in library.scriptOf(it).staticBehaviors()
        }
        val restricted = script.selfRestrictions() + creature.upgrades.flatMap { library.scriptOf(it).hostRestrictions() }
        val cannotReap = neighborBlocks || game.noReapUntilTurnOf != null || restricted.any { it is SelfRestriction.CannotReap }
        if (!cannotReap && !onlyFights) {
            actions.add(UseCreatureAction(creature.instanceId, ReapUse))
        }
        val opponentCreatures = game.opponent().creatures
        val onlyStunnedTargets = script.selfRestrictions().any { it is SelfRestriction.OnlyFightStunned }
        val fightsBlocked = game.noNonShadowsFightUntilTurnOf != null && creature.house != House.SHADOWS ||
            restricted.any { it is SelfRestriction.CannotFight }
        if (opponentCreatures.isNotEmpty() && !fightsBlocked) {
            val ignoresTaunt = script.ignoresTauntAndElusiveWhenAttacking()
            val stunnedFilter: (InPlayCard) -> Boolean =
                if (onlyStunnedTargets) { target -> target.stun } else { _ -> true }
            val onlyFlankTargets = script.selfRestrictions().any { it is SelfRestriction.OnlyFightFlank }
            val attackerOnFlank = EffectRegistry.isFlank(game, creature)
            val legalTargets = opponentCreatures.filter {
                ignoresTaunt || !fightRules.shieldedByTaunt(opponentCreatures, it)
            }.filter(stunnedFilter).filter { target ->
                (!onlyFlankTargets || EffectRegistry.isFlank(game, target)) &&
                    (attackerOnFlank || target.upgrades.none { up ->
                        library.scriptOf(up).selfRestrictions().any { it is SelfRestriction.OnlyAttackedFromFlank }
                    })
            }
            legalTargets.forEach { target ->
                actions.add(UseCreatureAction(creature.instanceId, FightUse(target.instanceId)))
            }
        }
        if (!onlyFights) {
            library.scriptOf(creature).actionAbilities()
                .filter { it != "Omni" }
                .forEach { ability ->
                    actions.add(UseCreatureAction(creature.instanceId, ActionAbilityUse(ability)))
                }
            // Abilities other cards (or the creature itself, in some position) give it: Breaker Hill, The Shadow Council.
            game.player(creature.controllerIndex).creatures.forEach { source ->
                library.scriptOf(source).grantedActions(game, source, creature).forEach { id ->
                    actions.add(UseCreatureAction(creature.instanceId, ActionAbilityUse("Granted:$id:${source.instanceId}")))
                }
            }
        }
        // Enrage applies to effect-driven uses (ready and use) too.
        if (creature.enraged && actions.any { it is UseCreatureAction && it.useType is FightUse }) {
            return actions.filter { it is UseCreatureAction && it.useType is FightUse }.toMutableList()
        }
        return actions
    }

    private fun isHouseMatch(cardHouse: House, activeHouse: House?): Boolean =
        cardHouse == activeHouse

    private fun canUseCardName(player: PlayerState, cardId: String): Boolean {
        return (player.cardNamesPlayedOrUsedThisRound[CardKey.id(cardId)] ?: 0) < 6
    }
}
