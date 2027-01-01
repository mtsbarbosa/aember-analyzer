package com.aember.analyzer.domain.engine.cards

import com.aember.analyzer.domain.engine.events.CreatureDestroyed
import com.aember.analyzer.domain.ai.RemovalSides
import com.aember.analyzer.domain.engine.dsl.*
import com.aember.analyzer.domain.engine.effects.HostCreatureScope
import com.aember.analyzer.domain.engine.effects.PayerScope
import com.aember.analyzer.domain.engine.events.CreatureReaped
import com.aember.analyzer.domain.engine.events.AssaultKill
import com.aember.analyzer.domain.engine.events.FightDeclared
import com.aember.analyzer.domain.engine.events.FightResolved
import com.aember.analyzer.domain.engine.events.HouseChosen
import com.aember.analyzer.domain.engine.events.TurnStarted
import com.aember.analyzer.domain.engine.events.CreatureEnteredPlay
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.engine.model.TypedNonHousePlay
import com.aember.analyzer.domain.model.CardTag
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.House

/** Worlds Collide, batch B9: the simple cards that were left over from the house batches. */

private val allTypes = setOf(CardType.CREATURE, CardType.ARTIFACT, CardType.UPGRADE, CardType.ACTION)

private fun Ctx.bane(trait: String) {
    val pool = (mine + theirs).filter { it.has(trait) }
    pick("bane", pool) {
        pool
            .filter { it.controllerIndex != p.index }
            .maxByOrNull { it.worth }
            ?: pool.minByOrNull { it.worth } }
    ?.let { destroy(it) }
}

/**
 * Makes Mimic Gel the copy it enters play as; returns the copied card's id and the key its bonus icons are read
 * from, or null when there is nothing to copy.
 */
private fun Ctx.copyAsEnters(asPlayed: Boolean): Pair<String, String>? {
    val others = (mine + theirs).filter { it !== c }
    // by default not an Alpha creature the gel would have to go back to hand for
    val target = pick("mimic-gel", others) {
        others.filter {
            !asPlayed
                    || g.actionsThisPhase == 0
                    || data(it.copyOf ?: it.cardId)
                        ?.keywords
                        ?.none { k -> k.startsWith("alpha") } != false }
            .maxByOrNull { it.worth }
            ?: others.maxByOrNull { it.worth }
    } ?: return null
    val copyId = target.copyOf ?: target.cardId
    val printed = data(copyId) ?: return null
    c.copyOf = copyId
    // an artifact that is a creature right now (Auto-Legionary) is copied with the power it has as a creature
    c.basePower = if (printed.type == CardType.CREATURE) printed.power ?: 0 else target.basePower
    c.power = c.basePower
    c.baseArmor = printed.armor ?: 0
    c.armor = c.baseArmor
    c.traits = printed.traits.map { it.lowercase() }
    // the printed keywords of the copied card, not the ones its upgrades or effects granted it
    c.baseKeywords = (r.library?.cardData(copyId)?.keywords ?: emptyList()).associate { k ->
        val parts = k.lowercase().split(":")
        parts[0] to (parts.getOrNull(1)?.toIntOrNull() ?: 1)
    }
    c.keywords = c.baseKeywords
    c.house = House.LOGOS
    c.baseHouse = House.LOGOS
    val copied = r.library?.scriptFor(copyId)
    // the copied card's enters-play statics (stunned, ready) apply to the copy as it enters
    if (copied?.cardEntersStunned() == true) c.stun = true
    if (copied?.cardEntersReady() == true) c.exhausted = false
    log("${c.cardId} copies $copyId")
    // a copy of a copy has lost which enhancements the first card carried
    return copyId to (if (target.copyOf == null) target.key else copyId)
}

