package org.groteck.luna.core

import java.time.Clock
import java.time.Instant

class GroCodeHistoryStore(
    private val driver: SqlDriver,
    private val clock: Clock = Clock.systemUTC()
) {
    init {
        driver.execute(
            """CREATE TABLE IF NOT EXISTS grocode_lauf(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                zeitpunkt TEXT NOT NULL,
                programm TEXT NOT NULL,
                ausgabe TEXT NOT NULL,
                fehler TEXT,
                status TEXT NOT NULL
            )"""
        )
    }

    fun append(program: String, result: GroCodeResult): GroCodeRun {
        val timestamp = Instant.now(clock).toString()
        val status = if (result.error == null) "ausgeführt" else "fehler"
        driver.execute(
            """INSERT INTO grocode_lauf(zeitpunkt, programm, ausgabe, fehler, status)
            VALUES (?,?,?,?,?)""",
            listOf(timestamp, program, result.output, result.error, status)
        )
        val id = (driver.query("SELECT last_insert_rowid() AS id").first()["id"] as Number).toLong()
        return GroCodeRun(id, timestamp, program, result.output, result.error, status)
    }

    fun latest(): GroCodeRun? = driver.query(
        "SELECT * FROM grocode_lauf ORDER BY id DESC LIMIT 1"
    ).firstOrNull()?.toRun()

    fun count(): Long = (driver.query("SELECT COUNT(*) AS count FROM grocode_lauf").first()["count"] as Number).toLong()

    private fun Map<String, Any?>.toRun() = GroCodeRun(
        id = (get("id") as Number).toLong(),
        timestamp = get("zeitpunkt") as String,
        program = get("programm") as String,
        output = get("ausgabe") as String,
        error = get("fehler") as String?,
        status = get("status") as String
    )
}

class GroCodeController(private val history: GroCodeHistoryStore) {
    fun execute(program: String): GroCodeRun {
        val result = try {
            GroCodeResult(GroCodeInterpreter().execute(program), null)
        } catch (error: GroCodeException) {
            GroCodeResult("", "GroFehler: ${error.message}")
        }
        return history.append(program, result)
    }

    fun latest(): GroCodeRun? = history.latest()
}

data class GroCodeResult(val output: String, val error: String?) {
    val code: Int get() = if (error == null) 0 else 1
}

data class GroCodeRun(
    val id: Long,
    val timestamp: String,
    val program: String,
    val output: String,
    val error: String?,
    val status: String
)
