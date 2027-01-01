package com.aember.analyzer.domain.engine.cards

import com.aember.analyzer.domain.engine.events.EventBus
import com.aember.analyzer.domain.engine.events.UpgradeAttached
import com.aember.analyzer.domain.engine.dsl.*
import com.aember.analyzer.domain.engine.model.InPlayCard

/**
 * The nine Star Alliance blasters (keyteki `_BlasterCard`): the host gains "Fight/Reap: You may deal 2D to a creature, or
 * move this upgrade to the officer it is named for", and moving it onto (or playing it on) that officer pays a bonus.
 */
private fun CardDefinition.blaster(officerId: String, bonus: Ctx.() -> Unit) {
    // Attached to the officer when played: the bonus. (A blaster played on another creature does nothing yet.)
    play(custom("When attached to its officer, a bonus") {
        if (host?.cardId == officerId) bonus() })
    grantsReap = true
    val shoot: Ctx.() -> Unit = shoot@{
        val here = host
        if (!confirm("blaster-use", true)) return@shoot
        // keyteki: an optional choice between "Deal 2 damage" and "Move <blaster>"; the move needs an officer of the
        // right name that is not the host and does not carry this blaster, else it does nothing.
        val officers = mine.filter { it.cardId == officerId && c !in it.upgrades }
        val canMove = here != null && here.cardId != officerId && officers.isNotEmpty()
        if (confirm("blaster-move", canMove)) {
            val officer = if (canMove) pick("blaster-officer", officers) {
                officers.first() } else null
            if (here != null && officer != null) {
                here.upgrades.remove(c)
                c.hostId = officer.instanceId
                officer.upgrades.add(c)
                log("${c.cardId} is attached to ${officer.cardId}")
                r.library?.let { EventBus.emit(it, g, UpgradeAttached(p.index, officer.instanceId)) }
                bonus()
            }
        } else {
            pick("blaster", mine + theirs) {
                target(mandatory = false) }?.let { damage(it, 2) }
        }
    }
    on("Reap: you may deal 2D to a creature, or move the blaster to its officer", { _, _, card, e ->
        e is com.aember.analyzer.domain.engine.events.CreatureReaped && card.hostId == e.instanceId
    }, shoot)
    on("Fight: you may deal 2D to a creature, or move the blaster to its officer", { _, _, card, e ->
        e is com.aember.analyzer.domain.engine.events.FightResolved
                && card.hostId == e.attackerInstanceId && !e.attackerDestroyed
    }, shoot)
    full()
}

internal val wcBlasterCards: List<Pair<String, CardDefinition>> = listOf(
    card("kirby-s-blaster") { blaster("com-officer-kirby") { draw(2) } },
    card("qincan-s-blaster") {
        blaster("sci-officer-qincan") {
            // keyteki: "you may archive a creature in play", any creature of either side.
            if (all.isEmpty() || !confirm("qincan-s-blaster", true)) return@blaster
            val victim = pick("qincan-s-blaster", all) {
                theirs.maxByOrNull { it.worth } ?: all.minByOrNull { it.worth } } ?: return@blaster
            remove(victim, LeaveDestination.ARCHIVES, "archives")
        }
    },
    card("frane-s-blaster") {
        blaster("first-officer-frane") {
            val frane = host ?: return@blaster
            if (frane.capturedAmber > 0) {
                log("${frane.capturedAmber} amber moves from ${frane.cardId} to ${g.activePlayer().name}'s pool")
                g.activePlayer().amber += frane.capturedAmber
                frane.capturedAmber = 0
            }
        }
    },
    card("ingram-s-blaster") {
        blaster("medic-ingram") {
            // keyteki: not optional, any creature; only a damaged one is changed.
            pick("ingram-s-blaster", mine + theirs) {
                mine.filter { it.damage > 0 }
                    .maxByOrNull { it.damage } }
                ?.takeIf { it.damage > 0 }
                ?.let {
                    it.damage = 0
                    log("${it.cardId} is fully healed")
                }
        }
    },
    card("molina-s-blaster") {
        blaster("armsmaster-molina") {
            if (confirm("molina-s-blaster", true))
                pick("molina-s-blaster", mine + theirs) {
                    target(mandatory = false) }
                    ?.let { damage(it, 3) }
        }
    },
    card("garcia-s-blaster") { blaster("sensor-chief-garcia") { steal(1) } },
    card("walls--blaster") {
        blaster("chief-engineer-walls") {
            // keyteki: stun exactly one creature (either side) per upgrade on Chief Engineer Walls.
            val n = minOf(host?.upgrades?.size ?: 0, all.size)
            val chosen = mutableListOf<InPlayCard>()
            repeat(n) {
                val left = all.filter { it !in chosen }
                val next = pick("walls-blaster", left) {
                    left.filter { it.controllerIndex != p.index && !it.stun }
                        .maxByOrNull { it.worth }
                        ?: left.filter { it.controllerIndex != p.index }
                               .maxByOrNull { it.worth }
                               ?: left.minByOrNull { it.worth }
                } ?: return@repeat
                chosen += next
            }
            chosen.forEach { it.stun = true; log("${it.cardId} is stunned") }
        }
    },
    card("chan-s-blaster") {
        blaster("commander-chan") {
            if (confirm("chan-s-blaster", true))
                useReady(mine.filter { it !== host }) } },
    card("khrkhar-s-blaster") {
        blaster("lieutenant-khrkhar") {
            host?.let { ward(it) } } }
)
