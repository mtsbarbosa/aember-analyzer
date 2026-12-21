package com.aember.analyzer.domain.engine

import com.aember.analyzer.domain.engine.fidelity.CardFidelity
import com.aember.analyzer.domain.engine.fidelity.FidelityLevel
import com.aember.analyzer.domain.engine.effects.StaticEffect
import com.aember.analyzer.domain.engine.events.GameEvent
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState

/**
 * Implemented by every hand-ported card. Default implementations are no-ops so cards only
 * override the abilities they actually have.
 */
interface CardScript {

    fun onPlay(game: GameState, player: PlayerState, card: InPlayCard) {}

    fun onReap(game: GameState, player: PlayerState, card: InPlayCard) {}

    fun onFight(game: GameState, player: PlayerState, card: InPlayCard, target: InPlayCard) {}

    fun onBeforeFight(game: GameState, player: PlayerState, card: InPlayCard, target: InPlayCard) {}

    fun onAfterFight(game: GameState, player: PlayerState, card: InPlayCard, target: InPlayCard) {}

    /**
     * Static behaviors this card projects while in play (forge-step control,
     * forge-amber redirection, spendable captured amber).
     */
    fun staticBehaviors(): List<com.aember.analyzer.domain.engine.effects.StaticBehavior> = emptyList()

    /**
     * The house this card bans from the opponent's house choice while in play,
     * reading the house chosen when it was played (Restringuntus), or null.
     */
    fun bansHouseChoice(card: InPlayCard): com.aember.analyzer.domain.model.House? = null

    /**
     * Armageddon Cloak / Phoenix Heart: called when the host of this upgrade would be
     * destroyed. Return true when the destruction was replaced (the host stays alive);
     * the upgrade's own removal is handled inside the replacement.
     */
    fun replacesHostDestruction(): Boolean = false

    fun onHostWouldBeDestroyed(
        game: GameState,
        player: PlayerState,
        upgrade: InPlayCard,
        host: InPlayCard
    ): Boolean = false

    /**
     * Allows a card to modify the damage it deals during the normal fight damage step.
     * Called separately for attacker and defender damage; [fightTarget] is the creature
     * this card is fighting (Valdr: +2 damage against an enemy flank creature).
     */
    fun modifyFightDamage(
        isAttacker: Boolean,
        baseDamage: Int,
        game: com.aember.analyzer.domain.engine.model.GameState? = null,
        fightTarget: com.aember.analyzer.domain.engine.model.InPlayCard? = null
    ): Int = baseDamage

    /**
     * Static ability: if true, this creature enters play ready (e.g., Silvertooth).
     */
    fun cardEntersReady(): Boolean = false

    /** [cardEntersReady] for conditions that depend on the game (Alaka: a creature fought this turn; The Grim Reaper: haunted). */
    fun entersReadyNow(game: com.aember.analyzer.domain.engine.model.GameState, player: com.aember.analyzer.domain.engine.model.PlayerState): Boolean =
        cardEntersReady()

    /**
     * Static aura: if true, the first creature played by this controller each turn
     * enters play ready (e.g., Speed Sigil).
     */
    fun readiesFirstCreatureEachTurn(): Boolean = false

    /**
     * Static ability: if true, this creature enters play stunned.
     */
    fun cardEntersStunned(): Boolean = false

    /**
     * Static ability: if true, damage that would be dealt to a non-Specter neighbor is redirected to this card.
     */
    fun redirectsNeighborDamage(): Boolean = false

    /** The card was put into play by an effect, not played (Mimic Gel enters as a copy). */
    fun onPutIntoPlay(game: GameState, player: PlayerState, card: InPlayCard) {}

    /** Nizak: cannot be dealt damage or destroyed while fighting. */
    fun invulnerableWhileFighting(): Boolean = false

    /** Kompsos Haruspex: friendly creatures' play effects are play/reap effects. */
    fun playAbilitiesAddReap(): Boolean = false

    /** The play and fight abilities that a reap also triggers (Kompsos Haruspex, Livia the Elder). */
    fun onReapAlso(game: GameState, player: PlayerState, card: InPlayCard, play: Boolean, fight: Boolean) {}

    /** The reap and play abilities that a fight also triggers (Livia the Elder, with Kompsos Haruspex for play). */
    fun onFightAlso(game: GameState, player: PlayerState, card: InPlayCard, reap: Boolean, play: Boolean) {}

