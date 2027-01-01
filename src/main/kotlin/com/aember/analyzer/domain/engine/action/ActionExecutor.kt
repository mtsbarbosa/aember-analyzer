package com.aember.analyzer.domain.engine.action

import com.aember.analyzer.domain.engine.model.spendWard
import com.aember.analyzer.domain.model.CardTag
import com.aember.analyzer.domain.engine.CardLibrary
import com.aember.analyzer.domain.engine.cards.resolveBonusIcons
import com.aember.analyzer.domain.model.CardKey
import com.aember.analyzer.domain.model.Gigantic
import com.aember.analyzer.domain.engine.dsl.TurnTrigger
import com.aember.analyzer.domain.engine.effects.EffectRegistry
import com.aember.analyzer.domain.engine.effects.SelfRestriction
import com.aember.analyzer.domain.engine.events.CreatureUsed
import com.aember.analyzer.domain.engine.events.CardLeftPlay
import com.aember.analyzer.domain.engine.events.CardPlayed
import com.aember.analyzer.domain.engine.events.CreatureDestroyed
import com.aember.analyzer.domain.engine.events.CreatureEnteredPlay
import com.aember.analyzer.domain.engine.events.CreatureReaped
import com.aember.analyzer.domain.engine.events.ArtifactUsed
import com.aember.analyzer.domain.engine.events.CardDiscarded
import com.aember.analyzer.domain.engine.events.FightDeclared
import com.aember.analyzer.domain.engine.events.FightUsed
import com.aember.analyzer.domain.engine.dsl.stealAmber
import com.aember.analyzer.domain.engine.events.HouseChosen
import com.aember.analyzer.domain.engine.events.EventBus
import com.aember.analyzer.domain.engine.events.FightResolved
import com.aember.analyzer.domain.engine.effects.UseRestriction
import com.aember.analyzer.domain.engine.model.*
import com.aember.analyzer.domain.engine.model.Keyword
import com.aember.analyzer.domain.model.CardTags
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.domain.engine.IdGenerator

/**
 * Executes a single action and mutates the game state.
 */
