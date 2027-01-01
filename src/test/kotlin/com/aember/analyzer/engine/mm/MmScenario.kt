package com.aember.analyzer.engine.mm

import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.FightUse
import com.aember.analyzer.domain.engine.action.ReapUse
import com.aember.analyzer.domain.engine.action.UseCreatureAction
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.CardKey
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.Scenario

/*
 * Shared helpers for the Mass Mutation parity tests: the choices keyteki prompts for are queued before the
 * action that asks for them.
 */

private val library by lazy { CoreCardLibrary.create() }

fun PlayerState.creature(id: String): InPlayCard = creatures.single { it.cardId == id }
fun PlayerState.artifact(id: String): InPlayCard = artifacts.single { it.cardId == id }
fun PlayerState.board(): List<String> = creatures.map { it.cardId }

/** Uses the card's own "Action:". */
fun Scenario.action(id: String) = useAbility(id, library.scriptFor(id).actionAbilities().first { it != "Omni" })

fun Scenario.omni(id: String) = useAbility(id, "Omni")

/** Creature (and artifact) choices, by card id, in the order asked; returns what was offered each time. */
fun Scenario.picks(vararg ids: String): MutableList<List<String>> {
    val left = ids.toMutableList()
    val offered = mutableListOf<List<String>>()
    game.creaturePicker = { _, _, options: List<InPlayCard> ->
        offered += options.map { it.cardId }
        val want = left.removeFirstOrNull()
        options.firstOrNull { it.cardId == want }
    }
    return offered
}

/** Yes/no choices, in the order asked. */
fun Scenario.confirms(vararg answers: Boolean) {
    val left = answers.toMutableList()
    game.confirmChooser = { _, _ -> left.removeFirstOrNull() }
}

/** Card choices out of a list (hand, top of deck, discard ...), by card id, in the order asked. */
fun Scenario.chooses(vararg ids: String): MutableList<List<String>> {
    val left = ids.toMutableList()
    val offered = mutableListOf<List<String>>()
    game.cardChooser = { _, options ->
        offered += options.toList()
        left.removeFirstOrNull()?.let { listOf(options.indexOf(it)) }
    }
    return offered
}

private fun Scenario.uses(creature: InPlayCard) = ActionGenerator(library).generate(game)
    .filterIsInstance<UseCreatureAction>().filter { it.instanceId == creature.instanceId }

fun Scenario.canReap(creature: InPlayCard) = uses(creature).any { it.useType is ReapUse }

fun Scenario.canFight(creature: InPlayCard) = uses(creature).any { it.useType is FightUse }

/** Plays an upgrade from hand onto the first creature (either side, own first) with that card id. */
fun Scenario.attach(upgrade: String, creature: String, house: com.aember.analyzer.domain.model.House) {
    val host = (game.activePlayer().creatures + game.opponent().creatures).first { it.cardId == creature }
    play(upgrade, target = host.instanceId, house = house)
}

/** Cards the engine's action list would let the active player play. */
fun Scenario.playableCards(): List<String> = ActionGenerator(library).generate(game)
    .filterIsInstance<com.aember.analyzer.domain.engine.action.PlayCardAction>().map { it.cardId }.distinct()

/**
 * keyteki's `card.enhancements = [...]`: every copy of [cardId], in any zone or in play, carries [icons]
 * ("amber", "capture", "damage", "draw").
 */
fun Scenario.enhance(cardId: String, vararg icons: String) {
    val key = CardKey.of(cardId, icons.toList())
    game.players.forEach { player ->
        listOf(player.library, player.hand, player.discard, player.archives, player.purged).forEach { zone ->
            zone.replaceAll { if (CardKey.id(it) == cardId) key else it }
        }
        listOf(player.creatures, player.artifacts).forEach { line ->
            line.replaceAll { if (it.cardId == cardId) it.copy(key = key) else it }
        }
    }
}

/** A deck of fillers, so that draws and discards from the top do not reshuffle. */
val filler: Array<String> = Array(10) { "dust-pixie" }
