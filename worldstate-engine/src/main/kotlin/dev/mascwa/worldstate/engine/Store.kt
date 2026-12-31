package dev.mascwa.worldstate.engine

import java.nio.file.Path
import java.sql.Connection
import java.sql.DriverManager
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.Types
import java.time.Instant
import java.time.temporal.ChronoUnit

/**
 * ARC-17: every stored timestamp is UTC, written as ISO-8601 with a `Z` and whole seconds.
 *
 * Whole seconds and a fixed width are what make the text sort in time order, which the queries rely
 * on (`published_at >= ?`). `Instant.toString()` keeps the seconds even when they are zero, so the width
 * never changes between 00:00:00 and 23:59:59.
 */
object Utc {
    fun format(instant: Instant): String = instant.truncatedTo(ChronoUnit.SECONDS).toString()
    fun parse(text: String): Instant = Instant.parse(text)
}

/**
 * The state file: one SQLite database (DEV-03), opened for one run and closed before it is uploaded.
 *
 * The rollback journal is DELETE rather than WAL on purpose. A WAL database is two or three files until
 * it is checkpointed, and the run uploads one file; DELETE keeps every committed change inside the
 * database file itself.
 */
class Store private constructor(val connection: Connection) : AutoCloseable {

    init {
        connection.createStatement().use { s ->
            s.execute("PRAGMA foreign_keys = ON")
            s.execute("PRAGMA journal_mode = DELETE")
            s.execute("PRAGMA busy_timeout = 5000")
        }
    }

    /** Runs [block] in one transaction: all of it lands, or none of it does. Nested calls join the outer one. */
    fun <T> transaction(block: () -> T): T {
        if (!connection.autoCommit) return block()
        connection.autoCommit = false
        try {
            val result = block()
            connection.commit()
            return result
        } catch (e: Throwable) {
            runCatching { connection.rollback() }
            throw e
        } finally {
            connection.autoCommit = true
        }
    }

    fun execute(sql: String, vararg args: Any?): Int =
        connection.prepareStatement(sql).use { bind(it, args); it.executeUpdate() }

    /** A script of statements with no parameters, split on `;` at line ends. Used by the migrations. */
    fun script(statements: List<String>) {
        connection.createStatement().use { s -> statements.forEach { s.execute(it) } }
    }

    fun <T> query(sql: String, vararg args: Any?, map: (ResultSet) -> T): List<T> =
        connection.prepareStatement(sql).use { ps ->
            bind(ps, args)
            ps.executeQuery().use { rs ->
                val out = ArrayList<T>()
                while (rs.next()) out += map(rs)
                out
            }
        }

    fun long(sql: String, vararg args: Any?): Long =
        query(sql, *args) { it.getLong(1) }.firstOrNull() ?: 0L

    fun string(sql: String, vararg args: Any?): String? =
        query(sql, *args) { it.getString(1) }.firstOrNull()

    override fun close() {
        connection.close()
    }

    private fun bind(ps: PreparedStatement, args: Array<out Any?>) {
        args.forEachIndexed { i, value ->
            val n = i + 1
            when (value) {
                null -> ps.setNull(n, Types.NULL)
                is String -> ps.setString(n, value)
                is Int -> ps.setInt(n, value)
                is Long -> ps.setLong(n, value)
                is Double -> ps.setDouble(n, value)
                is Float -> ps.setDouble(n, value.toDouble())
                is Boolean -> ps.setInt(n, if (value) 1 else 0)
                is ByteArray -> ps.setBytes(n, value)
                is Instant -> ps.setString(n, Utc.format(value))
                else -> throw IllegalArgumentException("cannot bind a ${value::class.simpleName}")
            }
        }
    }

    companion object {
        fun open(path: Path): Store = Store(DriverManager.getConnection("jdbc:sqlite:${path.toAbsolutePath()}"))

        /** A private database in memory, for tests. */
        fun inMemory(): Store = Store(DriverManager.getConnection("jdbc:sqlite::memory:"))
    }
}

/** A nullable column as a Kotlin null, because JDBC answers 0 for a NULL number. */
fun ResultSet.longOrNull(column: String): Long? = getLong(column).takeUnless { wasNull() }

fun ResultSet.doubleOrNull(column: String): Double? = getDouble(column).takeUnless { wasNull() }
