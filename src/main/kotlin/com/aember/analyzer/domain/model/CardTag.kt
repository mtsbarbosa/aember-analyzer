package com.aember.analyzer.domain.model

/**
 * What a card's text says, as the engine and the AI need it. Game code asks for these instead of reading the text.
 * A tag describes the printed card: whether it applies to the current board is the caller's question.
 */
enum class CardTag {
    /** Amber control that grows with what the opponent holds: worth keeping or finding. */
    /** An upgrade that takes control of its host (Collar of Subordination): it goes on the best enemy creature. */
    CONTROL_UPGRADE,
    SCALING_CONTROL,
    /** Amber control that can take 3 or more in one play or use: one level below [SCALING_CONTROL]. */
    GREAT_CONTROL,

    // Combos
    /** "Ready and fight with a neighboring creature". */
    READIES_NEIGHBOR,
    /** Returns a friendly Giant to hand, so a Giant beside it can be played again. */
    RETURNS_GIANT,
    /** Lets one card of another house be played this turn. */
    ALLOWS_OFF_HOUSE_PLAY,
    /** "Resolve the bonus icons of the next card you play an additional time" (Fission Bloom): it goes before that card. */
    REPEATS_ICONS,
    /** "Give control of a friendly creature to your opponent" (Exile): it costs the creature. */
    GIVES_CREATURE,
    /** An upgrade that destroys or cripples its wearer (Painmail): for enemy creatures. */
    HARMS_HOST,
    /** An upgrade that lets the wearer's opponent forge with the amber on it (Mole). */
    LENDS_HOST_AMBER,
    /** Its controller does not forge while it is in play (The Sting). */
    SKIPS_OWN_FORGE,
    /** Gains a counter each time its house is chosen and forges a key at four ([REDACTED]). */
    CHARGES_KEY,

    // Spread damage and damage-based destruction, bound by DamageComboPlanner. Set by hand.
    /** "SPREAD_DAMAGE=n": its Play ability deals n damage to each creature (or each other creature). */
    SPREAD_DAMAGE,
    /** The spread happens on Reap too, so a ready one on the board is a source. */
    SPREADS_ON_REAP,
    /** Destroys EVERY damaged creature: it waits for a spread source. */
    PAYOFF_EACH,
    /** Destroys ONE damaged creature. */
    PAYOFF_ONE,

    // Placement (Deploy lets a creature go inside the battleline). Set by hand.
    /** Destroyed while on a flank (Weasand): it needs a creature on each side. */
    DIES_ON_FLANK,
    /** A Deploy creature that gives its neighbors something or uses them: two neighbors beat one. */
    WANTS_NEIGHBORS,
    /** "Play: Archive each neighboring creature" (Code Monkey). */
    ARCHIVES_NEIGHBORS,
    /** Does something "in the center of your battleline" (Captain Val Jericho): creatures are placed around it. */
    WANTS_CENTER,
    /** Must give a creature power counters: with none of ours, an enemy one gets them. */
    FORCED_BUFF,
    /** "DEATH_PAYS=n": destroying it puts its owner n amber up (Brabble, the Fiends; Rad Penny comes back to steal). */
    DEATH_PAYS,
    /** "Destroyed: Forge a key" (Keyfrog): killing it while its owner can pay makes a key. */
    DEATH_FORGES,

    // Abilities the card has or grants
    /** A "Play:" ability on its own, not "Play/Fight:" and the like. */
    PLAY,
    /** A "Play/Fight:", "Play/Reap:" or "Play/Fight/Reap:" ability: the play effect happens again each time the card is replayed. */
    PLAY_COMBINED,
    /** The word "Play" anywhere. */
    MENTIONS_PLAY,
    REAP,
    FIGHT,
    ACTION,
    OMNI_SACRIFICE,
    /** An upgrade or card that grants a "Reap:" ability. */
    GRANTS_REAP,