    /**
     * Static ability: if true, this creature ignores taunt targeting restrictions
     * and elusive when it is the attacker (Niffle Ape).
     */
    fun ignoresTauntAndElusiveWhenAttacking(): Boolean = false

    /**
     * Draw-phase modifier: while this card is in play controlled by a player, that
     * player's draw step refills their hand to [amount] additional cards (Mother: 1).
     */
    fun drawRefillBonus(): Int = 0

    /** "At the end of your 'ready cards' step, ..." (Greater Oxtet). */
    fun onReadyStepEnd(game: com.aember.analyzer.domain.engine.model.GameState, player: com.aember.analyzer.domain.engine.model.PlayerState, card: com.aember.analyzer.domain.engine.model.InPlayCard) = Unit

    /** Action abilities this card gives [target] (a creature of its controller), by id. */
    fun grantedActions(game: com.aember.analyzer.domain.engine.model.GameState, source: com.aember.analyzer.domain.engine.model.InPlayCard, target: com.aember.analyzer.domain.engine.model.InPlayCard): List<String> = emptyList()

    fun resolveGrantedAction(
        abilityId: String,
        game: com.aember.analyzer.domain.engine.model.GameState,
        player: com.aember.analyzer.domain.engine.model.PlayerState,
        source: com.aember.analyzer.domain.engine.model.InPlayCard,
        target: com.aember.analyzer.domain.engine.model.InPlayCard
    ) = Unit

    /**
     * "When your opponent would forge a key, ...": true cancels this forge (Keyforgery). May have effects
     * (it names a house, reveals a card and destroys itself).
     */
    fun interceptsForge(
        game: com.aember.analyzer.domain.engine.model.GameState,
        source: com.aember.analyzer.domain.engine.model.InPlayCard,
        payer: com.aember.analyzer.domain.engine.model.PlayerState
    ): Boolean = false

    /** [drawRefillBonus] when it depends on the board (Zenzizenzizenzic: while in the center). */
    fun drawRefillBonusFor(game: com.aember.analyzer.domain.engine.model.GameState, card: com.aember.analyzer.domain.engine.model.InPlayCard): Int =
        drawRefillBonus()

    /**
     * "Destroyed: instead of destroying this creature, ...": true when the script replaced the destruction (the creature
     * stays in play). Only called for creatures that would be destroyed, after ward.
     */
    fun selfWouldBeDestroyed(
        game: com.aember.analyzer.domain.engine.model.GameState,
        player: com.aember.analyzer.domain.engine.model.PlayerState,
        card: com.aember.analyzer.domain.engine.model.InPlayCard
    ): Boolean = false

    /**
     * Draw-phase modifier: while this card is in play controlled by a player, the
     * opponent's draw step refills their hand to [amount] fewer cards (Succubus: 1).
     */
    fun drawRefillOpponentPenalty(): Int = 0

    /**
     * Static ability: if true, amber gained by an opponent is captured by this card instead.
     */
    fun capturesOpponentAmberGains(): Boolean = false

    /** Gargantodon: every amber that would be stolen is captured by a creature of the active player instead. */
    fun stealsBecomeCaptures(): Boolean = false

    /** Static ability: amber an opponent would gain by reaping is captured by this creature instead. */
    fun capturesOpponentReapGains(): Boolean = false

    /** The card has a "Reap:" ability of its own (Replicator may only choose such a creature). */
    fun hasReapAbility(): Boolean = false

    /** The card has a "Play:" ability of its own, "Play/Fight/Reap:" ones included (Sci. Officer Morpheus). */
    fun hasPlayAbility(): Boolean = false

    /** Upgrade: the attached creature gains a "Reap:" ability (implemented as a reaction to its reap). */
    fun grantsReapAbility(): Boolean = false

    /**
     * Static ability: if true, neighboring friendly creatures are considered protected.
     * Used for placement decisions (e.g., Shadow Self, taunt creatures).
     */
    fun protectsNeighbors(): Boolean = false

    /**
     * Persistent static effects projected while this card is in play
     * (power/armor/keyword auras, key-cost modifiers). Evaluated by
     * [com.aember.analyzer.domain.engine.effects.EffectRegistry] after every
     * state change.
     */
    fun staticEffects(): List<StaticEffect> = emptyList()

