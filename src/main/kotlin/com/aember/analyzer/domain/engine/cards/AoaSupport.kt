package com.aember.analyzer.domain.engine.cards

import com.aember.analyzer.domain.engine.CardLibrary
import com.aember.analyzer.domain.model.CardTag
import com.aember.analyzer.domain.ai.RemovalSides
import com.aember.analyzer.domain.engine.dsl.*
import com.aember.analyzer.domain.engine.effects.EffectRegistry
import com.aember.analyzer.domain.engine.events.AmberStolen
import com.aember.analyzer.domain.engine.events.EventBus
import com.aember.analyzer.domain.engine.fidelity.FidelityLevel
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.CatalogCard

/*
 * Shared helpers for the handwritten Age of Ascension cards. Effects resolve for the card's controller, who is
 * not always the active player ("Destroyed:" abilities), so everything here derives the opponent from [PlayerState].
 */

/** Context handed to a custom ability. */
internal class Ctx(val r: EffectResolver, val g: GameState, val p: PlayerState, val c: InPlayCard) {
    val opp: PlayerState get() = g.opponent(p)
    // Lethally damaged creatures are destroyed at the next state check: they are no longer targets (keyteki).
    val mine: List<InPlayCard> get() = p.creatures.filter { it.damage < it.power }
    val theirs: List<InPlayCard> get() = opp.creatures.filter { it.damage < it.power }
    val all: List<InPlayCard> get() = mine + theirs

    /** A creature choice keyteki prompts for (source card, purpose, options); unset, the card's own greedy [default]. */
    fun pick(purpose: String, options: List<InPlayCard>, default: () -> InPlayCard?): InPlayCard? =
        g.creaturePicker?.invoke(c.cardId, purpose, options) ?: g.creatureChooser?.invoke(p, purpose, options) ?: default()

    /** A yes/no choice; unset, [default]. */
    fun confirm(purpose: String, default: Boolean): Boolean = g.confirmChooser?.invoke(c.cardId, purpose) ?: default

    /** Positions picked from [options] (card ids): the match's scripted choice, else [default]. */
    fun choose(options: List<String>, default: () -> Collection<Int>): Collection<Int> =
        g.cardChooser?.invoke(c.cardId, options) ?: default()

    fun data(cardId: String): CatalogCard? = r.library?.cardData(cardId)
    fun log(message: String) = g.log(message)

    fun damage(target: InPlayCard, amount: Int, splash: Int = 0, ignoreArmor: Boolean = false) {
        if (splash > 0) r.splashToNeighbors(g, target, splash)
        r.applyDamage(g, target, amount, ignoreArmor)
        g.log("${c.cardId} deals $amount damage to ${target.cardId}")
    }

    /**
     * Deals damage and says whether that destroys [target]: not when the damage was redirected, warded or prevented,
     * nor when an upgrade saves it (Armageddon Cloak).
     */
    fun damageDestroys(target: InPlayCard, amount: Int): Boolean {
        damage(target, amount)
        return target.damage >= target.power &&
            target.upgrades.none { r.library?.scriptOf(it)?.replacesHostDestruction() == true }
    }

    fun destroy(target: InPlayCard) {
        if (!g.markDestroyed(target)) return
        g.lastDamagedTargetId = target.instanceId
        g.lastDamageDestroyed = true
        g.log("${p.name} destroys ${target.cardId}")
    }

    /** Moves a card in play elsewhere (archives, deck, purge ...), applying the usual leave-play rules. */
    fun remove(target: InPlayCard, destination: LeaveDestination, verb: String) =
        r.leavePlay(g, target, destination, "${target.cardId} $verb")

    fun bounce(target: InPlayCard) = r.bounce(g, target)

    fun gain(amount: Int, who: PlayerState = p) {
        if (amount > 0) g.gainAmber(who, amount, "${who.name} gains $amount amber (${c.cardId})")
    }

    fun lose(who: PlayerState, amount: Int) {
        val lost = minOf(amount, who.amber)
        who.amber -= lost
        g.log("${who.name} loses $lost amber (${who.name}: ${who.amber + lost} -> ${who.amber})")
    }