    // Amber taken from the opponent. Those with a number say how much.
    STEALS,
    STEAL,
    PLAY_STEAL,
    CONDITIONAL_STEAL,
    STEAL_ALL_BUT,
    LEAVE_PLAY_OPPONENT_STEALS,
    CAPTURES,
    CAPTURE,
    PLAY_CAPTURE,
    /** Each amber the opponent would gain is captured instead. */
    CAPTURES_AMBER_GAINS,
    DRAINS_OPPONENT,
    OPPONENT_LOSES,
    /** A steal or capture that only follows a destroy, damage or "if you do". */
    CONDITIONAL_AMBER,
    /** Amber is written as the symbol. */
    AMBER_SYMBOL,
    /** Amber is written as a word; hardly any card does. */
    AMBER_WORD,

    // Keys
    BLOCKS_FORGE,
    KEY_COST,
    /**
     * A creature that restricts or taxes the opponent for as long as it is in play: killing it frees them. The number
     * is how much that is worth to them, set per card by paired A/B.
     */
    LOCKS_OPPONENT,
    /**
     * A creature that pays out amber for as long as it stays in play (Hunting Witch, Veylan Analyst): killing it stops
     * the income. The number is how much that is worth, set per card by paired A/B.
     */
    AMBER_ENGINE,
    /** "At the end of your turn, if this is not on a flank, archive a card" (Titan Librarian): it needs a creature on each side. */
    OFF_FLANK_ENGINE,
    /** "Reap: draw a card for each friendly Logos creature" (Professor Sutterkin): the creatures are played before it reaps. */
    REAP_DRAW_PER_CREATURE,
    SKIPS_FORGE,
    REDUCES_AMBER,

    // Acting on creatures and artifacts
    DESTROY,
    DESTROY_A_CREATURE,
    /** "Destroyed: Destroy each creature": killing it is a board wipe (Harbinger of Doom). */
    WIPES_ON_DEATH,
    /** "Instead of destroying it, ..." while another friendly creature is in play (Reassembling Automaton). */
    REBUILDS,
    DESTROY_ANOTHER_CREATURE,
    DESTROY_TOP_OF_OWN_DECK,
    DAMAGE_WORD,
    DEALS_DAMAGE,
    STUN,
    EXHAUST,
    READY,
    RETURN,
    RETURNS_CREATURE,
    RETURNS_ENEMY_CREATURE,
    PURGES_CREATURE,
    ARCHIVE,
    /** The "Play:" part acts against whoever it is pointed at, so replaying the card is bad for the other side. */
    HARMFUL_PLAY,
    /** Stops the opponent from fighting, using, playing, choosing or forging something. */
    LOCKOUT,

    // Cards, amber and chains of our own
    GAIN,
    GAINS_AMOUNT,
    PLAY_GAIN,
    DRAW,
    DISCARD,
    LOSE,
    CHAINS,
    DRAWS_PER_PLAY,
    PLAYS_TOP_CARD,
    SHUFFLES_OWN_HAND,

    // Worlds Collide mechanics
    /** The text exalts (puts 1 amber on a creature from the supply), by choice or not. */
    EXALTS,
    /**
     * Gets stronger or cheaper with amber on friendly creatures (+power per amber, spending it as if in the pool, key
     * discounts): every exalt is worth more while it is in play. Set by hand, the text varies.
     */
    EXALT_PAYOFF,
    /** Hurts a creature that holds amber (damage to it, taking it away): exalting into it is a risk. Set by hand. */
    EXALT_PUNISH,
    /** Taxes the opponent's keys by the cards in the owner's archives (Edai-Edie 4x4): the archive is worth keeping while it is in play. Set by hand. */
    ARCHIVE_TAX,
    /** Wards a creature (Ward). */
    GRANTS_WARD,
    /** Enrages a creature (it must fight if it can). */
    ENRAGES,

    // Keywords the text names, printed on the card or granted by it
    SKIRMISH_TEXT,
    HAZARDOUS_TEXT,
    ELUSIVE_TEXT,
    TAUNT_TEXT,
    ASSAULT_TEXT
}
