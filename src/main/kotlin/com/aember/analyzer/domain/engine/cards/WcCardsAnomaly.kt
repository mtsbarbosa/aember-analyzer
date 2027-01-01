package com.aember.analyzer.domain.engine.cards

import com.aember.analyzer.domain.model.CardKey
import com.aember.analyzer.domain.engine.dsl.*
import com.aember.analyzer.domain.engine.effects.HostCreatureScope
import com.aember.analyzer.domain.engine.effects.SelfScope
import com.aember.analyzer.domain.engine.effects.StaticEffect
import com.aember.analyzer.domain.engine.effects.StaticEffectKind
import com.aember.analyzer.domain.engine.model.Keyword
import com.aember.analyzer.domain.engine.events.CardLeftPlay
import com.aember.analyzer.domain.engine.events.CreatureReaped
import com.aember.analyzer.domain.engine.events.FightResolved
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.KeyColor
import com.aember.analyzer.domain.engine.model.Zone
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.House

/*
 * Worlds Collide cards of the anomaly list and the ones that needed new mechanics: invulnerable, graft, playing from the
 * opponent's hand and changing the active house. Cards under a card with graft are kept as "ownerIndex:cardId".
 */

/** The cards grafted onto [c], with their owner. */
private fun Ctx.grafted(): List<Pair<Int, String>> =
    c.beneathCardIds.map { it.substringBefore(':').toInt() to it.substringAfter(':') }

private fun Ctx.actionsInHand() = p.hand.filter { data(it)?.type == CardType.ACTION }

private fun Ctx.graft(cardId: String) {
    if (!p.hand.remove(cardId)) return
    c.beneathCardIds.add("${p.index}:$cardId")
    log("${p.name} grafts $cardId onto ${c.cardId}")
}

/** Resolves the play effect of a grafted action card for this player; the card stays grafted unless it removes itself. */
private fun Ctx.triggerGrafted(ownerIndex: Int, cardId: String) {
    val library = r.library ?: return
    if (g.playCopyDepth >= 5) return
    val virtual = InPlayCard(
        instanceId = c.instanceId,
        cardId = CardKey.id(cardId),
        key = cardId,
        ownerIndex = ownerIndex,
        controllerIndex = p.index,
        zone = Zone.PLAY_AREA,
        house = library.cardData(cardId, g.player(ownerIndex).deck)?.house ?: House.BROBNAR,
        type = CardType.ACTION
    )
    log("${p.name} triggers the play effect of $cardId grafted onto ${c.cardId}")
    g.playCopyDepth++
    library.scriptFor(cardId).onPlay(g, p, virtual)
    g.playCopyDepth--
    if (virtual.relocated) c.beneathCardIds.remove("$ownerIndex:$cardId")
}

/** Cards grafted onto a card that leaves play go to their owners' discard piles. */
private fun CardDefinition.dropsGraftedCards() {
    on("When this leaves play, discard the cards grafted onto it", { _, _, card, e ->
        e is CardLeftPlay && e.instanceId == card.instanceId && card.beneathCardIds.isNotEmpty()
    }) {
        grafted().forEach { (owner, id) -> g.player(owner).discard.add(id) }
        c.beneathCardIds.clear()
    }
}

private fun Ctx.archiveUpgrade(upgrade: InPlayCard) {
    val host = find(upgrade.hostId) ?: return
    if (!host.upgrades.remove(upgrade)) return
    g.player(upgrade.ownerIndex).archives.add(upgrade.key)
    log("${upgrade.cardId} is archived")
    r.announceLeftPlay(g, upgrade)
}