    fun steal(amount: Int, by: PlayerState = p) {
        val from = g.opponent(by)
        g.lastStealAmount = 0
        val library = r.library
        if (library != null && EffectRegistry.cannotBeStolenFrom(library, from)) {
            g.log("${from.name}'s amber cannot be stolen")
            return
        }
        val supply = r.paysFromSupply(from)
        val stolen = minOf(amount, from.amber)
        if (!supply) from.amber -= stolen
        if (r.stealBecomesCapture(g, from, stolen)) return
        g.lastStealAmount = stolen
        if (stolen > 0 && g.activePlayerIndex == by.index) by.stoleAmberThisTurn = true
        g.gainAmber(by, stolen,
            "${by.name} steals $stolen amber from ${from.name} (${from.name}: ${from.amber})")
        if (stolen > 0) r.library?.let {
            EventBus.emit(it, g,
                AmberStolen(from.index, by.index, stolen))
        }
    }

    /** [creature] captures [amount] from [from] (its controller's opponent by default). */
    fun capture(
        creature: InPlayCard,
        amount: Int,
        from: PlayerState = g.opponent(g.player(creature.controllerIndex))) {
            val supply = r.paysFromSupply(from)
            val captured = minOf(amount, from.amber)
            if (captured <= 0) return
            if (!supply) from.amber -= captured
            creature.capturedAmber += captured
            g.log("${creature.cardId} captures $captured amber from ${from.name}")
    }

    fun draw(amount: Int, who: PlayerState = p) {
        if (amount > 0) drawCards(g, who, amount)
    }

    fun addPower(target: InPlayCard, amount: Int) {
        target.basePower += amount
        target.power += amount
        target.powerCounters = (target.powerCounters + amount).coerceAtLeast(0)
        g.log("${target.cardId} ${if (amount >= 0) "gets $amount" else "loses ${-amount}"} +1 power counter(s)")
    }

    /** "1 for this Shard and 1 per other friendly Shard" (also when it is used from the other side). */
    fun shardCount() = 1 + p.cardsInPlay().count { it !== c && it.has("shard") }

    fun isFlank(target: InPlayCard) = EffectRegistry.isFlank(g, target)

    fun neighbors(target: InPlayCard): List<InPlayCard> {
        val line = g.player(target.controllerIndex).creatures
        val at = line.indexOf(target)
        if (at < 0) return emptyList()
        return listOfNotNull(line.getOrNull(at - 1), line.getOrNull(at + 1))
    }

    fun find(instanceId: String?): InPlayCard? =
        g.players.flatMap { it.creatures }.find { it.instanceId == instanceId }

    /** The house of a card in [who]'s deck (mavericks included). */
    fun house(cardId: String, who: PlayerState = p) = r.library?.cardData(cardId, who.deck)?.house

    /** Cards in hand, the least wanted first: off the active house, then non-creatures. */
    fun handByLeastWanted(who: PlayerState = p): List<String> =
        who.hand
            .sortedWith(compareBy<String> { house(it, who) == who.activeHouse }
                .thenBy { data(it)?.type == CardType.CREATURE })

    fun discardFromHand(cardId: String, who: PlayerState = p) {
        if (cardId !in who.hand) return
        log("${who.name} discards $cardId")
        discardFromHand(r.library, g, who, cardId)
    }

    fun archiveFromHand(cardId: String) {
        if (!p.hand.remove(cardId)) return
        p.archives.add(cardId)
        log("${p.name} archives $cardId")
    }

    /** Plays a card already taken out of its zone, through the real play path; an upgrade goes on our best creature. */
    fun playNow(cardId: String, owner: PlayerState = p): Boolean {
        val bridge = g.playBridge ?: r.playBridge ?: return false
        val host =
            if (data(cardId)?.type == CardType.UPGRADE)
                mine.maxByOrNull { it.worth }?.instanceId ?: return false else null
        p.hand.add(cardId)
        bridge.playCardFromHand(g, p, cardId, host, owner.index)
        return true
    }

