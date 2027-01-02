package com.aember.analyzer.engine.support

import com.aember.analyzer.domain.model.CardTag
import com.aember.analyzer.domain.model.CardTags

/**
 * The one place that reads card text to classify it. It drafts `catalog/card-tags.txt` lines for new cards and
 * checks the file against the text. When a new set words something in a new way, teach it here and tag the cards.
 */
object CardTagSuggester {

    private class Rule(val tag: CardTag, val words: (text: String, lower: String) -> String?)

    private fun has(tag: CardTag, test: (text: String, lower: String) -> Boolean) =
        Rule(tag) { text, lower -> if (test(text, lower)) tag.name else null }

    private fun word(tag: CardTag, word: String) = has(tag) { _, lower -> word in lower }

    private fun matches(tag: CardTag, pattern: String) = Regex(pattern).let { regex ->
        has(tag) { _, lower -> regex.containsMatchIn(lower) }
    }

    /** The number is the first group, matched against the lower-case text. */
    private fun counted(tag: CardTag, pattern: String) = Regex(pattern).let { regex ->
        Rule(tag) { _, lower -> regex.find(lower)?.let { "${tag.name}=${it.groupValues[1]}" } }
    }

    private val harm = Regex("capture|steal|destroy|damage|stun|return|archive|lose|exhaust|discard", RegexOption.IGNORE_CASE)

