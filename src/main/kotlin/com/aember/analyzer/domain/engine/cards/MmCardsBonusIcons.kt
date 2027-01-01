package com.aember.analyzer.domain.engine.cards

import com.aember.analyzer.domain.engine.dsl.*
import com.aember.analyzer.domain.engine.events.BonusIconResolved
import com.aember.analyzer.domain.engine.events.CardPlayed
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.model.BonusIcon
import com.aember.analyzer.domain.model.CardType

/** Mass Mutation: the cards that change, read or resolve bonus icons. */

/** The bonus icons of the copy [key]. */
private fun Ctx.icons(key: String): List<BonusIcon> = r.library?.bonusIcons(key).orEmpty()

/** The bonus icons of a card in play: a copy (Mimic Gel) has the copied card's. */
private fun Ctx.icons(card: InPlayCard): List<BonusIcon> = icons(card.copiedKey ?: card.key)

/** "Resolve its bonus icons as if you had played it." */
private fun Ctx.resolveIconsOf(key: String) = r.resolveBonusIcons(g, p, icons(key), c)

/** Adaptoid's choice for the rest of the turn. */
private fun Ctx.adapt() {
    val options = listOf("armor", "assault", "fight-steal")
    // by default the steal while there is something to take, else armor
    val gained = options[chooseIndex(options) { if (opp.amber > 0) 2 else 0 }]
    when (gained) {
        "armor" -> {
            c.armorBonusThisTurn += 2
            c.armor += 2
        }
        "assault" -> c.grantedKeywordsThisTurn.merge("assault", 2, Int::plus)
        // counted with the granted keywords, which end with the turn
        else -> c.grantedKeywordsThisTurn.merge(gained, 1, Int::plus)
    }
    log("${c.cardId} gains $gained for the rest of the turn")
}

internal val mmBonusIconCards: List<Pair<String, CardDefinition>> = listOf(
    // Logos
    card("adaptoid") {
        on("After you play a card with a bonus icon, choose +2 armor, assault 2 or \"Fight: Steal 1A\"", { _, p, _, e ->
            e is CardPlayed && e.playerIndex == p.index && e.icons > 0
        }) { adapt() }
        fight(custom("Each \"Fight: Steal 1A\" gained this turn") {
            repeat(c.grantedKeywordsThisTurn["fight-steal"] ?: 0) { steal(1) }
        })
        full()
    },
    card("chronus") {
        on("After you resolve a draw bonus icon, you may archive a card", { _, p, _, e ->
            e is BonusIconResolved && e.icon == BonusIcon.DRAW && e.playerIndex == p.index
        }) { if (p.hand.isNotEmpty() && confirm("chronus", true)) archiveChosen(1) }
        full()
    },
    card("fission-bloom") {
        action("Resolve the bonus icons of the next card you play this turn an additional time", custom(
            "The next card played resolves its bonus icons again") { p.nextPlayIconRepeats++ })
        full()
    },
    // Untamed
    card("wild-bounty") {
        play(custom("Resolve the bonus icons of the next card you play this turn an additional time") {
            p.nextPlayIconRepeats++
        })
        full()
    },
    card("reclaimed-by-nature") {
        play(custom("Purge an artifact. Resolve its bonus icons as if you had played it") {
            val artifacts = g.players.flatMap { it.artifacts }.filter { it !== c }
            // by default the best enemy artifact, else our own with the most icons
            val target = pick("reclaimed-by-nature", artifacts) {
                artifacts.filter { it.controllerIndex == opp.index }
                    .maxByOrNull { icons(it).size * 2 + playValue(it.cardId) }
                    ?: artifacts.maxByOrNull { icons(it).size }
            } ?: return@custom
            val key = target.copiedKey ?: target.key
            remove(target, LeaveDestination.PURGED, "is purged")
            resolveIconsOf(key)
        })
        full()
    },
    // Saurian
    card("amphora-captura") {
        hooks { bonusIconReplacement = { BonusIcon.CAPTURE } }
        full()
    },
    // Sanctum
    card("scrivener-favian") {
        hooks { bonusIconReplacement = { icon -> BonusIcon.STEAL.takeIf { icon == BonusIcon.CAPTURE } } }
        full()
    },
    card("master-of-the-grey") {
        hooks { blocksOpponentBonusIcons = true }
        full()
    },
    // Star Alliance
    card("ensign-el-samra") {
        action("Reveal a card from your hand. Resolve its bonus icons as if you had played it", custom(
            "Resolve the bonus icons of a card in hand") {
            if (p.hand.isEmpty()) return@custom
            val hand = p.hand.toList()
            val key = hand[chooseIndex(hand) { hand.indices.maxBy { icons(hand[it]).size } }]
            log("${p.name} reveals ${data(key)?.id}")
            resolveIconsOf(key)
        })
        full()
    },
    card("lcdr-trigon") {
        reap(custom("Discard the top card of your deck and resolve its bonus icons") {
            val key = p.library.removeFirstOrNull() ?: return@custom
            p.discard.add(key)
            log("${p.name} discards ${data(key)?.id} from the top of their deck")
            resolveIconsOf(key)
        })
        full()
    },
    // Dis
    card("maleficorn") {
        on("After an enemy creature is dealt damage by a damage bonus icon, deal 1D to it", { g, p, _, e ->
            e is BonusIconResolved && g.opponent(p).creatures.any { it.instanceId == e.damagedInstanceId }
        }) {
            val event = g.currentEvent as? BonusIconResolved ?: return@on
            val target = theirs.firstOrNull { it.instanceId == event.damagedInstanceId } ?: return@on
            damage(target, 1)
        }
        full()
    },
    card("mindfire") {
        play(custom("Your opponent discards a random card. Steal 1A for each bonus icon on it") {
            if (opp.hand.isEmpty()) return@custom
            val key = opp.hand[g.rng.nextInt(opp.hand.size)]
            discardFromHand(key, opp)
            val amount = icons(key).size
            if (amount > 0) steal(amount)
        })
        full()
    },
    card("wail-of-the-damned") {
        play(removal("Destroy a creature with no bonus icons", anyCreatureSides,
            targets = { library, g, _ -> standing(g).filter { library.bonusIcons(it.copiedKey ?: it.key).isEmpty() } }) {
            val options = all.filter { it.type == CardType.CREATURE && icons(it).isEmpty() }
            val target = pick("wail-of-the-damned", options) {
                options.filter { it.controllerIndex == opp.index }.maxByOrNull { it.worth }
                    ?: options.cheapestFirst().firstOrNull()
            } ?: return@removal
            destroy(target)
        })
        full()
    }
)
