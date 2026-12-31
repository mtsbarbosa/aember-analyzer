package com.aember.analyzer.application

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.TacticalAI
import com.aember.analyzer.domain.engine.AIPlayer
import com.aember.analyzer.domain.engine.CardLibrary
import com.aember.analyzer.domain.engine.GameEngine
import com.aember.analyzer.domain.engine.action.*
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.Deck
import com.aember.analyzer.domain.ports.DeckRepository
import com.aember.analyzer.infrastructure.persistence.PositionCodec
import com.fasterxml.jackson.databind.node.ObjectNode
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.fasterxml.jackson.module.kotlin.readValue
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlin.math.sqrt

/**
 * One stored decision: the state, the legal options and how often the mover won after taking each one. [wins] are out
 * of [rollouts] games finished by the tactical AI, with what the mover cannot see dealt again for every game.
 */
data class StoredPosition(
    val id: String,
    val options: List<String>,
    val wins: List<Int>,
    val rollouts: Int,
    val state: ObjectNode
)

data class PositionRecordRequest(
    val name: String,
    val pool: String = "all",
    val positions: Int = 1000,
    val rollouts: Int = 200,
    val seed: Long = 1,
    /** "house" (the house choice) or "main" (plays, uses, discards, ending the turn). */
    val kind: String = "house",
    val perMatch: Int = 2
)

/** [games] counts the rollouts behind the labels. */
data class PositionRecordSummary(val name: String, val positions: Int, val matches: Int, val rejected: Int, val games: Long, val seconds: Long)

data class PositionChange(val id: String, val base: String, val variant: String, val valueBase: Double, val valueVariant: Double)

data class PositionScreen(
    val ai: String,
    val positions: Int,
    val changed: Int,
    val better: Int,
    val worse: Int,
    /** Mean gain in the mover's chance to win over all positions, in percentage points, and its 95% half width. */
    val gain: Double,
    val half: Double,
    /** Positions where the variant picked something that was not among the stored options. */
    val unknown: Int,
    val worst: List<PositionChange>
)

/**
 * A library of positions to screen AI changes on: recording plays matches and labels some of their decisions by
 * rollouts (slow, once); screening asks an AI what it would do in each stored position (instant).
 */