    /** Puts a creature into play (not played) at [index]; null when the bridge cannot. */
    fun putIntoPlay(cardId: String, index: Int, owner: PlayerState = p): InPlayCard? =
        (g.playBridge ?: r.playBridge)?.putCreatureIntoPlay(
            g, p, cardId, index, owner.index)

    /** How much we would like to play this card right now. */
    fun playValue(cardId: String): Int {
        val data = data(cardId) ?: return 0
        return (data.power ?: 0) + 3 * data.amber + (if (CardTag.PLAY in data.tags) 4 else 0) +
            (if (data.type == CardType.CREATURE) 2 else 0)
    }

    /** The creature this upgrade is attached to. */
    val host: InPlayCard? get() = find(c.hostId)

    /**
     * Greedy target for [amount] damage: the most valuable enemy it kills, else the biggest enemy; with no enemy
     * legal the choice is mandatory, so the cheapest own creature takes it.
     */
    fun damageTarget(amount: Int, filter: (InPlayCard) -> Boolean = { true }): InPlayCard? {
        val enemies = theirs.filter(filter)
        return enemies.filter { kills(it, amount) }.maxByOrNull { it.worth }
            ?: enemies.maxByOrNull { it.worth }
            ?: mine.filter(filter).filter { !kills(it, amount) }.cheapestFirst().firstOrNull()
            ?: mine.filter(filter).cheapestFirst().firstOrNull()
    }

    /** Best enemy passing [filter]; the cheapest own one only when the effect is [mandatory]. */
    fun target(mandatory: Boolean = true, filter: (InPlayCard) -> Boolean = { true }): InPlayCard? =
        theirs.filter(filter).maxByOrNull { it.worth }
            ?: if (mandatory) mine.filter(filter).cheapestFirst().firstOrNull() else null

    /** "Deal N damage, divided as you choose": finish off as many enemies as possible, best value per point first. */
    fun divide(total: Int, filter: (InPlayCard) -> Boolean = { true }) {
        var left = total
        val plan = linkedMapOf<InPlayCard, Int>()
        theirs
            .filter(filter)
            .sortedByDescending { it.worth.toDouble() / needed(it) }
            .forEach { enemy ->
                val need = needed(enemy)
                if (need <= left) {
                    plan[enemy] = need
                    left -= need
                }
        }
        if (left > 0) {
            val sink = theirs.filter(filter).filter { it !in plan }.maxByOrNull { it.worth }
                ?: theirs.filter(filter).maxByOrNull { it.worth }
                ?: mine.filter(filter).maxByOrNull { it.power - it.damage }
            if (sink != null) plan.merge(sink, left, Int::plus)
        }
        plan.forEach { (target, amount) -> damage(target, amount) }
    }

    private fun needed(target: InPlayCard) =
        (target.power - target.damage + target.armorLeft).coerceAtLeast(1)

    fun kills(target: InPlayCard, amount: Int) = amount >= needed(target)
}

internal val InPlayCard.gone: Boolean get() = damage == Int.MAX_VALUE

/** Rough board value used by the greedy choices. */
internal val InPlayCard.worth: Int get() = power + armor + 2 * capturedAmber + upgrades.size

internal fun InPlayCard.has(trait: String) = trait in traits

/** [custom] for a conditional steal: [steals] tells the AI how much it would take right now. */
internal fun stealing(notes: String, steals: (GameState, PlayerState) -> Int, run: Ctx.() -> Unit): Effect =
    CustomEffect(notes, steals = steals) { r, g, p, c -> Ctx(r, g, p, c).run() }

/** An effect that makes creatures usable; [unlocked] tells the AI which it would add now. */
internal fun unlocking(notes: String, unlocked: (GameState, PlayerState) -> List<InPlayCard>, run: Ctx.() -> Unit): Effect =
    CustomEffect(notes, unlocks = unlocked) { r, g, p, c -> Ctx(r, g, p, c).run() }

/** An effect returning one of [candidates] to hand; they also tell the AI what it could take back. */
internal fun returning(notes: String, candidates: (GameState, PlayerState) -> List<InPlayCard>, run: Ctx.() -> Unit): Effect =
    CustomEffect(notes, returns = candidates) { r, g, p, c -> Ctx(r, g, p, c).run() }