internal val wcAnomalyCards: List<Pair<String, CardDefinition>> = listOf(
    card("lateral-shift") {
        play(custom("Look at your opponent's hand and play a card from it") {
            val hand = opp.hand.toList()
            if (hand.isEmpty()) return@custom
            log("${p.name} looks at ${opp.name}'s hand: ${hand.joinToString()}")
            val bridge = g.playBridge ?: r.playBridge ?: return@custom
            val playable = hand.filter {
                (data(it)?.type != CardType.UPGRADE || all.isNotEmpty())
                        && bridge.canPlayByEffect(g, p, it)
            }
            if (playable.isEmpty()) return@custom
            val best = playable.indices.maxBy { playValue(playable[it]) }
            val id = playable[
                choose(playable) { listOf(best) }.firstOrNull()?.takeIf { it in playable.indices } ?: best]
            val host = if (data(id)?.type == CardType.UPGRADE) {
                pick("lateral-shift", all) {
                    mine.maxByOrNull { it.worth } ?: theirs.maxByOrNull { it.worth } }?.instanceId
                    ?: return@custom
            } else null
            opp.hand.remove(id)
            p.hand.add(id)
            bridge.playCardFromHand(g, p, id, host, opp.index)
        })
        full()
    },
    card("book-of-leq") {
        action("Reveal the top card of your deck", custom("Reveal the top card of your deck") {
            val top = p.library.firstOrNull()
            val house = top?.let { house(it) }
            if (top != null) log("${p.name} reveals $top")
            if (house != null && house != House.STAR_ALLIANCE) {
                p.activeHouse = house
                p.noActiveHouse = false
                log("${p.name}'s active house is now $house")
            } else {
                g.skipReadyAndDraw = true
                g.endPhaseRightNow = true
                log("${p.name}'s turn ends without readying or drawing")
            }
        })
        full()
    },
    card("ghostform") {
        persistent { addKeyword(Keyword.INVULNERABLE, scope = HostCreatureScope) }
        on("The host gains 'Fight/Reap: Archive Ghostform'", { _, _, card, e ->
            (e is CreatureReaped && e.instanceId == card.hostId)
                    || (e is FightResolved && e.attackerInstanceId == card.hostId && !e.attackerDestroyed)
        }) { archiveUpgrade(c) }
        full()
    },
    card("nizak-the-forgotten") {
        hooks { invulnerableWhileFighting = true }
        on("After an enemy creature is destroyed fighting Nizak, return it to its owner's hand", {
            _, _, card, e ->
                e is FightResolved && ((e.attackerInstanceId == card.instanceId && e.defenderDestroyed) ||
                    (e.defenderInstanceId == card.instanceId && e.attackerDestroyed))
        }) {
            val fight = g.currentEvent as? FightResolved ?: return@on
            val attacking = fight.attackerInstanceId == c.instanceId
            val owner = g.player(if (attacking) fight.defenderOwner else fight.attackerOwner)
            val id = if (attacking) fight.defenderCardId else fight.attackerCardId
            if (owner.discard.remove(id)) {
                owner.hand.add(id)
                log("$id returns to ${owner.name}'s hand")
            }
        }
        full()
    },
    card("infomancer") {
        play(custom("Graft an action card from your hand onto Infomancer") {
            val options = actionsInHand()
            if (options.isEmpty()) return@custom
            val best = options.indices.maxBy { playValue(options[it]) }
            graft(options[
                choose(options) { listOf(best) }
                    .firstOrNull()
                    ?.takeIf { it in options.indices } ?: best])
        })
        reap(custom("Trigger the play effect of an action card grafted onto Infomancer") {
            val under = grafted()
            if (under.isEmpty()) return@custom
            val ids = under.map { it.second }
            val best = ids.indices.maxBy { playValue(ids[it]) }
            val chosen = under[
                choose(ids) { listOf(best) }
                    .firstOrNull()
                    ?.takeIf { it in ids.indices } ?: best]
            triggerGrafted(chosen.first, chosen.second)
        })
        dropsGraftedCards()
        full()
    },
    card("memolith") {
        action("Graft an action card, or trigger a grafted one",
            custom("Graft an action card from your hand, or trigger a grafted one") {
            val under = grafted()
            val hand = actionsInHand()
            // The choice lists the hand's action cards first, then the grafted ones.
            val options = hand + under.map { it.second }
            if (options.isEmpty()) return@custom
            val best = if (under.isEmpty()) hand.indices.maxBy { playValue(hand[it]) }
            else hand.size + under.indices.maxBy { playValue(under[it].second) }
            val at =
                choose(options) { listOf(best) }
                    .firstOrNull()
                    ?.takeIf { it in options.indices }
                    ?: best
            if (at < hand.size)
                graft(hand[at])
            else
                under[at - hand.size].let {
                    triggerGrafted(it.first, it.second) }
        })
        dropsGraftedCards()
        full()
    }
)

/** The Red Baron, Kompsos Haruspex and Livia the Elder: key colors and abilities that take on extra triggers. */
internal val wcAbilityCards: List<Pair<String, CardDefinition>> = listOf(
    card("the-red-baron") {
        persistent {
            conditional(StaticEffect(
                StaticEffectKind.ADD_KEYWORD,
                scope = SelfScope,
                keyword = Keyword.ELUSIVE,
                amount = 1)) {
                g, self -> KeyColor.RED in g.player(1 - self.controllerIndex).forgedColors
            }
        }
        reap(custom("If your red key is forged, steal 1A") {
            if (KeyColor.RED in p.forgedColors) steal(1) })
        full()
    },
    card("kompsos-haruspex") {
        hooks { playAbilitiesAddReap = true }
        full()
    },
    card("creed-of-nurture") {
        omni(custom(
            "Sacrifice Creed of Nurture. " +
                    "Reveal a creature from your hand: a creature in play gains its text box this turn") {
            r.destroyArtifact(g, c)
            val inHand = p.hand.filter { data(it)?.type == CardType.CREATURE }
            val targets = mine + theirs
            if (inHand.isEmpty() || targets.isEmpty()) return@custom
            // Default: a text with a reap or fight ability, on our strongest ready creature.
            val best = inHand.indices.maxByOrNull { i ->
                val script = r.library!!.scriptFor(inHand[i])
                (if (script.hasReapAbility()) 2 else 0) + (data(inHand[i])?.keywords?.size ?: 0)
            }!!
            val revealed = inHand[choose(inHand) { listOf(best) }.firstOrNull() ?: best]
            val target = pick("creed-of-nurture", targets) {
                mine.filter { !it.exhausted }
                    .maxByOrNull { it.power }
                    ?: mine.maxByOrNull { it.power }
                    ?: theirs.minByOrNull { it.worth }
            } ?: return@custom
            val printed = data(revealed)!!
            if (target.traitsBeforeGainedText == null)
                target.traitsBeforeGainedText = target.traits
            target.traits = (target.traits + printed.traits.map { it.lowercase() }).distinct()
            printed.keywords.forEach { keyword ->
                val parts = keyword.lowercase().split(":")
                val amount = parts.getOrNull(1)?.toIntOrNull()
                val had =
                    target.grantedKeywordsThisTurn[parts[0]] ?: target.baseKeywords[parts[0]] ?: 0
                // numbered keywords (assault, hazardous) add up; the others are simply had
                target.grantedKeywordsThisTurn[parts[0]] = if (amount == null) 1 else had + amount
            }
            target.gainedText.add(revealed)
            log("${p.name} reveals $revealed: ${target.cardId} gains its text box this turn")
        })
        full()
    },
    card("livia-the-elder") {
        reap(custom(
            "You may exalt Livia the Elder: fight and reap effects are fight/reap effects this turn") {
            val others = mine.any { it !== c && !it.exhausted }
            if (!confirm("exalt", others)) return@custom
            exalt(c)
            p.fightReapShared = true
        })
        full()
    }
)