@Service
class PositionService(
    private val deckRepository: DeckRepository,
    private val pools: DeckPoolService,
    private val library: CardLibrary,
    @Value("\${aember.simulation.storage-path:.simulations}") private val storagePath: String
) {
    private val mapper = jacksonObjectMapper()

    fun record(request: PositionRecordRequest): PositionRecordSummary {
        require(request.kind == "house" || request.kind == "main") { "kind must be house or main" }
        require(request.positions > 0 && request.rollouts > 0 && request.perMatch > 0) { "counts must be positive" }
        val file = file(request.name)
        val decks = pools.getPool(request.pool).deckUuids.map {
            requireNotNull(deckRepository.findByUuid(it)) { "Deck not found: $it" }
        }
        require(decks.size >= 2) { "pool '${request.pool}' needs two decks" }
        val start = System.currentTimeMillis()
        val rejected = AtomicInteger()
        val stored = ArrayList<StoredPosition>()
        val threads = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors())
        var matches = 0
        try {
            // A match gives at most perMatch positions; a second round covers what short matches left out.
            var round = 0
            while (stored.size < request.positions && round < 4) {
                val wanted = (request.positions - stored.size + request.perMatch - 1) / request.perMatch
                val tasks = (matches until matches + wanted).map { i -> threads.submit<List<StoredPosition>> { sample(decks, request, i, rejected) } }
                tasks.forEach { stored.addAll(it.get()) }
                matches += wanted
                round++
            }
        } finally {
            threads.shutdownNow()
        }
        val kept = stored.take(request.positions)
        file.parentFile.mkdirs()
        GZIPOutputStream(file.outputStream()).bufferedWriter().use { out ->
            kept.forEach { out.write(mapper.writeValueAsString(it)); out.newLine() }
        }
        val games = kept.sumOf { it.options.size.toLong() * it.rollouts }
        return PositionRecordSummary(request.name, kept.size, matches, rejected.get(), games, (System.currentTimeMillis() - start) / 1000)
    }

    fun load(name: String): List<StoredPosition> {
        val file = file(name)
        require(file.isFile) { "No position library '$name'" }
        return GZIPInputStream(file.inputStream()).bufferedReader().useLines { lines -> lines.map { mapper.readValue<StoredPosition>(it) }.toList() }
    }

    fun screen(name: String, variants: List<String>, base: String = "tactical"): List<PositionScreen> {
        val positions = load(name)
        val games = positions.map { PositionCodec.decode(it.state) }
        val generator = ActionGenerator(library)
        fun choices(ai: AIPlayer) = games.map { game -> key(ai.choose(game, generator.generate(game))).also { game.log.clear() } }
        val baseChoices = choices(ai(base))
        return variants.map { variant ->
            val picked = choices(ai(variant))
            val gains = ArrayList<Double>()
            val changes = ArrayList<PositionChange>()
            var unknown = 0
            positions.forEachIndexed { i, position ->
                val a = position.options.indexOf(baseChoices[i])
                val b = position.options.indexOf(picked[i])
                if (a < 0 || b < 0) { unknown++; return@forEachIndexed }
                val valueA = 100.0 * position.wins[a] / position.rollouts
                val valueB = 100.0 * position.wins[b] / position.rollouts
                gains.add(valueB - valueA)
                if (a != b) changes.add(PositionChange(position.id, baseChoices[i], picked[i], valueA, valueB))
            }
            val mean = if (gains.isEmpty()) 0.0 else gains.average()
            val half = if (gains.size < 2) 0.0 else 1.96 * sqrt(gains.sumOf { (it - mean) * (it - mean) } / (gains.size - 1) / gains.size)
            PositionScreen(variant, gains.size, changes.size, changes.count { it.valueVariant > it.valueBase },
                changes.count { it.valueVariant < it.valueBase }, mean, half, unknown,
                changes.sortedBy { it.valueVariant - it.valueBase }.take(5))
        }
    }

    private fun file(name: String): File {
        require(name.matches(Regex("[A-Za-z0-9_-]+"))) { "name: letters, digits, - and _ only" }
        return File(storagePath, "positions/$name.jsonl.gz")
    }

    private fun ai(spec: String): AIPlayer {
        require(spec == "tactical" || spec.startsWith("tactical:")) { "positions are screened with tactical AI settings, not '$spec'" }
        val overrides = spec.substringAfter(':', "")
        return TacticalAI(library, if (overrides.isEmpty()) AISettings.DEFAULT else AISettings.DEFAULT.withOverrides(overrides))
    }

    /** A seat whose every decision passes through [decide]; `own` asks the AI behind it. */
    private class Seat(
        private val inner: AIPlayer,
        private val mulligans: MutableMap<Int, Boolean>,
        private val decide: (GameState, List<Action>, () -> Action) -> Action
    ) : AIPlayer by inner {
        override fun choose(game: GameState, actions: List<Action>): Action = decide(game, actions) { inner.choose(game, actions) }

        /** Asked once per seat, always with the same hand: answered from [mulligans] when the match is replayed. */
        override fun chooseMulligan(game: GameState, player: PlayerState): Boolean =
            mulligans.getOrPut(player.index) { inner.chooseMulligan(game, player) }
    }

    private fun match(a: Deck, b: Deck, seed: Long, mulligans: MutableMap<Int, Boolean>,
                      decide: (GameState, List<Action>, () -> Action) -> Action): GameState {
        fun seat() = Seat(TacticalAI(library, AISettings.DEFAULT), mulligans, decide)
        return GameEngine(library, seat(), seat()).runMatch(a, b, seed)
    }

    /** What [player] cannot see is dealt again: the opponent's hand and deck, their own deck order, later randomness. */
    private fun determinize(game: GameState, player: Int, seed: Long) {
        val random = java.util.Random(seed)
        val me = game.player(player)
        val them = game.player(1 - player)
        val hidden = (them.hand + them.library).toMutableList()
        hidden.shuffle(random)
        val size = them.hand.size
        them.hand.clear()
        them.hand.addAll(hidden.take(size))
        them.library.clear()
        them.library.addAll(hidden.drop(size))
        me.library.shuffle(random)
        game.rng = random
    }

    private fun sample(decks: List<Deck>, request: PositionRecordRequest, index: Int, rejected: AtomicInteger): List<StoredPosition> {
        val seed = request.seed * 1_000_000 + index
        val random = java.util.Random(seed)
        val first = random.nextInt(decks.size)
        val a = decks[first]
        val b = decks[(first + 1 + random.nextInt(decks.size - 1)) % decks.size]

        val answers = ArrayList<Action>()
        val mulligans = HashMap<Int, Boolean>()
        val eligible = ArrayList<Int>()
        match(a, b, seed, mulligans) { game, actions, own ->
            val isHouse = actions.any { it is ChooseHouseAction }
            if (isHouse == (request.kind == "house") && actions.map(::key).toSet().size > 1 && PositionCodec.canStore(game)) {
                eligible.add(answers.size)
            }
            own().also { answers.add(it) }
        }
        eligible.shuffle(random)

        return eligible.take(request.perMatch).mapNotNull { at ->
            var state: ObjectNode? = null
            var options: List<Action> = emptyList()
            var mover = 0
            var said: List<String> = emptyList()
            var k = 0
            match(a, b, seed, mulligans) { game, actions, own ->
                val i = k++
                when {
                    i < at -> answers[i]
                    i == at -> {
                        state = PositionCodec.encode(game)
                        options = actions.distinctBy(::key)
                        mover = game.activePlayerIndex
                        val before = game.log.size
                        own().also { said = game.log.drop(before).map { it.message } }
                    }
                    // The position is taken; the rest of this match is of no interest.
                    else -> { game.done = true; answers.getOrElse(i) { actions.first() } }
                }
            }
            val stored = state ?: return@mapNotNull null
            if (!reproduces(stored, options, answers[at], said)) {
                rejected.incrementAndGet()
                return@mapNotNull null
            }
            // Rollouts go on from a copy of the stored state; replaying the match up to it gives the same games.
            val wins = options.map { option ->
                (0 until request.rollouts).count { r ->
                    finish(stored, request.kind == "house", option, mover, seed * 1_000_003 + at * 1009L + r, seed).winnerIndex == mover
                }
            }
            StoredPosition("$seed-$at", options.map(::key), wins, request.rollouts, stored)
        }
    }

    /** One rollout from a stored state: deal the hidden cards again, take [option], let the tactical AI play it out. */
    private fun finish(state: ObjectNode, atHouseChoice: Boolean, option: Action, mover: Int, shuffle: Long, seed: Long): GameState {
        val game = PositionCodec.decode(state)
        determinize(game, mover, shuffle)
        var forced = false
        fun seat() = Seat(TacticalAI(library, AISettings.DEFAULT), HashMap()) { _, _, own ->
            if (forced) own() else option.also { forced = true }
        }
        return GameEngine(library, seat(), seat()).resume(game, atHouseChoice, seed xor 0x5EED)
    }

    /** The stored state must lead the AI to the same options, the same choice and the same reasons as the live one. */
    private fun reproduces(state: ObjectNode, options: List<Action>, chosen: Action, said: List<String>): Boolean {
        val game = PositionCodec.decode(state)
        val actions = ActionGenerator(library).generate(game)
        if (actions.distinctBy(::key).map(::key) != options.map(::key)) return false
        val again = TacticalAI(library, AISettings.DEFAULT).choose(game, actions)
        return key(again) == key(chosen) && game.log.map { it.message } == said
    }

    private fun key(action: Action): String = when (action) {
        is ChooseHouseAction -> "house ${action.house}"
        is PlayCardAction -> "play ${action.cardId} at ${action.placementIndex}" +
            (action.targetCreatureId?.let { " on $it" } ?: "") + if (action.asUpgrade) " as upgrade" else ""
        is UseCreatureAction -> "${action.instanceId} " + when (val use = action.useType) {
            ReapUse -> "reaps"
            is FightUse -> "fights ${use.targetInstanceId}"
            is ActionAbilityUse -> "uses ${use.abilityId}"
            RemoveStunUse -> "removes stun"
        }
        is UseArtifactAction -> "artifact ${action.instanceId} uses ${action.abilityId}"
        is DiscardAction -> "discard ${action.cardId}"
        EndTurnAction -> "end turn"
    }
}
