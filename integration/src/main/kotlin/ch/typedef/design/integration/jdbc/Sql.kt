package ch.typedef.design.integration.jdbc

import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset

/** Runs a statement that changes data and returns the number of rows. [values] replace the question marks. */
internal fun Connection.update(
    sql: String,
    vararg values: Any?,
): Int =
    prepareStatement(sql).use { statement ->
        statement.bind(values)
        statement.executeUpdate()
    }

/** Runs a query and converts each row with [read]. [values] replace the question marks. */
internal fun <T> Connection.query(
    sql: String,
    vararg values: Any?,
    read: (ResultSet) -> T,
): List<T> =
    prepareStatement(sql).use { statement ->
        statement.bind(values)
        statement.executeQuery().use { rows ->
            buildList { while (rows.next()) add(read(rows)) }
        }
    }

private fun PreparedStatement.bind(values: Array<out Any?>) {
    values.forEachIndexed { index, value -> setObject(index + 1, value) }
}

/** JDBC defines a conversion for `OffsetDateTime`, but not for `Instant`. */
internal fun Instant.toSql(): OffsetDateTime = atOffset(ZoneOffset.UTC)