internal val wcMoreCards: List<Pair<String, CardDefinition>> = listOf(
    card("draining-touch") {
        play(removal("Destroy a creature with no A on it", anyCreatureSides,
            targets = { _, g, _ -> standing(g).filter { it.capturedAmber == 0 } }) {
            val pool = (mine + theirs).filter { it.capturedAmber == 0 }
            pick("draining-touch", pool) {
                pool
                    .filter { it.controllerIndex != p.index }
                    .maxByOrNull { it.worth }
                    ?: pool.minByOrNull { it.worth } }
            ?.let { destroy(it) }
        })
        full()
    },
    card("giants--bane") { play(removal("Destroy a Giant creature", anyCreatureSides,
        targets = { _, g, _ -> standing(g).filter { it.has("giant") } }) {
        bane("giant") }); full() },
    card("humans--bane") { play(removal("Destroy a Human creature", anyCreatureSides,
        targets = { _, g, _ -> standing(g).filter { it.has("human") } }) {
        bane("human") }); full() },
    card("greater-oxtet") {
        hooks {
            onReadyStepEnd = { r, g, player, card ->
                // keyteki: the player chooses the card to purge; by default the least valuable one
                val id = g.cardChooser?.invoke(card.cardId, player.hand.toList())
                    ?.firstOrNull()
                    ?.let { player.hand.getOrNull(it) }
                    ?: player.hand.minByOrNull { ctxValue(r, g, player, it) }
                if (id != null) {
                    player.hand.remove(id)
                    player.purged.add(id)
                    card.basePower += 2
                    card.power += 2
                    card.powerCounters += 2
                    g.log("${player.name} purges $id from their hand and ${card.cardId} gets two +1 power counters")
                }
            }
        }
        full()
    },
    card("sow-salt") {
        play(custom("Until the start of your next turn, creatures cannot be used to reap") {
            g.noReapUntilTurnOf = p.index })
        full()
    },
    card("draco-praeco") {
        reap(custom("You may exalt Draco Praeco. " +
                "If you do, choose a house. Enrage each creature of that house") {
            val gain = (mine + theirs).groupBy { it.house }.mapValues {
                (_, list) ->
                list.count { it.controllerIndex != p.index } - list.count { it.controllerIndex == p.index } }
            val best = gain.maxByOrNull { it.value } ?: return@custom
            if (!confirm("exalt", best.value > 0)) return@custom
            exalt(c)
            val houses = (mine + theirs).map { it.house }.distinct()
            if (houses.isEmpty()) return@custom
            val named = choose(houses.map { it.name }) {
                    listOf(houses.indexOf(best.key).coerceAtLeast(0)) }
                .firstOrNull()
                ?.let { houses.getOrNull(it) }
                ?: best.key
            (mine + theirs)
                .filter { it.house == named }
                .forEach { enrage(it) }
        })
        full()
    },
    card("imperial-road") {
        omni(custom("Play a Saurian creature. That creature enters play stunned") {
            val options =
                p.hand.filter { house(it) == House.SAURIAN && data(it)?.type == CardType.CREATURE }
            if (options.isEmpty()) return@custom
            val id = choose(options) {
                listOf(options.indexOf(options.maxByOrNull { playValue(it) }))
            }.firstOrNull()
                ?.let { options.getOrNull(it) }
                ?: return@custom
            // it is stunned as it enters, before its Play ability (keyteki entersPlayStunned)
            p.nextCreatureEntersStunned = true
            p.hand.remove(id) // playNow takes a card already out of its zone
            playNow(id)
            p.nextCreatureEntersStunned = false
        })
        full()
    },
    card("favor-of-rex") {
        play(custom("Trigger the play effect of a creature as if you had just played it") {
            // keyteki: any creature of either side; its Play: effect resolves for the player of Favor of Rex.
            val pool = (mine + theirs).filter { data(it.cardId)?.tags?.contains(CardTag.PLAY) == true }
            val pick = pick("favor-of-rex", all) {
                pool.filter { it.controllerIndex == p.index }.maxByOrNull { playValue(it.cardId) } } ?: return@custom
            r.library?.scriptOf(pick)?.onPlay(g, p, pick)
        })
        full()
    },
    card("special-agent-fingers") {
        action("Steal 1A", custom("Steal 1A") { steal(1) })
        full()
    },
    card("operations-officer-yshi") {
        on("Each neighbor gains Fight/Reap: Capture 1A (reap)", {
            _, _, _, e -> e is CreatureReaped }) {
            val ev = g.currentEvent as? CreatureReaped ?: return@on
            find(ev.instanceId)?.takeIf { it in neighbors(c)
                    && it.controllerIndex == p.index }?.let { capture(it, 1) }
        }
        on("Each neighbor gains Fight/Reap: Capture 1A (fight)", {
            _, _, _, e -> e is FightResolved && !e.attackerDestroyed }) {
            val ev = g.currentEvent as? FightResolved ?: return@on
            find(ev.attackerInstanceId)
                ?.takeIf { it in neighbors(c) && it.controllerIndex == p.index }
                ?.let { capture(it, 1) }
        }
        full()
    },
    card("plasma-nozzle") {
        on("This creature gains Before Fight: Deal 2D to the attacked creature, with 2D splash", {
            _, _, card, e ->
            e is FightDeclared && card.hostId == e.attackerInstanceId
        }) {
            val ev = g.currentEvent as? FightDeclared ?: return@on
            find(ev.defenderInstanceId)?.let { damage(it, 2, splash = 2) }
        }
        full()
    },
    card("fyre-breath") {
        persistent { modifyPower(HostCreatureScope) { _, _ -> 3 } }
        on("This creature gains Before Fight: Deal 2D to each neighbor of the creature it fights", {
            _, _, card, e ->
            e is FightDeclared && card.hostId == e.attackerInstanceId
        }) {
            val ev = g.currentEvent as? FightDeclared ?: return@on
            find(ev.defenderInstanceId)?.let {
                target ->
                    neighbors(target)
                        .toList()
                        .forEach { damage(it, 2) } }
        }
        full()
    },
    card("mbertracker") {
        play(removal("Deal 2D to each enemy creature with A on it, ignoring armor", {
            g, p -> RemovalSides(g.opponent(p).creatures.any { it.capturedAmber > 0 }, false) }) {
            theirs
                .filter { it.capturedAmber > 0 }
                .toList()
                .forEach { damage(it, 2, ignoreArmor = true) }
        })
        full()
    },
    card("tachyon-pulse") {
        play(custom("Destroy each artifact. Exhaust each creature with an upgrade") {
            (p.artifacts + opp.artifacts).toList().forEach { r.destroyArtifact(g, it) }
            (p.creatures + opp.creatures).filter { it.upgrades.isNotEmpty() }.forEach { it.exhausted = true }
        })
        full()
    },
    card("captain-val-jericho") {
        on("During your turn, if in the center of your battleline, " +
                "you may play one card that is not of the active house", { g, p, card, e ->
            g.activePlayerIndex == p.index &&
                ((e is HouseChosen && e.playerIndex == p.index)
                    || (e is CreatureEnteredPlay && e.instanceId == card.instanceId))
        }) {
            val active = p.activeHouse ?: return@on
            if (p.typedNonHousePlays.any { it.source == c.instanceId }) return@on
            val self = c
            val line = p.creatures
            p.typedNonHousePlays += TypedNonHousePlay(active, allTypes, source = self.instanceId, live = {
                line.size % 2 == 1 && line.getOrNull(line.size / 2) === self
            })
        }
        full()
    },
    card("cxo-taber") {
        fightReap(custom("You may play or use one non-Star Alliance card this turn") {
            p.typedNonHousePlays += TypedNonHousePlay(House.STAR_ALLIANCE, allTypes, allowsUse = true)
        })
        full()
    },
    card("disruption-field") {
        grantsReap = true
        persistent {
            modifyKeyCostDynamic(PayerScope.OPPONENT_OF_CONTROLLER) { _, self -> self.counters["disruption"] ?: 0 } }
        on("This creature gains Fight/Reap: Put a disruption counter on Disruption Field (reap)", {
            _, _, card, e ->
            e is CreatureReaped && card.hostId == e.instanceId
        }) { c.counters["disruption"] = (c.counters["disruption"] ?: 0) + 1 }
        on("This creature gains Fight/Reap: Put a disruption counter on Disruption Field (fight)", {
            _, _, card, e ->
            e is FightResolved && card.hostId == e.attackerInstanceId && !e.attackerDestroyed
        }) { c.counters["disruption"] = (c.counters["disruption"] ?: 0) + 1 }
        full()
    },
    card("general-order-24") {
        on("At the start of each player's turn, they choose a creature they control and " +
                "destroy each creature of its house", { _, _, _, e -> e is TurnStarted }) {
            val who = g.player((g.currentEvent as? TurnStarted)?.playerIndex ?: return@on)
            if (who.creatures.isEmpty()) { r.destroyArtifact(g, c); return@on }
            val other = g.opponent(who)
            fun worthOf(list: List<InPlayCard>) = list.sumOf { it.worth }
            // the player whose turn it is choosing
            val pick = pick("general-order-24", who.creatures.toList()) {
                who.creatures.maxByOrNull { choice ->
                    worthOf(other.creatures.filter { it.house == choice.house }) - worthOf(
                        who.creatures.filter { it.house == choice.house })
                }
            } ?: return@on
            // at the start of the turn nothing runs a state check before the house is chosen: destroy them now
            val doomed = (who.creatures + other.creatures).filter { it.house == pick.house }
            (g.playBridge ?: r.playBridge)
                ?.destroyNow(g, doomed)
                ?: doomed.forEach { destroy(it) }
        }
        full()
    },
    card("techivore-pulpate") {
        on("After a player chooses an active house, destroy each artifact of that house", {
            _, _, _, e -> e is HouseChosen }) {
            val chosen = g.currentEvent as? HouseChosen ?: return@on
            (p.artifacts + opp.artifacts)
                .filter { house(it.cardId, g.player(it.ownerIndex)) == chosen.house }
                .toList()
                .forEach { r.destroyArtifact(g, it) }
        }
        full()
    },
    card("skll") {
        on("After an enemy creature is destroyed by Skoll's assault damage, " +
                "give a friendly creature a +1 power counter", { _, _, card, e ->
            e is AssaultKill && e.attackerInstanceId == card.instanceId
        }) {
            pick("skoll", mine) { mine.maxByOrNull { it.power } }
                ?.let { addPower(it, 1) }
        }
        full()
    },
    card("we-can-all-win") {
        play(custom("Each player's keys cost 2A less until the end of your next turn") {
            g.keyDiscount = 2
            g.keyDiscountOwner = p.index
            g.keyDiscountOwnerTurnStarted = false
        })
        full()
    },
    card("united-action") {
        play(custom(
            "For the remainder of the turn, you may play cards of any house you have a card in play. " +
                    "You cannot use cards this turn") {
            p.playsHousesInPlayThisTurn = true
            p.cannotUseCardsNextTurn = true
        })
        full()
    },
    card("diplo-macy") {
        play(custom("Until the start of your next turn, each creature gains Before Fight: " +
                "Exalt this creature") {
            g.exaltBeforeFightUntilTurnOf = p.index
        })
        full()
    },
    card("gargantodon") {
        entersPlayStunned()
        hooks {
            stealsBecomeCaptures = true
            fightDamage = { _, base, _, _ -> minOf(base, 4) }
        }
        full()
    },
    card("the-colosseum") {
        on("After an enemy creature is destroyed while fighting, " +
                "put a glory counter on The Colosseum", { _, p, _, e ->
            e is CreatureDestroyed && e.destroyedFighting && e.controllerIndex != p.index
        }) { c.counters["glory"] = (c.counters["glory"] ?: 0) + 1 }
        omni(custom("If there are 6 or more glory counters, remove 6 and forge a key at current cost") {
            val glory = c.counters["glory"] ?: 0
            if (glory < 6) return@custom
            c.counters["glory"] = glory - 6
            r.resolveInternal(g, p, c, ForgeKey())
        })
        full()
    },
    card("gebuk") {
        destroyed(custom("Discard the top card of your deck. " +
                "If it is a creature, put it into play in Gebuk's position") {
            val index = p.creatures.indexOf(c).coerceAtLeast(0)
            val top = p.library.firstOrNull() ?: return@custom
            p.library.removeAt(0)
            p.discard.add(top)
            log("${p.name} discards $top from the top of their deck")
            if (data(top)?.type != CardType.CREATURE) return@custom
            p.discard.remove(top)
            if (putIntoPlay(top, index) == null) p.discard.add(top)
        })
        full()
    },
    card("mimic-gel") {
        hooks {
            takesCopiedBonusIcons = true
            playable = { g, _ -> g.players.any { it.creatures.isNotEmpty() } }
            // put into play by an effect (Gebuk): it still enters as a copy, but nothing is played
            onPutIntoPlay = { r, g, p, c -> Ctx(r, g, p, c).copyAsEnters(asPlayed = false) }
        }
        play(custom("Enters play as a copy of another creature in play, " +
                "except it belongs to house Logos") {
            val (copyId, iconKey) = copyAsEnters(asPlayed = true) ?: return@custom
            // an Alpha creature copied later than the first play sends the gel back to hand
            if ("alpha" in c.baseKeywords && g.actionsThisPhase > 0) {
                if (p.creatures.remove(c)) {
                    g.player(c.ownerIndex).hand.add(c.key)
                    c.relocated = true
                    log("${c.cardId} returns to hand: its copy has Alpha")
                }
                return@custom
            }
            // a copy with deploy may go anywhere in the battleline
            if ("deploy" in c.baseKeywords && c in p.creatures && p.creatures.size > 2) {
                val current = p.creatures.indexOf(c)
                val position =
                    choose(p.creatures.indices.map { "position $it" }) {
                        listOf(current) }.firstOrNull() ?: current
                p.creatures.remove(c)
                p.creatures.add(position.coerceIn(0, p.creatures.size), c)
            }
            // a copied Omega keyword ends the main phase as the copy enters
            if ("omega" in c.baseKeywords) { g.endPhaseRightNow = true; log("Omega ends the main phase") }
            // keyteki's copy has the copied card's bonus icons when it is played
            val repeats = p.nextPlayIconRepeats
            p.nextPlayIconRepeats = 0
            c.copiedKey = iconKey
            r.resolveBonusIcons(g, p, r.library?.bonusIcons(iconKey).orEmpty(), c, repeats)
            if (c in p.creatures) r.library?.scriptFor(copyId)?.onPlay(g, p, c)
        })
        full("Not modelled: the \"Mimic Gel as X\" name, and copies of later-set creatures (gigantic, token)")
    },
    card("auto-legionary") {
        restrictions { selfUsableAsActiveHouse() }
        action("Put Auto-Legionary on a flank of your battleline. " +
                "While there, it is a creature with 5 power and belongs to all houses", custom(
            "Becomes a 5-power creature on a flank") {
            // keyteki: only its controller's own use moves it (borrowed through Nexus it is merely exhausted).
            if (c.type != CardType.ARTIFACT || c.ownerIndex != p.index) return@custom
            p.artifacts.remove(c)
            c.type = CardType.CREATURE
            c.basePower = 5
            c.power = 5
            val rightDefault =
                p.creatures
                    .firstOrNull()
                    ?.let { it.worth > (p.creatures.lastOrNull()?.worth ?: 0) } == true
            val right = confirm("flank-right", rightDefault)
            p.creatures.add(if (right) p.creatures.size else 0, c)
            log("${c.cardId} becomes a 5-power creature on a flank")
        })
        full()
    },
    card("sci-officer-morpheus") {
        on("After you play a creature with a play effect, " +
                "trigger its play effect an additional time", { _, p, _, e ->
            e is CreatureEnteredPlay && e.played && e.playerIndex == p.index
        }) {
            val ev = g.currentEvent as? CreatureEnteredPlay ?: return@on
            val entered = find(ev.instanceId) ?: return@on
            val script = r.library?.scriptOf(entered) ?: return@on
            // keyteki: any Play ability, whatever else the card does (the PLAY tag leaves out "Play/Reap:" cards)
            if (entered !== c &&
                (script.hasPlayAbility() || data(entered.cardId)?.tags?.contains(CardTag.PLAY) == true))
                script.onPlay(g, p, entered)
        }
        full()
    }
)

private fun ctxValue(r: EffectResolver, g: GameState, player: PlayerState, id: String): Int =
    Ctx(r, g, player, player.creatures.first()).playValue(id)