/** The same damage to several creatures; [targets] also tells the AI who would take it now. */
internal fun areaDamage(notes: String, amount: Int, targets: (GameState, PlayerState) -> List<InPlayCard>): Effect =
    CustomEffect(notes, hits = { g, p -> AreaHit(amount, targets(g, p)) }) { r, g, p, c ->
        val ctx = Ctx(r, g, p, c)
        targets(g, p).forEach { ctx.damage(it, amount) }
    }

/** A card-specific ability written directly against the game state. */
internal fun custom(notes: String, run: Ctx.() -> Unit): Effect =
    CustomEffect(notes) { r, g, p, c -> Ctx(r, g, p, c).run() }

/**
 * A custom removal effect; [sides] tells the AI whose creatures it could hit right now, and [victims], for a board
 * wipe, which creatures would die.
 */
internal fun removal(
    notes: String,
    sides: (GameState, PlayerState) -> RemovalSides,
    victims: ((GameState, PlayerState) -> List<InPlayCard>)? = null,
    targets: ((CardLibrary, GameState, PlayerState) -> List<InPlayCard>)? = null,
    run: Ctx.() -> Unit
): Effect = CustomEffect(notes, sides, victims, targets = targets) { r, g, p, c -> Ctx(r, g, p, c).run() }

/** A mandatory harmful effect on one creature: [targets] tells the AI whom it could be pointed at. */
internal fun aimed(notes: String, targets: (CardLibrary, GameState, PlayerState) -> List<InPlayCard>, run: Ctx.() -> Unit): Effect =
    CustomEffect(notes, targets = targets) { r, g, p, c -> Ctx(r, g, p, c).run() }

/** Every creature still standing, for `targets`. */
internal fun standing(g: GameState): List<InPlayCard> = g.players.flatMap { it.creatures }.filter { it.damage < it.power }

/** keyteki `mostStat`: every creature tied for the highest power. */
internal fun mostPowerful(g: GameState): List<InPlayCard> =
    standing(g).let { all -> all.filter { it.power == all.maxOf { c -> c.power } } }

/** A board wipe defined by its victims: they are destroyed, and the AI can weigh both sides' losses. */
internal fun wipe(notes: String, victims: (GameState, PlayerState) -> List<InPlayCard>): Effect = CustomEffect(
    notes,
    removal = { g, p ->
        val hit = victims(g, p)
        RemovalSides(hit.any { it.controllerIndex != p.index },
            hit.any { it.controllerIndex == p.index })
    },
    run = { r, g, p, c -> Ctx(r, g, p, c).run { victims(g, p).forEach { destroy(it) } } },
    victims = victims
)

internal val anyCreatureSides: (GameState, PlayerState) -> RemovalSides =
    { g, p -> RemovalSides(g.opponent(p).creatures.isNotEmpty(), p.creatures.isNotEmpty()) }

internal fun CardDefinition.full(notes: String = "All effect sentences implemented") =
    fidelity(FidelityLevel.FULL, notes)

internal fun CardDefinition.partial(notes: String) = fidelity(FidelityLevel.PARTIAL, notes)

/** "Play/Reap:", "Fight/Reap:" and friends share one effect. */
internal fun CardDefinition.playFightReap(effect: Effect) {
    play(effect)
    fight(effect)
    reap(effect)
}

internal fun CardDefinition.fightReap(effect: Effect) {
    fight(effect)
    reap(effect)
}

internal fun CardDefinition.playReap(effect: Effect) {
    play(effect)
    reap(effect)
}

/** A custom reaction: [matches] filters the event, [run] handles it (read the event from `g.currentEvent`). */
internal fun CardDefinition.on(
    notes: String,
    matches: (GameState, PlayerState, InPlayCard, com.aember.analyzer.domain.engine.events.GameEvent) -> Boolean,
    run: Ctx.() -> Unit
) = reaction(notes, custom(notes, run), matches = matches)
