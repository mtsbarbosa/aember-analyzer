package com.aember.analyzer.infrastructure.persistence

import com.aember.analyzer.domain.engine.fidelity.CardFidelityStats
import com.aember.analyzer.domain.engine.model.EndCause
import com.aember.analyzer.domain.engine.model.LogEntry
import com.aember.analyzer.domain.engine.model.MatchStatistics
import com.aember.analyzer.domain.model.MassSimulationBatch
import com.aember.analyzer.domain.model.MassSimulationMatchLog
import com.aember.analyzer.domain.model.MassSimulationMatchResult
import com.aember.analyzer.domain.rating.DeckRating
import com.aember.analyzer.domain.ports.MassSimulationRepository
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.module.kotlin.readValue
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import java.io.BufferedReader
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlin.io.path.exists
import kotlin.io.path.isDirectory
import kotlin.io.path.name
import kotlin.io.path.readText

/**
 * File-system adapter for mass-simulation artifacts.
 *
 * Layout:
 *   {storagePath}/{batchUuid}/batch.json
 *   {storagePath}/{batchUuid}/ratings.json
 *   {storagePath}/{batchUuid}/fidelity-cards.json
 *   {storagePath}/{batchUuid}/matches.jsonl(.gz)   one minified JSON object per match, streamed (no batchUuid field)
 *   {storagePath}/{batchUuid}/logs.jsonl(.gz)      one minified JSON object per verbose log, streamed
 *
 * Match results and logs are appended line by line while the batch runs (single
 * writer per batch; a torn last line after a crash is skipped on read). When the
 * batch completes the journals are recompressed to `.gz` by
 * [finalizeBatchArtifacts]. Batches written before this layout keep their
 * `matches/<id>.../result.json` files and are still read (legacy path); the
 * JSONL formats win whenever they exist.
 */