    private val rules: List<Rule> = listOf(
        has(CardTag.WANTS_CENTER) { _, lower -> "in the center of your battleline" in lower },
        matches(CardTag.FORCED_BUFF, """play: (choose a creature\. give it|give a creature) [^.]*\+1 power counter"""),
        has(CardTag.PLAY) { text, _ -> "Play:" in text },
        matches(CardTag.PLAY_COMBINED, """play/(fight|reap)"""),
        has(CardTag.MENTIONS_PLAY) { text, _ -> "Play" in text },
        word(CardTag.REAP, "reap:"),
        has(CardTag.FIGHT) { _, lower -> "fight:" in lower || "fight/reap:" in lower },
        word(CardTag.ACTION, "action:"),
        has(CardTag.OMNI_SACRIFICE) { text, _ -> "Omni: Sacrifice" in text },
        matches(CardTag.GRANTS_REAP, "gains,?\\s*[“\"]?\\s*(reap|fight/reap)"),

        word(CardTag.STEALS, "steal"),
        counted(CardTag.STEAL, """steal (\d+)"""),
        counted(CardTag.PLAY_STEAL, """play: steal (\d+)"""),
        // Its own ability only: a granted one is quoted.
        counted(CardTag.DEATH_PAYS, """(?<![“"])destroyed: (?:your opponent loses 1[^.]*\. if it is not your turn, """ +
            """your opponent loses |your opponent loses |steal |gain )(\d+)"""),
        Rule(CardTag.DEATH_PAYS) { _, lower -> "DEATH_PAYS=1".takeIf { "destroyed: shuffle rad penny" in lower } },
        matches(CardTag.DEATH_FORGES, """(?<![“"])destroyed: forge a key"""),
        matches(CardTag.CONDITIONAL_STEAL, """if [^.]*,\s*steal"""),
        counted(CardTag.STEAL_ALL_BUT, """steal all but (\d+)"""),
        counted(CardTag.LEAVE_PLAY_OPPONENT_STEALS, """leaves play: your opponent steals (\d+)"""),
        word(CardTag.CAPTURES, "capture"),
        counted(CardTag.CAPTURE, """capture (\d+)"""),
        Rule(CardTag.PLAY_CAPTURE) { text, _ ->
            Regex("""Play:[^.]*Capture (\d+)""").find(text)?.let { "${CardTag.PLAY_CAPTURE}=${it.groupValues[1]}" }
        },
        has(CardTag.CAPTURES_AMBER_GAINS) { _, lower -> "gains amber" in lower && "capture" in lower },
        word(CardTag.DRAINS_OPPONENT, "opponent loses"),
        counted(CardTag.OPPONENT_LOSES, """opponent loses (\d+)"""),
        matches(CardTag.CONDITIONAL_AMBER, """\bif [^.]*(destroy|damage|you do)[^.]*,\s*(steal|capture)"""),
        word(CardTag.AMBER_SYMBOL, "<a>"),
        word(CardTag.AMBER_WORD, "amber"),

        word(CardTag.BLOCKS_FORGE, "cannot forge"),
        has(CardTag.KEY_COST) { _, lower ->
            "keys cost" in lower || ("forge" in lower && "additional" in lower && "amber" in lower)
        },
        has(CardTag.SKIPS_FORGE) { _, lower -> "opponent skips the" in lower && "forge" in lower },
        word(CardTag.REDUCES_AMBER, "reduced to 5"),

        word(CardTag.DESTROY, "destroy"),
        word(CardTag.DESTROY_A_CREATURE, "destroy a creature"),
        word(CardTag.WIPES_ON_DEATH, "destroyed: destroy each creature"),
        word(CardTag.DESTROY_ANOTHER_CREATURE, "destroy another creature"),
        word(CardTag.DESTROY_TOP_OF_OWN_DECK, "destroy the top card of your deck"),
        word(CardTag.DAMAGE_WORD, "damage"),
        matches(CardTag.DEALS_DAMAGE, """\bdeal \d+"""),
        word(CardTag.STUN, "stun"),
        word(CardTag.EXHAUST, "exhaust"),
        word(CardTag.READY, "ready"),
        word(CardTag.RETURN, "return"),
        matches(CardTag.RETURNS_CREATURE, """\breturn .* creature"""),
        word(CardTag.RETURNS_ENEMY_CREATURE, "return an enemy creature"),
        matches(CardTag.PURGES_CREATURE, """\bpurge a creature"""),
        word(CardTag.ARCHIVE, "archive"),
        has(CardTag.HARMFUL_PLAY) { text, _ -> "Play:" in text && harm.containsMatchIn(text.substringAfter("Play:")) },
        matches(CardTag.LOCKOUT, "cannot (fight|use|play|choose|forge)|must choose|skip"),

        word(CardTag.GAIN, "gain"),
        matches(CardTag.GAINS_AMOUNT, """\bgain \d"""),
        counted(CardTag.PLAY_GAIN, """play:[^.]*gain (\d+)<a>"""),
        word(CardTag.DRAW, "draw"),
        word(CardTag.DISCARD, "discard"),
        word(CardTag.LOSE, "lose"),
        counted(CardTag.CHAINS, """gain (\d+) chains?"""),
        has(CardTag.DRAWS_PER_PLAY) { _, lower -> "each time you play" in lower && "draw a card" in lower },
        word(CardTag.PLAYS_TOP_CARD, "play the top card of your deck"),
        has(CardTag.SHUFFLES_OWN_HAND) { _, lower -> "shuffle your hand" in lower && "into your deck" in lower },

        word(CardTag.SKIRMISH_TEXT, "skirmish"),
        word(CardTag.HAZARDOUS_TEXT, "hazardous"),
        word(CardTag.EXALTS, "exalt"),
        matches(CardTag.GRANTS_WARD, """\bward\b"""),
        matches(CardTag.ENRAGES, """\benrage\b"""),
        word(CardTag.ELUSIVE_TEXT, "elusive"),
        word(CardTag.TAUNT_TEXT, "taunt"),
        word(CardTag.ASSAULT_TEXT, "assault")
    )

    /** Mass Mutation's reminder after "Enhance": not part of what the card does ("already" holds "ready"). */
    private const val ENHANCE_REMINDER = "(These icons have already been added to cards in your deck.)"

    fun words(text: String): List<String> {
        val printed = text.replace(ENHANCE_REMINDER, "")
        val lower = printed.lowercase()
        return rules.mapNotNull { it.words(printed, lower) }
    }

    fun tags(text: String): CardTags = CardTags.of(words(text))

    fun line(cardId: String, text: String): String = (listOf(cardId) + words(text)).joinToString(" ")
}