class ActionExecutor(
    private val library: CardLibrary,
    private val idGenerator: IdGenerator
) : com.aember.analyzer.domain.engine.dsl.CardPlayBridge {
    private val fightRules = FightRules(library)

    override fun canPlayByEffect(game: GameState, player: PlayerState, cardId: String, playingNow: Int): Boolean =
        effectUseGenerator.mayPlayByEffect(game, player, cardId, playingNow)

    /** Masterplan/Chaos Portal: play a card that was just moved into the player's hand. */
    override fun playCardFromHand(game: GameState, player: PlayerState, cardId: String, targetCreatureId: String?, ownerIndex: Int?) {
        val owner = ownerIndex?.let { game.players[it] } ?: player
        // Effect-driven plays skip the generator's affordability filter: an artifact whose
        // Customs Office tax cannot be paid is discarded instead of crashing the match.
        if (library.cardData(cardId)?.type == CardType.ARTIFACT &&
            player.amber < artifactCostCharge(game, player, play = true)
        ) {
            player.hand.remove(cardId)
            owner.discard.add(cardId)
            game.log("${player.name} cannot pay to play $cardId; it is discarded")
            return
        }
        // An Alpha card can only be the first thing done in a turn, and a card played by an effect never is.
        if (library.cardData(cardId)?.keywords?.any { it.startsWith("alpha") } == true) {
            player.hand.remove(cardId)
            owner.discard.add(cardId)
            game.log("${player.name} cannot play $cardId after other actions (Alpha); it is discarded")
            return
        }
        val flank = game.flankChooser?.invoke(player, CardKey.id(cardId))?.coerceIn(0, player.creatures.size) ?: 0
        playCard(game, PlayCardAction(cardId, targetCreatureId = targetCreatureId, placementIndex = flank),
            byEffect = true, ownerIndex = ownerIndex)
    }

    override fun putCreatureIntoPlay(game: GameState, player: PlayerState, cardId: String, index: Int, ownerIndex: Int?): InPlayCard? {
        // [cardId] is the copy's key, as the zone it came from wrote it.
        val key = cardId
        @Suppress("NAME_SHADOWING") val cardId = CardKey.id(key)
        // half a gigantic creature cannot enter play on its own
        if (Gigantic.isHalf(cardId) && !CardKey.isComposed(key)) return null
        if (CardKey.isComposed(key)) game.giganticEnteredPlay = true
        val catalog = library.cardData(key) ?: return null
        if (catalog.type != CardType.CREATURE) return null
        val owner = ownerIndex ?: player.index
        val stunned = library.scriptFor(cardId).cardEntersStunned()
        val inPlay = InPlayCard(
            instanceId = idGenerator.nextId(cardId),
            cardId = cardId,
            ownerIndex = owner,
            controllerIndex = player.index,
            zone = Zone.PLAY_AREA,
            house = catalog.house,
            type = catalog.type,
            exhausted = !(library.scriptFor(cardId).cardEntersReady() || readiedOnEntry(game, player, cardId, catalog.house)),
            power = catalog.power ?: 0,
            armor = catalog.armor ?: 0,
            keywords = parseKeywords(catalog.keywords),
            traits = catalog.traits.map { it.lowercase() },
            stun = stunned,
            key = key
        )
        if (player.creaturesBlanked) { inPlay.blanked = true; inPlay.keywords = emptyMap() }
        player.creatures.add(index.coerceIn(0, player.creatures.size), inPlay)
        game.log("${player.name} puts ${catalog.name} into play")
        library.scriptFor(cardId).onPutIntoPlay(game, player, inPlay)
        EventBus.emit(library, game, CreatureEnteredPlay(player.index, inPlay.instanceId, cardId, inPlay.house, played = false))
        return inPlay
    }

    override fun destroyNow(game: GameState, creatures: List<InPlayCard>) {
        val dying = creatures.map { game.player(it.controllerIndex) to it }
            .filter { (player, creature) -> creature in player.creatures && !creature.invulnerable }
            .filterNot { (_, creature) -> game.wardBlocks(creature, "being destroyed") }
        destroyTogether(game, dying)
    }

    /** Fandangle, in play or itself entering (a maverick). */
    private fun readiedOnEntry(game: GameState, controller: PlayerState, cardId: String, house: House): Boolean {
        val entering = InPlayCard("entering", cardId, controller.index, controller.index, Zone.PLAY_AREA, house, CardType.CREATURE)
        return library.scriptFor(cardId).readiesEntering(entering, controller, house) ||
            game.players.any { p -> p.creatures.any { library.scriptOf(it).readiesEntering(it, controller, house) } }
    }

    private fun destroyedAbilitiesBlocked(game: GameState): Boolean =
        game.players.any { p -> p.creatures.any { library.scriptOf(it).blocksDestroyedAbilities() } }

    /** Creatures destroyed together still have each other as neighbors (Archimedes). */
    private fun destroyTogether(game: GameState, dying: List<Pair<PlayerState, InPlayCard>>, terminal: Set<String> = emptySet()) {
        val neighbors = dying.associate { (player, creature) ->
            val at = player.creatures.indexOf(creature)
            creature.instanceId to listOfNotNull(player.creatures.getOrNull(at - 1), player.creatures.getOrNull(at + 1))
        }
        val leaving = dying.map { it.second }
            .filter { creature -> destroyedAbilitiesBlocked(game) || creature.upgrades.none { library.scriptOf(it).replacesHostDestruction() } }
            .map { it.instanceId }
            .filter { game.dyingTogether.add(it) }
        // "Destroyed:" abilities gained from, or blocked by, a card dying in the same moment still apply.
        val silenced = destroyedAbilitiesBlocked(game)
        val grantors = game.players.flatMap { it.cardsInPlay() }
        try {
            dying.forEach { (player, creature) ->
                destroyCreature(game, player, creature, neighbors.getValue(creature.instanceId), silenced, grantors, creature.instanceId in terminal)
            }
        } finally {
            game.dyingTogether.removeAll(leaving.toSet())
        }
        game.splitGigantics()
    }

    /**
     * Scout, One Stood Against Many: fight through the real fight resolution (keywords, triggers, events). As keyteki's
     * fight action: an exhausted creature does not fight, a stunned one loses the stun instead, taunt protects.
     */
    override fun fightWith(
        game: GameState,
        player: PlayerState,
        attackerInstanceId: String,
        targetInstanceId: String
    ): Boolean {
        // Scout fights one at a time: the second attacker may have left play in the first fight (keyteki skips it).
        val attacker = player.creatures.find { it.instanceId == attackerInstanceId } ?: return false
        if (game.opponent(player).creatures.none { it.instanceId == targetInstanceId }) return false
        if (attacker.stun) {
            execute(game, UseCreatureAction(attacker.instanceId, RemoveStunUse))
            return true
        }
        val fight = effectUseOptions(game, player, attacker, fightOnly = true).map { it.first }
            .firstOrNull { (it.useType as? FightUse)?.targetInstanceId == targetInstanceId } ?: return false
        execute(game, fight)
        return true
    }

    override fun fightTargets(game: GameState, player: PlayerState, attackerInstanceId: String): List<InPlayCard> {
        val attacker = player.creatures.find { it.instanceId == attackerInstanceId } ?: return emptyList()
        val enemies = game.opponent(player).creatures
        if (attacker.stun) return enemies.toList()
        val legal = effectUseOptions(game, player, attacker, fightOnly = true)
            .mapNotNull { (it.first.useType as? FightUse)?.targetInstanceId }.toSet()
        return enemies.filter { it.instanceId in legal }
    }


    private val effectUseGenerator by lazy { ActionGenerator(library) }

    /** Legal uses of a creature used by an effect ("use / ready and use / ready and fight a friendly creature"). */
    private fun effectUseOptions(game: GameState, player: PlayerState, creature: InPlayCard, fightOnly: Boolean): List<Pair<UseCreatureAction, Double>> {
        if (creature.exhausted || player.cannotUseCardsNextTurn) return emptyList()
        val script = library.scriptOf(creature)
        var uses = effectUseGenerator.generateCreatureUses(game, creature, script, fightOnly)
        if (player.cannotFightNextTurn) uses = uses.filter { (it as UseCreatureAction).useType !is FightUse }
        val dying = game.opponent(player).creatures.filter { it.damage >= it.power }.map { it.instanceId }.toSet()
        return uses.map { it as UseCreatureAction }
            .filterNot { (it.useType as? FightUse)?.targetInstanceId in dying }
            .map { it to effectUseScore(game, player, creature, it) }
    }

    /**
     * Greedy value of a use, in rough amber units: a fight is worth the killed creature's power (plus the
     * amber it carries) minus the attacker's power if it dies; a reap is its amber plus its Reap ability.
     */
    private fun effectUseScore(game: GameState, player: PlayerState, creature: InPlayCard, use: UseCreatureAction): Double {
        val tags = library.cardData(creature.cardId)?.tags ?: CardTags.NONE
        val hasReap = CardTag.REAP in tags
        val hasFight = CardTag.FIGHT in tags
        return when (val type = use.useType) {
            is ReapUse -> 1.0 + (if (hasReap) 0.5 else 0.0)
            is ActionAbilityUse -> 1.2
            is RemoveStunUse -> 0.1
            is FightUse -> {
                val target = game.opponent(player).creatures.find { it.instanceId == type.targetInstanceId } ?: return -1.0
                val fight = fightRules.preview(game, creature, target)
                val victim = fight.receiver
                (if (fight.kills) victim.power / 2.0 + 0.5 + victim.capturedAmber else fight.dealt * 0.1) -
                    (if (fight.dies) creature.power / 2.0 + 0.5 else 0.0) +
                    (if (hasFight) 0.5 else 0.0)
            }
        }
    }

    override fun effectUseValue(game: GameState, player: PlayerState, creatureInstanceId: String, fightOnly: Boolean): Double? {
        val creature = player.creatures.find { it.instanceId == creatureInstanceId } ?: return null
        return effectUseOptions(game, player, creature, fightOnly).maxOfOrNull { it.second }
    }

    override fun reapWith(game: GameState, player: PlayerState, creatureInstanceId: String): Boolean {
        if (game.activePlayerIndex != player.index) return false
        val creature = player.creatures.find { it.instanceId == creatureInstanceId } ?: return false
        if (creature.stun) {
            // keyteki: reaping a stunned creature removes the stun (it is exhausted by it).
            execute(game, UseCreatureAction(creature.instanceId, RemoveStunUse))
            return true
        }
        if (creature.exhausted || player.cannotUseCardsNextTurn) return false
        // keyteki `ReapGameAction` builds the reap itself: an enraged creature that could fight may still be told to reap.
        val wasEnraged = creature.enraged
        creature.enraged = false
        val reap = try {
            effectUseGenerator.generateCreatureUses(game, creature, library.scriptOf(creature), false)
                .filterIsInstance<UseCreatureAction>().firstOrNull { it.useType is ReapUse }
        } finally { creature.enraged = wasEnraged } ?: return false
        if (game.noReapThisTurn || player.cannotReapNextTurn || creature.house == player.cannotReapHouseNextTurn) return false
        execute(game, reap)
        return true
    }

    override fun useByEffect(game: GameState, player: PlayerState, creatureInstanceId: String, fightOnly: Boolean): Boolean {
        if (game.activePlayerIndex != player.index) return false
        val creature = player.creatures.find { it.instanceId == creatureInstanceId } ?: return false
        val options = effectUseOptions(game, player, creature, fightOnly)
        val best = options.maxByOrNull { it.second } ?: return false
        // keyteki asks which use ("Reap with this creature", "Fight with this creature", ...): scripted by tests, the greedy best otherwise
        val chooser = game.cardChooser
        val picked = if (chooser != null && options.size > 1) {
            val labels = options.map { useLabel(it.first.useType) }
            chooser("use-option", labels)?.firstOrNull()?.let { options.getOrNull(it) }
        } else null
        execute(game, (picked ?: best).first)
        return true
    }

    private fun useLabel(type: CreatureUseType) = when (type) {
        is ReapUse -> "reap"
        is FightUse -> "fight"
        is ActionAbilityUse -> "action"
        else -> "other"
    }

    fun execute(game: GameState, action: Action) {
        when (action) {
            is ChooseHouseAction -> chooseHouse(game, action.house)
            is PlayCardAction -> playCard(game, action)
            is UseCreatureAction -> useCreature(game, action)
            is UseArtifactAction -> useArtifact(game, action)
            is DiscardAction -> discard(game, action.cardId)
            is EndTurnAction -> game.log("${game.activePlayer().name} ends their turn")
        }
        stateCheck(game)
        game.splitGigantics()
    }

    /** No house can be chosen: the turn goes on with only what needs no active house (Omni, allowances). */
    fun playWithoutActiveHouse(game: GameState) {
        val player = game.activePlayer()
        player.noActiveHouse = true
        player.lastChosenHouse = null
        player.deniedHousesNextTurn.clear()
        player.forcedHouseNextTurn = null
        player.forcedHousesNextTurn = emptySet()
        game.log("${player.name} has no house to choose and plays without an active house")
    }

    private fun chooseHouse(game: GameState, house: House) {
        val player = game.activePlayer()
        player.activeHouse = house
        player.lastChosenHouse = house
        player.deniedHousesNextTurn.clear()
        player.forcedHouseNextTurn = null
        player.forcedHousesNextTurn = emptySet()
        game.log("${player.name} chooses $house")
        player.statistics.housesChosen[house.name] = (player.statistics.housesChosen[house.name] ?: 0) + 1
        EventBus.emit(library, game, HouseChosen(player.index, house))
        returnFromDiscard(game, player, house)
    }

    /** Relentless Creeper: may go back to hand when its house is chosen. */
    private fun returnFromDiscard(game: GameState, player: PlayerState, house: House) {
        player.discard.filter { library.scriptFor(it).returnsFromDiscardOnHouse() == house }.forEach { key ->
            val cardId = CardKey.id(key)
            if (game.confirmChooser?.invoke(cardId, "return") != false && player.discard.remove(key)) {
                player.hand.add(key)
                game.log("$cardId returns to ${player.name}'s hand")
            }
        }
    }

    /**
     * The other half of [half] (already taken from hand) joins it. Which top half, when there are two, is a choice;
     * unscripted, the one with the most icons. Without the other half the play fizzles and the card goes back.
     */
    private fun composeFromHand(game: GameState, player: PlayerState, half: String): String? {
        val halfId = CardKey.id(half)
        val others = player.hand.filter { CardKey.id(it) == Gigantic.otherHalf(halfId) }
        if (others.isEmpty()) {
            player.hand.add(half)
            game.log("$halfId cannot be played without its other half")
            return null
        }
        val default = others.indices.maxBy { CardKey.enhancements(others[it]).size }
        val chosen = if (others.size == 1) 0
        else game.cardChooser?.invoke("gigantic-top", others)?.firstOrNull()?.takeIf { it in others.indices } ?: default
        val other = others[chosen]
        player.hand.remove(other)
        game.giganticEnteredPlay = true
        return if (Gigantic.isTop(halfId)) CardKey.compose(other, half) else CardKey.compose(half, other)
    }

    private fun playCard(game: GameState, action: PlayCardAction, byEffect: Boolean = false, ownerIndex: Int? = null) {
        val player = game.activePlayer()
        val owner = ownerIndex?.let { game.players[it] } ?: player
        require(player.hand.remove(action.cardId)) { "Card ${action.cardId} not in hand" }
        val key = if (Gigantic.isHalf(CardKey.id(action.cardId))) composeFromHand(game, player, action.cardId) ?: return
        else action.cardId
        val cardId = CardKey.id(key)

        val printed = library.cardData(key, owner.deck)
            ?: throw IllegalStateException("Unknown card: $key")
        // A creature played as an upgrade is an upgrade for as long as it is played this way (no power, armor or keywords of its own).
        val catalog = if (action.asUpgrade) {
            require(library.scriptFor(cardId).upgradeMode() != null) { "$cardId cannot be played as an upgrade" }
            printed.copy(type = CardType.UPGRADE, power = null, armor = null, keywords = emptyList())
        } else printed
        logCardFidelity(game, cardId, "play")

        // Customs Office: playing an artifact costs amber paid to the aura's controller.
        if (catalog.type == CardType.ARTIFACT) {
            val charge = artifactCostCharge(game, player, play = true)
            require(player.amber >= charge) { "Cannot pay artifact play cost ($charge amber)" }
            payArtifactCost(game, player, charge)
        }

        // Alpha: can only be the first thing played/used/discarded this phase.
        if (catalog.keywords.any { it.startsWith("alpha") } && game.actionsThisPhase > 0) {
            throw IllegalStateException("${catalog.name} has Alpha and cannot be played after other actions this phase")
        }

        val instanceId = idGenerator.nextId(cardId)
        // Creatures enter play exhausted unless a card says otherwise
        // (Speed Sigil readies the first creature played each turn, by either
        // player; Silvertooth readies itself). Artifacts also enter exhausted.
        val isFirstCreatureThisTurn = player.creaturesPlayedThisTurn == 0
        val globalEntersReady = catalog.type == CardType.CREATURE && isFirstCreatureThisTurn &&
            game.players.any { p ->
                p.cardsInPlay().any { library.scriptOf(it).readiesFirstCreatureEachTurn() }
            }
        val selfEntersReady = catalog.type == CardType.CREATURE && library.scriptFor(cardId).entersReadyNow(game, player)
        val grantedReady = game.players.any { p ->
            p.cardsInPlay().any { library.scriptOf(it).grantsEntersReady(it, player, catalog.type) }
        }
        var entersReady = selfEntersReady || globalEntersReady || grantedReady ||
            catalog.type == CardType.CREATURE && readiedOnEntry(game, player, cardId, catalog.house)
        // Blypyp: the next creature of the marked house enters play ready.
        val houseEntersReady = catalog.type == CardType.CREATURE && player.nextCreatureOfHouseEntersReady == catalog.house
        if (houseEntersReady) {
            player.nextCreatureOfHouseEntersReady = null
        }
        entersReady = entersReady || houseEntersReady
        // Soft Landing: the next creature/artifact this player plays enters ready.
        if (!entersReady && player.nextPlaysEnterReady > 0 &&
            (catalog.type == CardType.CREATURE || catalog.type == CardType.ARTIFACT)
        ) {
            entersReady = true
            player.nextPlaysEnterReady--
        }
        val entersStunned = catalog.type == CardType.CREATURE && (library.scriptFor(cardId).cardEntersStunned() || player.nextCreatureEntersStunned)
        if (catalog.type == CardType.CREATURE) player.nextCreatureEntersStunned = false
        val inPlay = InPlayCard(
            instanceId = instanceId,
            cardId = cardId,
            ownerIndex = owner.index,
            controllerIndex = player.index,
            zone = Zone.PLAY_AREA,
            house = catalog.house,
            type = catalog.type,
            exhausted = !entersReady,
            power = catalog.power ?: 0,
            armor = catalog.armor ?: 0,
            keywords = parseKeywords(catalog.keywords),
            traits = catalog.traits.map { it.lowercase() },
            stun = entersStunned,
            key = key
        )

        if (catalog.type == CardType.CREATURE && player.creaturesBlanked) {
            inPlay.blanked = true
            inPlay.keywords = emptyMap()
        }

        // The allowance is used when the card is played, before its own effect can grant a new one (Com. Officer Kirby).
        // Cards played by an effect do not use up a play allowance.
        if (!byEffect) {
            spendOffHouse(player, catalog.house)
            // keyteki uses an allowance on any card of another house, the active one included.
            if (player.mayPlayNonHouseThisTurn != null && catalog.house != player.mayPlayNonHouseThisTurn &&
                player.nonHousePlaysLeft > 0
            ) player.nonHousePlaysLeft--
            // The narrowest allowance that fits is spent first, keeping the wider one for later.
            player.typedNonHousePlays.filter { it.allows(catalog.house, catalog.type) }.minByOrNull { it.types.size }?.let { it.left-- }
        }

        val drawEffects = player.drawOnCardPlayHouses

        // Bonus icons resolve once the card is in play and before its text (keyteki `BasePlayAction`). The extra
        // resolutions are for this card only, whatever its own text grants the next one.
        val icons = library.bonusIcons(key)
        // A card that takes the copied card's icons (Mimic Gel) resolves and counts them itself.
        val copiesIcons = library.scriptFor(cardId).takesCopiedBonusIcons()
        val repeats = if (copiesIcons) 0 else player.nextPlayIconRepeats
        if (!copiesIcons) player.nextPlayIconRepeats = 0
        fun resolveIcons() {
            if (!library.scriptOf(inPlay).takesCopiedBonusIcons()) {
                library.dslResolver?.resolveBonusIcons(game, player, icons, inPlay, repeats)
            }
        }

        when (catalog.type) {
            CardType.CREATURE -> {
                val insertIndex = action.placementIndex.coerceIn(0, player.creatures.size)
                player.creatures.add(insertIndex, inPlay)
                player.creaturesPlayedThisTurn++
                when {
                    entersStunned -> game.log("${player.name} plays ${catalog.name} (enters stunned)")
                    entersReady -> game.log("${player.name} plays ${catalog.name} (enters ready)")
                    else -> game.log("${player.name} plays ${catalog.name}")
                }
                resolveIcons()
                (player.turnTriggerAmber[TurnTrigger.FRIENDLY_CREATURE_PLAYED] ?: 0).takeIf { it > 0 }?.let {
                    game.gainAmber(player, it, "${player.name} gains $it amber from playing a creature (Full Moon)")
                }
                // A creature its own damage icon destroyed has no "Play:" ability left to use.
                if (inPlay(game, inPlay)) library.scriptOf(inPlay).onPlay(game, player, inPlay)
            }
            CardType.ARTIFACT -> {
                player.artifacts.add(inPlay)
                game.log("${player.name} plays ${catalog.name}")
                EffectRegistry.recalculate(library, game)
                resolveIcons()
                // Blossom Drake: its text box is blank, "Play:" included.
                if (!inPlay.blanked) library.scriptFor(cardId).onPlay(game, player, inPlay)
            }
            CardType.ACTION -> {
                game.log("${player.name} plays ${catalog.name}")
                EventBus.emit(library, game, com.aember.analyzer.domain.engine.events.ActionCardPlaying(player.index, cardId))
                resolveIcons()
                library.scriptFor(cardId).onPlay(game, player, inPlay)
                if (!inPlay.relocated) owner.discard.add(key)
            }
            CardType.UPGRADE -> {
                val targetId = action.targetCreatureId
                    ?: throw IllegalArgumentException("Upgrade requires a target creature")
                val target = findCreature(game, targetId)
                    ?: throw IllegalStateException("Target creature not found")
                inPlay.zone = Zone.UPGRADE
                inPlay.hostId = target.instanceId
                target.upgrades.add(inPlay)
                game.log("${player.name} upgrades ${target.cardId} with ${catalog.name}")
                resolveIcons()
                if (inPlay in target.upgrades && inPlay(game, target)) library.scriptOf(inPlay).onPlay(game, player, inPlay)
                if (inPlay in target.upgrades && inPlay(game, target)) {
                    EventBus.emit(library, game, com.aember.analyzer.domain.engine.events.UpgradeAttached(player.index, target.instanceId))
                }
            }
            else -> throw IllegalStateException("Cannot play card type ${catalog.type}")
        }

        player.cardNamesPlayedOrUsedThisRound[cardId] = (player.cardNamesPlayedOrUsedThisRound[cardId] ?: 0) + 1
        player.cardsPlayedThisTurnByHouse[catalog.house] = (player.cardsPlayedThisTurnByHouse[catalog.house] ?: 0) + 1
        player.statistics.cardsPlayed++
        game.actionsThisPhase++

        // Library Access-style effects: draw when playing another card (the ones active before this play).
        drawEffects.filter { it == null || it == catalog.house }.forEach { _ ->
            drawCards(game, player, 1)
            game.log("${player.name} draws 1 card from effect")
        }

        if (catalog.keywords.any { it.startsWith("omega") } && !(catalog.type == CardType.CREATURE && player.creaturesBlanked)) {
            game.endPhaseRightNow = true
            game.log("Omega ends the main phase")
        }

        // Reactions ("After you play ...", "Each time a creature enters play ...").
        // CreatureEnteredPlay only fires for creatures (keyteki's onCardPlay creature check).
        if (catalog.type == CardType.CREATURE) {
            EventBus.emit(library, game, CreatureEnteredPlay(player.index, instanceId, cardId, catalog.house))
        }
        EventBus.emit(library, game, CardPlayed(player.index, cardId, catalog.type, catalog.house,
            // a copy has the copied card's icons
            inPlay.copiedKey?.let { library.bonusIcons(it).size } ?: icons.size))
    }

    private fun useCreature(game: GameState, action: UseCreatureAction) {
        val player = game.activePlayer()
        val creature = player.creatures.find { it.instanceId == action.instanceId }
            ?: throw IllegalStateException("Creature not found")
        logCardFidelity(game, creature.cardId, "use-creature")
        player.creaturesUsedThisTurn = true
        spendOffHouse(player, creature.house)
        if ((action.useType as? ActionAbilityUse)?.abilityId != "Omni") spendTypedUse(player, creature.house)

        when (action.useType) {
            is ReapUse -> {
                library.scriptOf(creature).onBeforeReap(game, player, creature)
                player.reapedThisTurn = true
                creature.exhausted = true
                creature.usedThisTurn++
                // Dimension Door: reap amber is taken from the opponent instead of the supply.
                if (player.reapAmberStolenFromOpponent) {
                    val opponent = game.opponent()
                    val blocked = EffectRegistry.cannotBeStolenFrom(library, opponent)
                    val stolen = if (blocked) 0 else minOf(1, opponent.amber)
                    opponent.amber -= stolen
                    game.gainAmber(
                        player, stolen,
                        "${player.name} reaps with ${creature.cardId}, taking the amber from ${opponent.name} " +
                            "(${opponent.name} -> ${opponent.amber})"
                    )
                } else {
                    gainByReaping(game, player, creature)
                }
                (player.turnTriggerAmber[TurnTrigger.CREATURE_REAPS] ?: 0).takeIf { it > 0 }?.let {
                    game.gainAmber(player, it, "${player.name} gains $it amber from a creature reaping (Crystal Hive)")
                }
                (player.turnTriggerAmber[TurnTrigger.FRIENDLY_CREATURE_REAPS] ?: 0).takeIf { it > 0 }?.let {
                    game.gainAmber(player, it, "${player.name} gains $it amber from a creature reaping (Song of the Wild)")
                }
                library.scriptOf(creature).onReap(game, player, creature)
                val playToo = player.creatures.any { library.scriptOf(it).playAbilitiesAddReap() }
                if ((playToo || player.fightReapShared) && inPlay(game, creature)) {
                    library.scriptOf(creature).onReapAlso(game, player, creature, playToo, player.fightReapShared)
                }
                if (creature.instanceId in player.reapDrawCreatureIds) {
                    com.aember.analyzer.domain.engine.dsl.drawCards(game, player, 1)
                }
                library.scriptOf(creature).onAfterReap(game, player, creature)
                game.creatureReapsThisTurn++
                EventBus.emit(library, game, CreatureReaped(player.index, creature.instanceId, creature.cardId))
                player.cardNamesPlayedOrUsedThisRound[creature.cardId] = (player.cardNamesPlayedOrUsedThisRound[creature.cardId] ?: 0) + 1
                player.statistics.reaps++
                game.actionsThisPhase++
            }
            is FightUse -> {
                val target = game.opponent().creatures.find { it.instanceId == action.useType.targetInstanceId }
                    ?: throw IllegalStateException("Fight target not found")
                creature.exhausted = true
                creature.usedThisTurn++
                fight(game, player, creature, target)
                player.cardNamesPlayedOrUsedThisRound[creature.cardId] = (player.cardNamesPlayedOrUsedThisRound[creature.cardId] ?: 0) + 1
                player.statistics.fights++
                player.creaturesFoughtThisTurn++
                game.actionsThisPhase++
            }
            is ActionAbilityUse -> {
                creature.exhausted = true
                creature.usedThisTurn++
                game.log("${player.name} uses ${creature.cardId}'s ${action.useType.abilityId}")
                val abilityId = action.useType.abilityId
                if (abilityId.startsWith("Granted:")) {
                    val parts = abilityId.removePrefix("Granted:").split(":")
                    val source = game.player(creature.controllerIndex).creatures.firstOrNull { it.instanceId == parts.last() }
                    if (source != null) {
                        library.scriptOf(source).resolveGrantedAction(parts.dropLast(1).joinToString(":"), game, player, source, creature)
                    }
                } else {
                    library.scriptOf(creature).resolveActionAbility(abilityId, game, player, creature)
                }
                player.cardNamesPlayedOrUsedThisRound[creature.cardId] = (player.cardNamesPlayedOrUsedThisRound[creature.cardId] ?: 0) + 1
                trackAbilityUse(game, action.useType.abilityId)
                game.actionsThisPhase++
            }
            is RemoveStunUse -> {
                creature.stun = false
                creature.exhausted = true
                creature.usedThisTurn++
                game.log("${player.name} removes stun from ${creature.cardId}")
                player.cardNamesPlayedOrUsedThisRound[creature.cardId] = (player.cardNamesPlayedOrUsedThisRound[creature.cardId] ?: 0) + 1
                game.actionsThisPhase++
            }
        }
        EventBus.emit(library, game, CreatureUsed(player.index, creature.instanceId, creature.cardId, action.useType is FightUse))
    }

    private fun spendOffHouse(player: PlayerState, house: House) {
        val left = player.offHouseAllowance[house] ?: return
        if (house != player.activeHouse && left > 0) player.offHouseAllowance[house] = left - 1
    }

    /** A use of a card of another house spends a "play or use" allowance (CXO Taber), unless the house is the active one. */
    private fun spendTypedUse(player: PlayerState, house: House) {
        if (house == player.activeHouse) return
        player.typedNonHousePlays.firstOrNull { it.allowsUseOf(house) }?.let { it.left-- }
    }

    private fun useArtifact(game: GameState, action: UseArtifactAction) {
        val player = game.activePlayer()
        val artifact = player.artifacts.find { it.instanceId == action.instanceId }
            ?: throw IllegalStateException("Artifact not found")
        logCardFidelity(game, artifact.cardId, "use-artifact")
        // Tentacus: using an artifact costs amber paid to the aura's controller
        // (both Action abilities and Omni, per keyteki's triggered-action check).
        val charge = artifactCostCharge(game, player, play = false)
        require(player.amber >= charge) { "Cannot pay artifact use cost ($charge amber)" }
        payArtifactCost(game, player, charge)
        artifact.exhausted = true
        spendOffHouse(player, artifact.house)
        if (action.abilityId != "Omni") spendTypedUse(player, artifact.house)
        game.log("${player.name} uses ${artifact.cardId}'s ${action.abilityId}")
        library.scriptOf(artifact).resolveActionAbility(action.abilityId, game, player, artifact)
        player.cardNamesPlayedOrUsedThisRound[artifact.cardId] = (player.cardNamesPlayedOrUsedThisRound[artifact.cardId] ?: 0) + 1
        trackAbilityUse(game, action.abilityId)
        game.actionsThisPhase++
        EventBus.emit(library, game, ArtifactUsed(player.index, artifact.instanceId, artifact.cardId, action.abilityId))
    }

    /** Sum of ArtifactPlayCost/ArtifactUseCost auras projected by the opponents of `player`. */
    private fun artifactCostCharge(game: GameState, player: PlayerState, play: Boolean): Int =
        EffectRegistry.collectUseRestrictions(library, game)
            .filter { (source, restriction) ->
                (if (play) restriction is UseRestriction.ArtifactPlayCost else restriction is UseRestriction.ArtifactUseCost) &&
                    source.controllerIndex != player.index
            }
            .sumOf { (_, restriction) ->
                when (restriction) {
                    is UseRestriction.ArtifactPlayCost -> restriction.amount
                    is UseRestriction.ArtifactUseCost -> restriction.amount
                    else -> 0
                }
            }

    /** Transfers a charged artifact cost to the aura owners (evenly, remainder to the first). */
    private fun payArtifactCost(game: GameState, player: PlayerState, charge: Int) {
        if (charge <= 0) return
        val owners = EffectRegistry.collectUseRestrictions(library, game)
            .filter { (source, restriction) ->
                (restriction is UseRestriction.ArtifactPlayCost || restriction is UseRestriction.ArtifactUseCost) &&
                    source.controllerIndex != player.index
            }
            .map { it.first.controllerIndex }
            .distinct()
        if (owners.isEmpty()) return
        val before = player.amber
        player.amber -= charge
        val per = charge / owners.size
        val remainder = charge % owners.size
        owners.forEachIndexed { index, ownerIndex ->
            game.gainAmber(game.player(ownerIndex), per + if (index == 0) remainder else 0, "${game.player(ownerIndex).name} gains amber from artifact taxes")
        }
        game.log("${player.name} pays $charge amber for an artifact (${player.name}: $before -> ${player.amber})")
    }

    /**
     * The amber of a reap. Sir Marrows takes it instead of the pool; only one of them can, and Ether Spider comes first.
     * While it is captured from the common supply (Po's Pixies) every Sir Marrows gets one and the pool still does.
     */
    private fun gainByReaping(game: GameState, player: PlayerState, creature: InPlayCard) {
        val message = "${player.name} reaps with ${creature.cardId} for 1 amber"
        val marrows = game.opponent(player).creatures.filter { library.scriptOf(it).capturesOpponentReapGains() }
        if (marrows.isEmpty() || game.amberRedirector?.invoke(player, 1) != null) {
            game.gainAmber(player, 1, message)
            return
        }
        val fromSupply = player.creatures.any { library.scriptOf(it).paysFromSupply() }
        (if (fromSupply) marrows else marrows.take(1)).forEach {
            it.capturedAmber += 1
            game.log("${it.cardId} captures 1 amber (${it.cardId}: ${it.capturedAmber})")
        }
        if (fromSupply) game.gainAmber(player, 1, message) else game.log("$message, but Sir Marrows captures it")
    }

    private fun discard(game: GameState, cardId: String) {
        val player = game.activePlayer()
        require(player.hand.remove(cardId)) { "Card $cardId not in hand" }
        player.discard.add(cardId)
        val id = CardKey.id(cardId)
        library.cardData(cardId, player.deck)?.let { player.discardedHousesThisTurn.add(it.house) }
        game.log("${player.name} discards $id")
        player.cardNamesPlayedOrUsedThisRound[id] = (player.cardNamesPlayedOrUsedThisRound[id] ?: 0) + 1
        player.statistics.cardsDiscarded++
        game.actionsThisPhase++
        val catalog = library.cardData(cardId, player.deck)
        if (catalog != null) {
            EventBus.emit(library, game, CardDiscarded(player.index, id, catalog.house))
        }
    }

    private fun trackAbilityUse(game: GameState, abilityId: String) {
        val stats = game.activePlayer().statistics
        when (abilityId) {
            "Omni" -> stats.omniAbilitiesUsed++
            else -> stats.actionAbilitiesUsed++
        }
    }

    private fun destroyFightVictims(game: GameState) {
        game.fightVictims = game.players.flatMap { it.creatures }.filter { it.damage >= it.power }.map { it.instanceId }.toSet()
        stateCheck(game)
        game.fightVictims = emptySet()
    }

    private fun fight(game: GameState, player: PlayerState, attacker: InPlayCard, defender: InPlayCard) {
        listOf(attacker, defender).forEach { it.fightInvulnerable = library.scriptOf(it).invulnerableWhileFighting() }
        try {
            resolveFight(game, player, attacker, defender)
        } finally {
            attacker.fightInvulnerable = false
            defender.fightInvulnerable = false
        }
    }

    private fun resolveFight(
        game: GameState,
        player: PlayerState,
        attacker: InPlayCard,
        defender: InPlayCard
    ) {
        game.log("${player.name} fights with ${attacker.cardId} against ${defender.cardId}")
        // keyteki's attackerTargetClone: the houses the defender belongs to when the fight starts (Snag).
        val defenderHouses: Set<House> =
            if (defender.upgrades.any { up -> library.scriptOf(up).selfRestrictions().any { it is SelfRestriction.UsableAsActiveHouse } }) House.entries.toSet()
            else setOf(defender.house)
        attacker.attackedThisTurn = true
        defender.attackedThisTurn = true
        attacker.exhausted = true
        attacker.enraged = false
        val battleline = game.player(defender.controllerIndex).creatures
        val at = battleline.indexOf(defender)
        game.lastFightDefenderNeighbors =
            listOfNotNull(battleline.getOrNull(at - 1), battleline.getOrNull(at + 1)).map { it.instanceId }

        // Evasion Sigil reacts to the fight being declared and may cancel it.
        EventBus.emit(
            library, game,
            FightDeclared(
                attackerInstanceId = attacker.instanceId,
                attackerCardId = attacker.cardId,
                defenderInstanceId = defender.instanceId,
                defenderCardId = defender.cardId,
                attackerController = attacker.controllerIndex
            )
        )
        if (game.cancelCurrentFight) {
            game.log("The fight is cancelled (Evasion Sigil)")
            game.cancelCurrentFight = false
            return
        }
        // Before Fight triggers resolve before Assault/Hazardous. The fight
        // target is exposed for Before Fight effects (Lord Golgotha, Zorg).
        if (game.exaltBeforeFightUntilTurnOf != null) {
            attacker.capturedAmber += 1
            game.log("${attacker.cardId} is exalted before it fights (Diplo-Macy)")
        }
        game.currentFightTargetId = defender.instanceId
        library.scriptOf(attacker).onBeforeFight(game, player, attacker, defender)
        game.currentFightTargetId = null
        // A Before Fight ability can change what the fight deals (Tribune Pompitus exalts itself: +2 power per amber).
        EffectRegistry.recalculate(library, game)

        // Assault and Hazardous resolve before normal fight damage.
        val assault = attacker.keywordValue(Keyword.ASSAULT)
        var assaultKilled = false
        if (assault > 0) {
            game.log("Assault $assault hits ${defender.cardId}")
            dealDamage(game, defender, assault, attacker)
            assaultKilled = defender.damage >= defender.power
        }
        val hazardous = defender.keywordValue(Keyword.HAZARDOUS)
        if (hazardous > 0) {
            game.log("Hazardous $hazardous hits ${attacker.cardId}")
            dealDamage(game, attacker, hazardous, defender)
        }

        // If a participant was killed by assault/hazardous, cancel the rest of the fight.
        if (attacker.damage >= attacker.power || defender.damage >= defender.power) {
            defender.elusiveUsed = true // keyteki: any fight against it uses up elusive
            game.log("Fight cancelled because a participant was destroyed")
            destroyFightVictims(game)
            // Only a creature that really was destroyed counts: a ward or a replacement saves it (Sköll).
            if (assaultKilled && !inPlay(game, defender)) {
                EventBus.emit(
                    library, game,
                    com.aember.analyzer.domain.engine.events.AssaultKill(attacker.instanceId, attacker.controllerIndex, defender.instanceId, defender.cardId)
                )
            }
            EventBus.emit(library, game, FightUsed(attacker.instanceId, attacker.cardId, attacker.controllerIndex))
            return
        }

        // Elusive: first time this creature is attacked each turn, it is dealt no damage.
        // Niffle Ape-style attackers ignore elusive.
        val elusive = fightRules.isElusive(attacker, defender)
        if (elusive) {
            defender.elusiveUsed = true
            game.log("${defender.cardId} uses elusive")
        }

        // Normal fight damage. Cards may modify the damage they deal when fighting; skirmish takes none.
        val attackerDamage = fightRules.attackerDamage(game, attacker, defender)
        val defenderDamage = fightRules.defenderDamage(game, attacker, defender)

        // Elusive (keyteki ResolveFightAction): no fight damage is dealt either way; only an
        // attacker whose damage was redirected away from the defender (Gabos Longarms) still deals it.
        // The creature each side's fight damage actually landed on: poison destroys that one (or none).
        val defenderHit = if (!elusive) dealDamage(game, attacker, defenderDamage, defender) else null
        // Gabos Longarms: the attacker's damage may be redirected to another creature.
        val redirect = game.fightDamageRedirectId?.let { id ->
            game.players.asSequence().flatMap { it.creatures.asSequence() }.find { it.instanceId == id }
        }
        game.fightDamageRedirectId = null
        val attackerHit = if (redirect != null) {
            dealDamage(game, redirect, attackerDamage, attacker).also {
                game.log("$attackerDamage damage goes to ${redirect.cardId} instead of ${defender.cardId}")
            }
        } else if (!elusive) dealDamage(game, defender, attackerDamage, attacker) else null
        copyFightDamage(game, listOfNotNull(defenderHit, attackerHit))
        val hitByDefender = defenderHit?.first
        val hitByAttacker = attackerHit?.first

        // Poison: any damage dealt by this creature's power during a fight destroys the
        // damaged creature, even if it survives the damage itself. Damage stopped by armor,
        // ward or immunity is not dealt, and redirected damage poisons whoever takes it.
        val attackerPoison = fightRules.attackerIsPoisonous(game, attacker, defender)
        if (hitByAttacker != null && attackerPoison) {
            game.log("${hitByAttacker.cardId} is destroyed by ${attacker.cardId}'s poison")
            hitByAttacker.damageWhenMarked = hitByAttacker.damage
            hitByAttacker.damage = Int.MAX_VALUE
        }
        if (hitByDefender != null && defender.hasKeyword(Keyword.POISON)) {
            game.log("${hitByDefender.cardId} is destroyed by ${defender.cardId}'s poison")
            hitByDefender.damageWhenMarked = hitByDefender.damage
            hitByDefender.damage = Int.MAX_VALUE
        }

        // keyteki destroys the creatures that died in the fight before any Fight ability resolves: their
        // Destroyed abilities and the reactions to them go first. A replacement (Armageddon Cloak) saves one.
        val attackerLethal = attacker.damage >= attacker.power
        val defenderLethal = defender.damage >= defender.power
        destroyFightVictims(game)
        val attackerDestroyed = attackerLethal && !inPlay(game, attacker)
        val defenderDestroyed = defenderLethal && !inPlay(game, defender)

        // Only an attacker still in play resolves its Fight / After Fight abilities.
        if (inPlay(game, attacker)) {
            library.scriptOf(attacker).onFight(game, player, attacker, defender)
            if (player.fightReapShared && inPlay(game, attacker)) {
                val playToo = player.creatures.any { library.scriptOf(it).playAbilitiesAddReap() }
                library.scriptOf(attacker).onFightAlso(game, player, attacker, true, playToo)
            }
            library.scriptOf(attacker).onAfterFight(game, player, attacker, defender)
            attacker.upgrades.toList().forEach { library.scriptOf(it).onHostFight(game, player, it, attacker) }
            if (attacker.readiesAfterFightThisTurn) {
                attacker.exhausted = false
                game.log("${attacker.cardId} readies after fighting")
            }
        }

        // The Warchest bookkeeping: credit each side for enemy creatures destroyed in this fight.
        if (defenderDestroyed) game.player(1 - defender.controllerIndex).enemyCreaturesDestroyedInFightThisTurn++
        if (attackerDestroyed) game.player(1 - attacker.controllerIndex).enemyCreaturesDestroyedInFightThisTurn++

        EventBus.emit(
            library, game,
            FightResolved(
                attackerInstanceId = attacker.instanceId,
                attackerCardId = attacker.cardId,
                attackerController = attacker.controllerIndex,
                defenderInstanceId = defender.instanceId,
                defenderCardId = defender.cardId,
                defenderController = defender.controllerIndex,
                defenderDestroyed = defenderDestroyed,
                attackerDestroyed = attackerDestroyed,
                attackerOwner = attacker.ownerIndex,
                defenderOwner = defender.ownerIndex,
                defenderHouses = defenderHouses
            )
        )

        EventBus.emit(library, game, FightUsed(attacker.instanceId, attacker.cardId, attacker.controllerIndex))

        val amberPerFight = player.turnTriggerAmber[TurnTrigger.FRIENDLY_CREATURE_FIGHTS] ?: 0
        if (amberPerFight > 0) {
            game.gainAmber(player, amberPerFight, "${player.name} gains $amberPerFight amber from friendly creature fighting")
        }
    }

    private fun inPlay(game: GameState, creature: InPlayCard): Boolean =
        game.players.any { player -> player.creatures.any { it === creature } }

    /** Returns the creature that took damage (after redirects) and how much, or null when none was dealt. */
    private fun dealDamage(game: GameState, card: InPlayCard, amount: Int, source: InPlayCard): Pair<InPlayCard, Int>? {
        if (amount <= 0) return null
        if (library.scriptOf(source).stealsInsteadOfDamage()) {
            library.dslResolver?.stealAmber(game, game.player(source.controllerIndex), 1)
            return null
        }
        val actualTarget = fightRules.damageReceiver(game, card)
        val hit = fightRules.hit(game, actualTarget, amount, source)
        if (hit.immune) {
            game.log("${actualTarget.cardId} cannot be dealt damage this turn")
            return null
        }
        if (hit.warded) {
            actualTarget.spendWard()
            game.log("${actualTarget.cardId}'s ward prevents $amount damage")
            return null
        }
        actualTarget.damage += hit.effective
        actualTarget.armorUsedThisTurn += hit.prevented
        if (hit.prevented > 0) library.scriptOf(actualTarget).onArmorPrevented(game, actualTarget, hit.prevented)
        if (actualTarget.instanceId != card.instanceId) {
            game.log("$amount damage redirected from ${card.cardId} to ${actualTarget.cardId}")
        }
        return if (hit.effective > 0) actualTarget to hit.effective else null
    }

    /**
     * Drecker: what got through to a neighbor in a fight is also applied to it. This is not damage being dealt again, so
     * neither its armor nor a ward stops it (keyteki `applyDamage`).
     */
    private fun copyFightDamage(game: GameState, hits: List<Pair<InPlayCard, Int>>) {
        // Worked out before any copy lands, so one copy never feeds another.
        val copies = hits.flatMap { (target, amount) ->
            val line = game.player(target.controllerIndex).creatures
            val at = line.indexOf(target)
            if (at < 0) emptyList()
            else listOfNotNull(line.getOrNull(at - 1), line.getOrNull(at + 1))
                .filter { library.scriptOf(it).copiesNeighborFightDamage() }.map { it to amount }
        }
        copies.forEach { (drecker, amount) ->
            val receiver = fightRules.damageReceiver(game, drecker)
            if (fightRules.immune(game, receiver, null)) return@forEach
            receiver.damage += amount
            game.log("$amount damage dealt to ${receiver.cardId} as well (${drecker.cardId})")
        }
    }

    override fun checkState(game: GameState) = stateCheck(game)

    private fun stateCheck(game: GameState) {
        // Recompute static-effect auras and destroy lethal-damaged creatures until stable.
        // Destroying a creature can invalidate auras (e.g. removing a power buff kills
        // damaged neighbors), so re-evaluate after every removal.
        while (true) {
            EffectRegistry.recalculate(library, game)
            val dead = game.players.flatMap { player ->
                player.creatures.filter { it.damage >= it.power || it.power <= 0 }.map { player to it }
            }.toMutableList()
            // keyteki `terminalCondition` (Weasand, Tireless Crocag): the destruction ignores ward and replacement upgrades.
            val terminal = mutableSetOf<String>()
            // Self-destruct conditions (Phase 2.3, e.g. Tireless Crocag with no enemy creatures).
            game.players.forEach { player ->
                player.creatures.forEach { creature ->
                    library.scriptOf(creature).selfRestrictions().forEach { restriction ->
                        if (restriction is SelfRestriction.SelfDestruct &&
                            restriction.condition(game, player, creature) &&
                            dead.none { it.second.instanceId == creature.instanceId }
                        ) {
                            dead += player to creature
                            terminal += creature.instanceId
                        }
                    }
                }
            }
            dead.removeAll { (_, creature) -> creature.invulnerable }
            // A ward stops the destruction of a creature that is lethally damaged some other way (lost power).
            dead.removeAll { (_, creature) -> creature.instanceId !in terminal && game.wardBlocks(creature, "being destroyed") }
            if (dead.isEmpty()) return
            destroyTogether(game, dead, terminal)
        }
    }

    private fun destroyCreature(
        game: GameState,
        player: PlayerState,
        creature: InPlayCard,
        neighbors: List<InPlayCard>,
        silenced: Boolean,
        grantors: List<InPlayCard>,
        terminal: Boolean = false
    ) {
        logCardFidelity(game, creature.cardId, "destroyed")
        // Purifier of Souls ([silenced]): no "Destroyed:" ability triggers, its own, granted or replacing.
        // "Destroyed: instead of destroying this creature, ..." (Reassembling Automaton).
        if (!silenced && library.scriptOf(creature).selfWouldBeDestroyed(game, player, creature)) return
        // Upgrade destruction replacements (Armageddon Cloak, Phoenix Heart).
        for (upgrade in if (terminal || silenced) emptyList() else creature.upgrades.toList()) {
            if (library.scriptOf(upgrade).onHostWouldBeDestroyed(game, player, upgrade, creature)) {
                creature.upgrades.remove(upgrade)
                game.player(upgrade.ownerIndex).discard.add(upgrade.key)
                emitLeavePlayForUpgrade(game, player, upgrade)
                return
            }
        }
        val archivesInstead = !silenced && creature.upgrades.any { library.scriptOf(it).archivesAttachedCreatureOnDestroyed() }
        if (archivesInstead) {
            // The creature is archived; upgrades fall off and are discarded.
            creature.upgrades.forEach { upgrade ->
                game.player(upgrade.ownerIndex).discard.add(upgrade.key)
                game.log("${upgrade.cardId} goes to ${game.player(upgrade.ownerIndex).name}'s discard")
                emitLeavePlayForUpgrade(game, player, upgrade)
            }
            player.creatures.remove(creature)
            game.releaseCapturedAmber(creature)
            game.player(creature.ownerIndex).archives.add(creature.key)
            game.log("${creature.cardId} goes to ${game.player(creature.ownerIndex).name}'s archives instead of being destroyed")
            // Destruction was replaced: it left play but was not destroyed.
            emitLeavePlay(game, creature, destroyed = false)
            return
        }
        if (EffectRegistry.amberGoesToSupplyOnDestroy(library, game, creature)) {
            game.log("${creature.capturedAmber} amber on ${creature.cardId} goes to the common supply")
            creature.capturedAmber = 0
        }
        if (!silenced) {
            val outer = game.damageSource
            game.damageSource = creature
            library.scriptOf(creature).onDestroyed(game, player, creature)
            // "Destroyed:" abilities granted by upgrades, neighbors and other cards in play.
            creature.upgrades.toList().forEach { library.scriptOf(it).onHostDestroyed(game, player, it, creature) }
            neighbors.forEach { library.scriptOf(it).onNeighborDestroyed(game, player, it, creature) }
            grantors.forEach { library.scriptOf(it).grantedDestroyed(game, it, creature) }
            game.damageSource = outer
        }
        player.creaturesDestroyedThisTurn++
        // Move upgrades to discard
        creature.upgrades.forEach { upgrade ->
            game.player(upgrade.ownerIndex).discard.add(upgrade.key)
            emitLeavePlayForUpgrade(game, player, upgrade)
        }
        player.creatures.remove(creature)
        game.releaseCapturedAmber(creature)
        // If a script moved the card (e.g. Bad Penny to hand, Dextre to deck), do not also discard it.
        // Tracked per instance: another copy of the same card may sit in the hand or deck.
        if (!creature.relocated) {
            val recipient = game.player(creature.ownerIndex)
            // Annihilation Ritual: creatures leaving play are purged instead of discarded.
            val purgedInstead = game.players.any { p ->
                p.cardsInPlay().any { library.scriptOf(it).purgesDestroyedCreatures() }
            }
            if (purgedInstead) {
                recipient.purged.add(creature.key)
                game.log("${creature.cardId} is purged instead of discarded")
            } else {
                recipient.discard.add(creature.key)
            }
        }
        game.log("${creature.cardId} is destroyed (${game.player(creature.controllerIndex).name})")
        emitLeavePlay(game, creature)
    }

    /** Upgrade left play with (or instead of) its host: let the upgrade react (Collar of Subordination). */
    private fun emitLeavePlayForUpgrade(game: GameState, player: PlayerState, upgrade: InPlayCard) {
        // An upgrade fell off: its projected key-cost modifiers are gone.
        game.players.forEach { it.keyCostModifierCache = null }
        val event = CardLeftPlay(upgrade.instanceId, upgrade.cardId, upgrade.ownerIndex, upgrade.controllerIndex)
        EventBus.deliver(library, game, player, upgrade, event)
        EventBus.emit(library, game, event)
    }

    /** Destroyed/removal reactions fire after the card left play, so it cannot react to itself. */
    private fun emitLeavePlay(game: GameState, creature: InPlayCard, destroyed: Boolean = true) {
        // A card left play: auras and key-cost modifiers it projected are gone.
        game.players.forEach { it.keyCostModifierCache = null }
        // "Leaves Play:" reactions owned by the leaving card itself (e.g. Magda the Rat)
        // fire even though the card is already gone from play.
        EventBus.deliver(
            library, game, game.player(creature.controllerIndex), creature,
            CardLeftPlay(creature.instanceId, creature.cardId, creature.ownerIndex, creature.controllerIndex)
        )
        if (destroyed) EventBus.emit(
            library, game,
            CreatureDestroyed(
                instanceId = creature.instanceId,
                cardId = creature.cardId,
                controllerIndex = creature.controllerIndex,
                ownerIndex = creature.ownerIndex,
                destroyedFighting = creature.instanceId in game.fightVictims
            )
        )
        EventBus.emit(
            library, game,
            CardLeftPlay(
                instanceId = creature.instanceId,
                cardId = creature.cardId,
                ownerIndex = creature.ownerIndex,
                controllerIndex = creature.controllerIndex
            )
        )
    }

    private fun findCreature(game: GameState, instanceId: String): InPlayCard? {
        return game.players.asSequence()
            .flatMap { it.creatures.asSequence() }
            .find { it.instanceId == instanceId }
    }

    private fun drawCards(game: GameState, player: PlayerState, amount: Int) {
        repeat(amount) {
            if (player.library.isEmpty()) {
                if (player.discard.isEmpty()) return
                player.library.addAll(player.discard)
                player.discard.clear()
                player.library.shuffle(game.rng)
            }
            if (player.library.isNotEmpty()) {
                player.hand.add(player.library.removeFirst())
            }
        }
    }

    private fun logCardFidelity(game: GameState, cardId: String, context: String) {
        val level = library.fidelityFor(cardId)
        game.logFidelity(cardId, level, context)
    }

    private fun parseKeywords(keywords: List<String>): Map<String, Int> {
        return keywords.associate { entry ->
            val parts = entry.split(":")
            val name = parts[0].lowercase()
            val value = parts.getOrNull(1)?.toIntOrNull() ?: 1
            name to value
        }
    }

}