@Component
class FileSystemMassSimulationRepository(
    @Value("\${aember.simulation.storage-path:.simulations}") private val storagePath: String,
    private val objectMapper: ObjectMapper
) : MassSimulationRepository {

    private val log = LoggerFactory.getLogger(FileSystemMassSimulationRepository::class.java)

    private val basePath: Path by lazy { Path.of(storagePath).toAbsolutePath().normalize() }
    private val appendLocks = ConcurrentHashMap<String, Any>()

    override fun save(batch: MassSimulationBatch) {
        val path = batchPath(batch.uuid)
        Files.createDirectories(path)
        writeJson(path.resolve(BATCH_FILE), batch)
    }

    override fun findByUuid(uuid: String): MassSimulationBatch? {
        val file = batchPath(uuid).resolve(BATCH_FILE)
        return if (file.exists()) readJson(file) else null
    }

    override fun findAll(): List<MassSimulationBatch> {
        if (!basePath.exists()) return emptyList()
        return Files.list(basePath).use { stream ->
            stream.filter { it.isDirectory() }
                .toList()
                .mapNotNull { findByUuid(it.name) }
                .sortedByDescending { it.createdAt }
        }
    }

    override fun saveResult(result: MassSimulationMatchResult) {
        val line = MatchLine(
            id = result.id,
            seed = result.seed,
            winnerIndex = result.winnerIndex,
            endCause = result.endCause,
            turns = result.turns,
            rounds = result.rounds,
            fidelityScore = result.fidelityScore,
            statistics = result.statistics,
            deckUuidA = result.deckUuidA,
            deckUuidB = result.deckUuidB
        )
        appendLine(batchPath(result.batchUuid).resolve(RESULT_JOURNAL), objectMapper.writeValueAsString(line))
    }

    override fun findResultsByBatchUuid(uuid: String): List<MassSimulationMatchResult> {
        readJournalLines(batchPath(uuid).resolve(RESULT_JOURNAL))?.let { lines ->
            return lines.mapNotNull { text ->
                try {
                    val line = objectMapper.readValue<MatchLine>(text)
                    MassSimulationMatchResult(
                        id = line.id,
                        batchUuid = uuid,
                        seed = line.seed,
                        winnerIndex = line.winnerIndex,
                        endCause = line.endCause,
                        turns = line.turns,
                        rounds = line.rounds,
                        fidelityScore = line.fidelityScore,
                        statistics = line.statistics,
                        deckUuidA = line.deckUuidA,
                        deckUuidB = line.deckUuidB
                    )
                } catch (e: Exception) {
                    // A torn trailing line (crash mid-append) is tolerated; anything else is worth a warning.
                    log.warn("Skipping unreadable match line in {} ({}): {}", uuid, e.javaClass.simpleName, e.message)
                    null
                }
            }.sortedBy { it.id }
        }
        return findLegacyResults(uuid)
    }

    override fun saveLog(log: MassSimulationMatchLog) {
        val line = LogLine(
            matchResultId = log.matchResultId,
            seed = log.seed,
            logEntries = log.logEntries
        )
        appendLine(batchPath(log.batchUuid).resolve(LOG_JOURNAL), objectMapper.writeValueAsString(line))
    }

    override fun findLog(batchUuid: String, matchResultId: Int): MassSimulationMatchLog? {
        val journal = batchPath(batchUuid).resolve(LOG_JOURNAL)
        if (journal.exists() || journal.resolveSibling(journal.fileName.toString() + ".gz").exists()) {
            openJournalReader(journal)?.use { reader ->
                var found: MassSimulationMatchLog? = null
                while (found == null) {
                    val text = reader.readLine() ?: break
                    try {
                        val line = objectMapper.readValue<LogLine>(text)
                        if (line.matchResultId == matchResultId) {
                            found = MassSimulationMatchLog(
                                matchResultId = line.matchResultId,
                                batchUuid = batchUuid,
                                seed = line.seed,
                                logEntries = line.logEntries
                            )
                        }
                    } catch (e: Exception) {
                        log.warn("Skipping unreadable log line in {} ({}): {}", batchUuid, e.javaClass.simpleName, e.message)
                    }
                }
                found
            }?.let { return it }
            return null
        }
        return findLegacyLog(batchUuid, matchResultId)
    }

    override fun saveRatings(batchUuid: String, ratings: List<DeckRating>) {
        val dir = batchPath(batchUuid)
        Files.createDirectories(dir)
        writeJson(dir.resolve(RATINGS_FILE), ratings)
    }

    override fun findRatings(batchUuid: String): List<DeckRating>? {
        val file = batchPath(batchUuid).resolve(RATINGS_FILE)
        if (!file.exists()) return null
        return objectMapper.readValue(file.readText())
    }

    override fun saveCardFidelity(batchUuid: String, stats: List<CardFidelityStats>) {
        val dir = batchPath(batchUuid)
        Files.createDirectories(dir)
        writeJson(dir.resolve(CARD_FIDELITY_FILE), stats)
    }

    override fun findCardFidelity(batchUuid: String): List<CardFidelityStats>? {
        val file = batchPath(batchUuid).resolve(CARD_FIDELITY_FILE)
        if (!file.exists()) return null
        return objectMapper.readValue(file.readText())
    }

    override fun finalizeBatchArtifacts(batchUuid: String) {
        val dir = batchPath(batchUuid)
        compressJournal(dir.resolve(RESULT_JOURNAL))
        compressJournal(dir.resolve(LOG_JOURNAL))
    }

    private fun compressJournal(journal: Path) {
        if (!journal.exists()) return
        val gzPath = journal.resolveSibling(journal.fileName.toString() + ".gz")
        if (gzPath.exists()) {
            Files.delete(journal)
            return
        }
        val temp = journal.resolveSibling("${journal.fileName}.gz.tmp-${java.util.UUID.randomUUID()}")
        GZIPOutputStream(Files.newOutputStream(temp)).use { out ->
            Files.newInputStream(journal).use { it.copyTo(out) }
        }
        try {
            Files.move(temp, gzPath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (e: java.nio.file.AtomicMoveNotSupportedException) {
            Files.move(temp, gzPath, StandardCopyOption.REPLACE_EXISTING)
        }
        Files.delete(journal)
    }

    /** Reads the journal as lines; `.gz` first, then plain. Null when neither exists (legacy layout). */
    private fun readJournalLines(journal: Path): List<String>? {
        val lines = mutableListOf<String>()
        val reader = openJournalReader(journal) ?: return null
        reader.use { it.forEachLine { lines.add(it) } }
        return lines
    }

    /** Reader over the `.gz` journal when it exists, else the plain one; null when neither exists. */
    private fun openJournalReader(journal: Path): BufferedReader? {
        val gzPath = journal.resolveSibling(journal.fileName.toString() + ".gz")
        return when {
            gzPath.exists() -> BufferedReader(
                java.io.InputStreamReader(GZIPInputStream(Files.newInputStream(gzPath)), StandardCharsets.UTF_8)
            )
            journal.exists() -> Files.newBufferedReader(journal, StandardCharsets.UTF_8)
            else -> null
        }
    }

    /** Appends one line under the batch's lock so concurrent matches stay line-atomic. */
    private fun appendLine(journal: Path, line: String) {
        val lock = appendLocks.computeIfAbsent(journal.parent.name) { Any() }
        synchronized(lock) {
            Files.createDirectories(journal.parent)
            Files.writeString(journal, line + "\n", StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND)
        }
    }

    /** Batches predating the journal layout: one directory per match with a pretty-printed result.json. */
    private fun findLegacyResults(uuid: String): List<MassSimulationMatchResult> {
        val matchesDir = batchPath(uuid).resolve(MATCHES_DIR)
        if (!matchesDir.exists()) return emptyList()
        return Files.list(matchesDir).use { stream ->
            stream.filter { it.isDirectory() }
                .toList()
                .mapNotNull { dir ->
                    val resultFile = dir.resolve(RESULT_FILE)
                    if (resultFile.exists()) readJson<MassSimulationMatchResult>(resultFile) else null
                }
                .sortedBy { it.id }
        }
    }

    private fun findLegacyLog(batchUuid: String, matchResultId: Int): MassSimulationMatchLog? {
        val dir = findMatchDir(batchUuid, matchResultId) ?: return null
        val logFile = dir.resolve(LOG_FILE)
        return if (logFile.exists()) readJson(logFile) else null
    }

    override fun delete(batchUuid: String): Boolean {
        require(SAFE_UUID.matches(batchUuid)) { "Invalid batch id: $batchUuid" }
        val dir = batchPath(batchUuid)
        if (!dir.exists()) return false
        Files.walk(dir).use { s -> s.sorted(Comparator.reverseOrder()).forEach { Files.delete(it) } }
        return true
    }

    private fun findMatchDir(batchUuid: String, matchResultId: Int): Path? {
        val matchesDir = batchPath(batchUuid).resolve(MATCHES_DIR)
        if (!matchesDir.exists()) return null
        val prefix = String.format("%04d-", matchResultId)
        return Files.list(matchesDir).use { stream ->
            stream.filter { it.isDirectory() && it.name.startsWith(prefix) }
                .toList()
                .firstOrNull()
        }
    }

    private fun batchPath(uuid: String): Path = basePath.resolve(uuid)

    private fun writeJson(path: Path, value: Any) {
        // Write to a temp file in the same directory and atomically move it into
        // place so concurrent readers never observe a partial JSON document.
        val temp = path.resolveSibling("${path.fileName}.tmp-${java.util.UUID.randomUUID()}")
        Files.writeString(temp, objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(value))
        try {
            Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (e: java.nio.file.AtomicMoveNotSupportedException) {
            Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private inline fun <reified T> readJson(path: Path): T {
        return objectMapper.readValue(path.readText())
    }

    /**
     * Journal line for a match result. The batch uuid is carried by the directory
     * name and filled in on read; deck uuids stay per line because they vary
     * per pairing in multi-deck batches (null for two-deck batches).
     */
    private data class MatchLine(
        val id: Int,
        val seed: Long,
        val winnerIndex: Int?,
        val endCause: EndCause?,
        val turns: Int,
        val rounds: Int,
        val fidelityScore: Double,
        val statistics: List<MatchStatistics>,
        val deckUuidA: String? = null,
        val deckUuidB: String? = null
    )

    /** Journal line for a verbose log; same reasoning as [MatchLine] for the batch uuid. */
    private data class LogLine(
        val matchResultId: Int,
        val seed: Long,
        val logEntries: List<LogEntry>
    )

    companion object {
        private const val BATCH_FILE = "batch.json"
        private val SAFE_UUID = Regex("[a-fA-F0-9-]{8,64}")
        private const val RESULT_FILE = "result.json"
        private const val LOG_FILE = "log.json"
        private const val RATINGS_FILE = "ratings.json"
        private const val CARD_FIDELITY_FILE = "fidelity-cards.json"
        private const val MATCHES_DIR = "matches"
        private const val RESULT_JOURNAL = "matches.jsonl"
        private const val LOG_JOURNAL = "logs.jsonl"
    }
}
