package de.emilyshub.backup

import android.util.JsonReader
import android.util.JsonToken
import android.util.JsonWriter
import de.emilyshub.data.HubDatabase
import de.emilyshub.doku.DokuDatabase
import de.emilyshub.island.IslandFile
import de.emilyshub.island.IslandSnapshot
import de.emilyshub.tracking.TrackingDatabase
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.time.Instant
import java.time.format.DateTimeParseException
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** The [rows] of a table under its [columns], each value a Long, a Double, a String or null, as SQLite keeps them. */
class TableRows(val columns: List<String>, val rows: List<List<Any?>>)

/** An attachment a backup carries after its content: kept under [file], [bytes] large. */
data class BackupAttachment(val file: String, val bytes: Long)

/**
 * All data of the app as a backup holds it (SPEC.md §10): the rows of each of the [tables], from a database of the
 * [schema] version given, as they were when [created]; the [doku] and [tracking] each in its own encryption, if it
 * has a password.
 *
 * The review logs ([REVIEW_LOG_TABLES]), bulk learning card tables ([LEARNING_DATA_TABLES], GZIP-compressed), and the
 * islands' database and log are not in the main content JSON but follow it as chunked records ([records]), each cut
 * into pieces of at most [PIECE_BYTES], their sizes recorded in the content: so large decks (e.g. tens of thousands of
 * medical cards) neither hit [BackupFile.MAX_BYTES] nor blow up heap memory. Older formats (1–4) with those tables
 * inline still open seamlessly.
 */