    /**
     * Event reaction (Phase 2.2): invoked by the [com.aember.analyzer.domain.engine.events.EventBus]
     * for every game event while this card is in play. "Each time ..." /
     * "After ..." reactions belong here; own triggers keep using onPlay/onReap/...
     */
    fun onEvent(game: GameState, player: PlayerState, card: InPlayCard, event: GameEvent) {}

    /**
     * Turn-scoped subscription reactions granted by this card (used by the
     * `ActivateTurnReaction` effect, e.g. Looter Goblin, Loot the Bodies).
     */
    fun subscriptionReactions(card: InPlayCard): List<com.aember.analyzer.domain.engine.dsl.Reaction> = emptyList()

    /**
     * Use restrictions this card projects onto players while in play
     * (Phase 2.3: cannot-play, play limits, forced house, no-steal, may-play-house).
     */
    fun useRestrictions(): List<com.aember.analyzer.domain.engine.effects.UseRestriction> = emptyList()

    /**
     * Restrictions that apply to this card itself (cannot reap, usable as
     * active house, self-destruct conditions).
     */
    fun selfRestrictions(): List<com.aember.analyzer.domain.engine.effects.SelfRestriction> = emptyList()

    /**
     * Static replacement: when true, creatures destroyed while this card is in
     * play are purged instead of discarded (e.g., Annihilation Ritual).
     */
    fun purgesDestroyedCreatures(): Boolean = false

    /**
     * Static upgrade ability: if true, the attached creature goes to its owner's archives
     * instead of being destroyed (e.g., Biomatrix Backup).
     */
    fun archivesAttachedCreatureOnDestroyed(): Boolean = false

    fun onBeforeReap(game: GameState, player: PlayerState, card: InPlayCard) {}

    fun onAfterReap(game: GameState, player: PlayerState, card: InPlayCard) {}

    fun onDestroyed(game: GameState, player: PlayerState, card: InPlayCard) {}

    /**
     * Returns true if the card can legally be played from hand right now.
     */
    fun playable(game: GameState, player: PlayerState): Boolean = true

    fun actionAbilities(): List<String> = emptyList()

    fun resolveActionAbility(abilityId: String, game: GameState, player: PlayerState, card: InPlayCard) {}

    /** True when this card in play stops [payer] from forging a key right now (the key imps). */
    fun forbidsForge(game: GameState, card: InPlayCard, payer: PlayerState): Boolean = false

    /** Upgrade-granted "Destroyed:" ability; [player] controls the host. */
    fun onHostDestroyed(game: GameState, player: PlayerState, upgrade: InPlayCard, host: InPlayCard) {}

    /** "Destroyed:" ability this card grants to its neighbors (Archimedes). */
    fun onNeighborDestroyed(game: GameState, player: PlayerState, card: InPlayCard, neighbor: InPlayCard) {}

    /** Upgrade-granted "Fight:" ability. */
    fun onHostFight(game: GameState, player: PlayerState, upgrade: InPlayCard, host: InPlayCard) {}

    /** Poison that only applies against some targets (Spyyyder). */
    fun poisonWhenAttacking(game: GameState, target: InPlayCard): Boolean = false

    /** Static: a card of [type] played by [controller] enters play ready because of this card. */
    fun grantsEntersReady(card: InPlayCard, controller: PlayerState, type: com.aember.analyzer.domain.model.CardType): Boolean = false

    /** This creature's armor prevented [amount] damage. */
    fun onArmorPrevented(game: GameState, card: InPlayCard, amount: Int) {}

    /** Harmful upgrades, attached to an enemy creature. */
    fun targetsEnemyCreatures(): Boolean = false

    /**
     * The script this creature card runs while it is in play as an upgrade, for a card that "may be played as an upgrade instead of a
     * creature, with the text ..." (keyteki `canPlayAsUpgrade`); null for every other card.
     */
    fun upgradeMode(): CardScript? = null

    /** Po's Pixies: amber stolen or captured from the controller comes from the common supply. */
    fun paysFromSupply(): Boolean = false

    /** Draw-phase penalty that depends on the board (Streke). */
    fun drawRefillOpponentPenalty(game: GameState, card: InPlayCard): Int = drawRefillOpponentPenalty()

    fun fidelity(): CardFidelity = CardFidelity(level = FidelityLevel.VANILLA, notes = "No fidelity metadata")
}
