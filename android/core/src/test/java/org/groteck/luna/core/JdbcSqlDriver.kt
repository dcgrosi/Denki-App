package org.groteck.luna.core

import java.nio.file.Path
import java.sql.DriverManager

class JdbcSqlDriver(path: Path) : SqlDriver {
    private val connection = DriverManager.getConnection("jdbc:sqlite:${path.toAbsolutePath()}")

    override fun execute(sql: String, args: List<Any?>) {
        connection.prepareStatement(sql).use { statement ->
            args.forEachIndexed { index, value -> statement.setObject(index + 1, value) }
            statement.execute()
        }
    }

    override fun query(sql: String, args: List<Any?>): List<Map<String, Any?>> {
        connection.prepareStatement(sql).use { statement ->
            args.forEachIndexed { index, value -> statement.setObject(index + 1, value) }
            statement.executeQuery().use { result ->
                val metadata = result.metaData
                val rows = mutableListOf<Map<String, Any?>>()
                while (result.next()) {
                    val row = mutableMapOf<String, Any?>()
                    for (index in 1..metadata.columnCount) {
                        row[metadata.getColumnLabel(index)] = result.getObject(index)
                    }
                    rows.add(row)
                }
                return rows
            }
        }
    }

    override fun <T> transaction(block: () -> T): T {
        val previous = connection.autoCommit
        connection.autoCommit = false
        try {
            val result = block()
            connection.commit()
            return result
        } catch (error: Throwable) {
            connection.rollback()
            throw error
        } finally {
            connection.autoCommit = previous
        }
    }

    override fun close() = connection.close()
}