class BackupContent(
    val schema: Int,
    val created: Instant,
    val tables: Map<String, TableRows>,
    val doku: IslandSnapshot? = null,
    val tracking: IslandSnapshot? = null,
    val attachments: List<BackupAttachment> = emptyList(),
) {

    /**
     * Serialized review-log tables that have at least one row, carried in their own record(s) so they do not eat into
     * the main content's [BackupFile.MAX_BYTES] (ADR 0006). Serialized once and shared between [toJson] and [records].
     */
    private val reviewLogsBytes: ByteArray? by lazy {
        val logs = tables.filter { (name, table) -> name in REVIEW_LOG_TABLES && table.rows.isNotEmpty() }
        if (logs.isEmpty()) return@lazy null
        val bytes = writeTablesToBytes(logs, compress = false)
        if (bytes.size > MAX_REVIEW_LOGS_BYTES) throw BackupException(BackupProblem.TooLarge)
        bytes
    }

    /**
     * GZIP-compressed bulk learning tables ([LEARNING_DATA_TABLES]) that have at least one row, carried in chunked
     * [PIECE_BYTES] records right after [reviewLogsBytes] so large imported decks never exceed [BackupFile.MAX_BYTES]
     * or exhaust Android heap memory during backup export/restore.
     */
    private val learningDataBytes: ByteArray? by lazy {
        val bulk = tables.filter { (name, table) -> name in LEARNING_DATA_TABLES && table.rows.isNotEmpty() }
        if (bulk.isEmpty()) return@lazy null
        val bytes = writeTablesToBytes(bulk, compress = true)
        if (bytes.size > MAX_LEARNING_DATA_BYTES) throw BackupException(BackupProblem.TooLarge)
        bytes
    }

    fun toJson(): ByteArray {
        val reviewLogs = reviewLogsBytes
        val learningData = learningDataBytes
        val mainTables = tables.filter { (name, table) ->
            val inReview = reviewLogs != null && name in REVIEW_LOG_TABLES && table.rows.isNotEmpty()
            val inLearning = learningData != null && name in LEARNING_DATA_TABLES && table.rows.isNotEmpty()
            !inReview && !inLearning
        }
        val out = ByteArrayOutputStream()
        JsonWriter(OutputStreamWriter(out, Charsets.UTF_8)).use { writer ->
            writer.beginObject()
            writer.name(SCHEMA).value(schema)
            writer.name(CREATED).value(created.toString())
            writer.name(TABLES)
            writeTables(writer, mainTables)
            reviewLogs?.let { writer.name(REVIEW_LOGS).value(it.size) }
            learningData?.let { writer.name(LEARNING_DATA).value(it.size) }
            doku?.let {
                writer.name(DOKU)
                writeIsland(writer, it)
            }
            tracking?.let {
                writer.name(TRACKING)
                writeIsland(writer, it)
            }
            if (attachments.isNotEmpty()) {
                writer.name(ATTACHMENTS).beginArray()
                attachments.forEach { att ->
                    writer.beginArray().value(att.file).value(att.bytes).endArray()
                }
                writer.endArray()
            }
            writer.endObject()
        }
        return out.toByteArray()
    }

    /**
     * The records that follow the content, before the [attachments]: review logs (if any), then GZIP-compressed
     * learning card data (if any), then Doku's database/log/files, then Tracking's.
     */
    fun records(): Sequence<ByteArray> =
        (reviewLogsBytes?.let(::pieces) ?: emptySequence()) +
            (learningDataBytes?.let(::pieces) ?: emptySequence()) +
            listOfNotNull(doku, tracking).asSequence().flatMap { island ->
                listOfNotNull(island.database, island.wal).asSequence().flatMap(::pieces) + island.files.asSequence().map { it.read() }
            }

    private fun pieces(bytes: ByteArray): Sequence<ByteArray> =
        (bytes.indices step PIECE_BYTES).asSequence().map { bytes.copyOfRange(it, minOf(it + PIECE_BYTES, bytes.size)) }

    companion object {
        private const val SCHEMA = "schema"
        private const val CREATED = "created"
        private const val TABLES = "tables"
        private const val COLUMNS = "columns"
        private const val ROWS = "rows"
        private const val REVIEW_LOGS = "review_logs"
        private const val LEARNING_DATA = "learning_data"
        private const val DOKU = "doku"
        private const val TRACKING = "tracking"
        private const val KEYS = "keys"
        private const val DATABASE = "database"
        private const val WAL = "wal"
        private const val ATTACHMENTS = "attachments"
        private const val FILES = "files"

        /** The largest piece of a review-log, learning-data, or island payload, one record each. */
        const val PIECE_BYTES = 4 * 1024 * 1024

        /** The largest review-log payload a backup carries across its [REVIEW_LOGS] records (ADR 0006). */
        const val MAX_REVIEW_LOGS_BYTES = 64 * 1024 * 1024

        /** The largest compressed learning-data payload a backup carries across its [LEARNING_DATA] records. */
        const val MAX_LEARNING_DATA_BYTES = 64 * 1024 * 1024

        /** Hard cap on uncompressed bytes read from a GZIP [LEARNING_DATA] stream (Zip-Bomb guard, SPEC §9). */
        const val MAX_LEARNING_DATA_UNCOMPRESSED_BYTES = 256L * 1024L * 1024L

        /** Append-only review-log tables carried in the [REVIEW_LOGS] record when non-empty (ADR 0006). */
        internal val REVIEW_LOG_TABLES = setOf("card_reviews", "lern_protokoll")

        /** Bulk learning card tables carried GZIP-compressed in [LEARNING_DATA] records when non-empty. */
        internal val LEARNING_DATA_TABLES = setOf("lern_karten", "lern_teilfragen", "lern_karte_schlagwoerter")

        private fun writeTablesToBytes(source: Map<String, TableRows>, compress: Boolean): ByteArray {
            val out = ByteArrayOutputStream()
            val target: OutputStream = if (compress) GZIPOutputStream(out) else out
            JsonWriter(OutputStreamWriter(target, Charsets.UTF_8)).use { writer ->
                writeTables(writer, source)
            }
            return out.toByteArray()
        }

        private fun writeTables(writer: JsonWriter, source: Map<String, TableRows>) {
            writer.beginObject()
            source.forEach { (name, table) ->
                writer.name(name).beginObject()
                writer.name(COLUMNS).beginArray()
                table.columns.forEach(writer::value)
                writer.endArray()
                writer.name(ROWS).beginArray()
                table.rows.forEach { row ->
                    writer.beginArray()
                    row.forEach { cell ->
                        when (cell) {
                            null -> writer.nullValue()
                            is Long -> writer.value(cell)
                            is Int -> writer.value(cell.toLong())
                            is Double -> writer.value(cell)
                            is String -> writer.value(cell)
                            is Boolean -> writer.value(cell)
                            else -> writer.value(cell.toString())
                        }
                    }
                    writer.endArray()
                }
                writer.endArray()
                writer.endObject()
            }
            writer.endObject()
        }

        private fun writeIsland(writer: JsonWriter, island: IslandSnapshot) {
            writer.beginObject()
            writer.name(SCHEMA).value(island.schema)
            writer.name(KEYS).value(Base64.getEncoder().encodeToString(island.sealedKeys))
            writer.name(DATABASE).value(island.database.size)
            island.wal?.let { writer.name(WAL).value(it.size) }
            if (island.files.isNotEmpty()) {
                writer.name(FILES).beginArray()
                island.files.forEach { file ->
                    writer.beginArray().value(file.name).value(file.bytes).endArray()
                }
                writer.endArray()
            }
            writer.endObject()
        }

        /**
         * Read strictly: a key missing or unknown, or a value of another type, counts as damage, as does nesting deeper
         * than a backup has. One of a newer version of the app is told as such ([BackupProblem.NewerVersion]) before
         * anything else is read; then review logs, learning data, and islands' databases/logs/files are read from
         * [records] in order.
         */
        fun fromJson(
            json: ByteArray,
            records: () -> ByteArray? = { null },
            layAside: (island: String, name: String, bytes: ByteArray) -> IslandFile? = { _, _, _ -> null },
        ): BackupContent = try {
            if (depthOf(json) > MAX_DEPTH) damaged()
            val root = JSONObject(String(json, Charsets.UTF_8))
            // Older backups, and those made without review logs, learning data, Doku, Tracking or attachments, have none.
            if (root.keySet() - REVIEW_LOGS - LEARNING_DATA - DOKU - TRACKING - ATTACHMENTS != setOf(SCHEMA, CREATED, TABLES)) damaged()
            val schema = root.get(SCHEMA) as? Int ?: damaged()
            val doku = if (root.has(DOKU)) root.getJSONObject(DOKU) else null
            val tracking = if (root.has(TRACKING)) root.getJSONObject(TRACKING) else null
            val newer = schema > HubDatabase.VERSION ||
                (doku?.let(::islandSchema) ?: 0) > DokuDatabase.VERSION ||
                (tracking?.let(::islandSchema) ?: 0) > TrackingDatabase.VERSION
            if (newer) throw BackupException(BackupProblem.NewerVersion)
            val tables = root.getJSONObject(TABLES)
            val mainTables = tables.keySet().associateWith { tableRows(tables.getJSONObject(it)) }
            val reviewLogs = if (root.has(REVIEW_LOGS)) reviewLogs(root.get(REVIEW_LOGS), mainTables.keys, records) else emptyMap()
            val learningData = if (root.has(LEARNING_DATA)) {
                learningData(root.get(LEARNING_DATA), mainTables.keys + reviewLogs.keys, records)
            } else {
                emptyMap()
            }
            BackupContent(
                schema = schema,
                created = Instant.parse(root.get(CREATED) as? String ?: damaged()),
                tables = mainTables + reviewLogs + learningData,
                doku = doku?.let { island(it, records) { name, bytes -> layAside(DOKU, name, bytes) } },
                tracking = tracking?.let { island(it, records) { name, bytes -> layAside(TRACKING, name, bytes) } },
                attachments = if (root.has(ATTACHMENTS)) attachments(root.getJSONArray(ATTACHMENTS)) else emptyList(),
            )
        } catch (e: JSONException) {
            throw BackupException(BackupProblem.Damaged, e)
        } catch (e: DateTimeParseException) {
            throw BackupException(BackupProblem.Damaged, e)
        } catch (e: IllegalArgumentException) {
            // Base64 that is none.
            throw BackupException(BackupProblem.Damaged, e)
        } catch (e: IOException) {
            throw BackupException(BackupProblem.Damaged, e)
        }

        /**
         * The review-log tables carried in their own record(s), strictly checked: only known [REVIEW_LOG_TABLES],
         * none already present in the main tables, and no deeper than a tables map nests.
         */
        private fun reviewLogs(value: Any, existing: Set<String>, records: () -> ByteArray?): Map<String, TableRows> {
            val size = when (value) {
                is Int -> value.toLong()
                is Long -> value
                else -> damaged()
            }
            if (size <= 0L) damaged()
            val bytes = carried(size, MAX_REVIEW_LOGS_BYTES, records)
            if (depthOf(bytes) > MAX_DEPTH - 1) damaged()
            return readTablesStreaming(ByteArrayInputStream(bytes), REVIEW_LOG_TABLES, existing)
        }

        /**
         * The GZIP-compressed bulk learning tables carried in their own record(s), strictly checked against
         * [LEARNING_DATA_TABLES], existing table names, and [MAX_LEARNING_DATA_UNCOMPRESSED_BYTES] (Zip-Bomb guard).
         */
        private fun learningData(value: Any, existing: Set<String>, records: () -> ByteArray?): Map<String, TableRows> {
            val size = when (value) {
                is Int -> value.toLong()
                is Long -> value
                else -> damaged()
            }
            if (size <= 0L) damaged()
            val compressed = carried(size, MAX_LEARNING_DATA_BYTES, records)
            return GZIPInputStream(ByteArrayInputStream(compressed)).use { gzip ->
                readTablesStreaming(
                    LimitedInputStream(gzip, MAX_LEARNING_DATA_UNCOMPRESSED_BYTES),
                    LEARNING_DATA_TABLES,
                    existing,
                )
            }
        }

        /** Stream-parses a `{ tableName: { "columns": [...], "rows": [[...]] } }` JSON object without building a DOM tree. */
        private fun readTablesStreaming(
            input: InputStream,
            allowedTables: Set<String>,
            existing: Set<String>,
        ): Map<String, TableRows> {
            val result = linkedMapOf<String, TableRows>()
            JsonReader(InputStreamReader(input, Charsets.UTF_8)).use { reader ->
                reader.beginObject()
                while (reader.hasNext()) {
                    val name = reader.nextName()
                    if (name !in allowedTables || name in existing || name in result) damaged()
                    result[name] = readTableRowsStreaming(reader)
                }
                reader.endObject()
                if (reader.peek() != JsonToken.END_DOCUMENT) damaged()
            }
            if (result.isEmpty()) damaged()
            return result
        }

        private fun readTableRowsStreaming(reader: JsonReader): TableRows {
            var columns: List<String>? = null
            var rows: List<List<Any?>>? = null
            reader.beginObject()
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    COLUMNS -> {
                        if (columns != null) damaged()
                        val cols = mutableListOf<String>()
                        reader.beginArray()
                        while (reader.hasNext()) {
                            if (reader.peek() != JsonToken.STRING) damaged()
                            cols += reader.nextString()
                        }
                        reader.endArray()
                        columns = cols
                    }
                    ROWS -> {
                        if (rows != null) damaged()
                        val rowList = mutableListOf<List<Any?>>()
                        reader.beginArray()
                        while (reader.hasNext()) {
                            val row = mutableListOf<Any?>()
                            reader.beginArray()
                            while (reader.hasNext()) {
                                row += when (reader.peek()) {
                                    JsonToken.NULL -> {
                                        reader.nextNull()
                                        null
                                    }
                                    JsonToken.STRING -> reader.nextString()
                                    JsonToken.NUMBER -> {
                                        val raw = reader.nextString()
                                        raw.toLongOrNull() ?: raw.toDoubleOrNull() ?: damaged()
                                    }
                                    else -> damaged()
                                }
                            }
                            reader.endArray()
                            rowList += row
                        }
                        reader.endArray()
                        rows = rowList
                    }
                    else -> damaged()
                }
            }
            reader.endObject()
            return TableRows(columns ?: damaged(), rows ?: damaged())
        }

        private class LimitedInputStream(input: InputStream, private val maxBytes: Long) : FilterInputStream(input) {
            private var seen = 0L

            override fun read(): Int {
                val b = super.read()
                if (b != -1 && ++seen > maxBytes) throw BackupException(BackupProblem.TooLarge)
                return b
            }

            override fun read(b: ByteArray, off: Int, len: Int): Int {
                val n = super.read(b, off, len)
                if (n > 0) {
                    seen += n
                    if (seen > maxBytes) throw BackupException(BackupProblem.TooLarge)
                }
                return n
            }
        }

        /**
         * The Doku or Tracking: its keys must be sealed under its password alone; the database is checked only once it
         * is opened.
         */
        private fun island(island: JSONObject, records: () -> ByteArray?, layAside: (String, ByteArray) -> IslandFile?): IslandSnapshot {
            if (island.keySet() - WAL - FILES != setOf(SCHEMA, KEYS, DATABASE)) damaged()
            val base64 = Base64.getDecoder()
            fun bytes(key: String) = when (val value = island.get(key)) {
                // In the content, as before format 3.
                is String -> base64.decode(value)
                is Int -> carried(value.toLong(), IslandSnapshot.MAX_BYTES, records)
                is Long -> carried(value, IslandSnapshot.MAX_BYTES, records)
                else -> damaged()
            }
            val keys = base64.decode(island.get(KEYS) as? String ?: damaged())
            val database = bytes(DATABASE)
            val wal = if (island.has(WAL)) bytes(WAL) else null
            val files = if (island.has(FILES)) islandFiles(island.getJSONArray(FILES), records, layAside) else emptyList()
            return IslandSnapshot.of(islandSchema(island), keys, database, wal, files) ?: damaged()
        }

        /** The island's own files listed, each from the record that follows, as large as listed, laid aside. */
        private fun islandFiles(list: JSONArray, records: () -> ByteArray?, layAside: (String, ByteArray) -> IslandFile?): List<IslandFile> =
            List(list.length()) { index ->
                val entry = list.getJSONArray(index)
                if (entry.length() != 2) damaged()
                val name = entry.get(0) as? String ?: damaged()
                val size = when (val value = entry.get(1)) {
                    is Int -> value.toLong()
                    is Long -> value
                    else -> damaged()
                }
                val bytes = records() ?: damaged()
                if (bytes.size.toLong() != size) damaged()
                layAside(name, bytes) ?: damaged()
            }

        private fun islandSchema(island: JSONObject): Int = island.opt(SCHEMA) as? Int ?: damaged()

        /** [size] bytes, from the pieces that follow, each full but the last: no more than [maxBytes]. */
        private fun carried(size: Long, maxBytes: Int, records: () -> ByteArray?): ByteArray {
            if (size !in 0..maxBytes.toLong()) damaged()
            val bytes = ByteArray(size.toInt())
            var filled = 0
            while (filled < bytes.size) {
                val piece = records() ?: damaged()
                if (piece.size != minOf(PIECE_BYTES, bytes.size - filled)) damaged()
                piece.copyInto(bytes, filled)
                filled += piece.size
            }
            return bytes
        }

        private fun attachments(list: JSONArray): List<BackupAttachment> = List(list.length()) { index ->
            val entry = list.getJSONArray(index)
            if (entry.length() != 2) damaged()
            val bytes = when (val value = entry.get(1)) {
                is Int -> value.toLong()
                is Long -> value
                else -> damaged()
            }
            BackupAttachment(entry.get(0) as? String ?: damaged(), bytes)
        }

        private fun tableRows(table: JSONObject): TableRows {
            if (table.keySet() != setOf(COLUMNS, ROWS)) damaged()
            val columns = table.getJSONArray(COLUMNS)
            val rows = table.getJSONArray(ROWS)
            return TableRows(
                columns = List(columns.length()) { columns.get(it) as? String ?: damaged() },
                rows = List(rows.length()) { index ->
                    val row = rows.getJSONArray(index)
                    List(row.length()) { value(row.get(it)) }
                },
            )
        }

        private fun value(json: Any): Any? = when (json) {
            JSONObject.NULL -> null
            is Int -> json.toLong()
            is Long, is Double, is String -> json
            else -> damaged()
        }
        private fun JSONObject.keySet(): Set<String> = keys().asSequence().toSet()

        /** The root, the tables, a table, its rows and a row: no backup nests deeper. */
        private const val MAX_DEPTH = 5

        /** How deep objects and arrays nest in [json], brackets within strings aside; as deep as it goes before closing. */
        private fun depthOf(json: ByteArray): Int {
            var depth = 0
            var deepest = 0
            var inString = false
            var escaped = false
            for (byte in json) {
                val c = byte.toInt().toChar()
                when {
                    escaped -> escaped = false
                    inString && c == '\\' -> escaped = true
                    c == '"' -> inString = !inString
                    inString -> Unit
                    c == '{' || c == '[' -> deepest = maxOf(deepest, ++depth)
                    c == '}' || c == ']' -> depth--
                }
            }
            return deepest
        }
    }
}
