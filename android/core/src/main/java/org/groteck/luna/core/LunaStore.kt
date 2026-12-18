package org.groteck.luna.core

import java.time.Instant
import java.util.UUID

class LunaStore(private val driver: SqlDriver) : AutoCloseable {
    companion object {
        const val CONFIRMED = "bestätigt"
        const val REFUTED = "widerlegt"
        const val RETIRED = "veraltet"

        private val SCHEMA = listOf(
            """CREATE TABLE IF NOT EXISTS eintrag(
                fassung TEXT PRIMARY KEY,
                id TEXT NOT NULL,
                bezeichnung TEXT NOT NULL,
                inhalt TEXT NOT NULL,
                typ TEXT,
                status TEXT,
                quelle TEXT,
                zeitpunkt TEXT,
                gilt_unter TEXT,
                entstanden_aus TEXT NOT NULL,
                vorher TEXT
            )""",
            """CREATE TABLE IF NOT EXISTS beziehung(
                id TEXT PRIMARY KEY,
                von TEXT NOT NULL,
                typ TEXT NOT NULL,
                nach TEXT NOT NULL,
                status TEXT NOT NULL,
                quelle TEXT,
                zeitpunkt TEXT,
                entstanden_aus TEXT NOT NULL,
                vorher TEXT,
                gilt_unter TEXT,
                kennung TEXT
            )""",
            """CREATE TABLE IF NOT EXISTS beleg(
                id TEXT PRIMARY KEY,
                original TEXT NOT NULL,
                quelle TEXT,
                zeitpunkt TEXT,
                status TEXT NOT NULL
            )""",
            """CREATE TABLE IF NOT EXISTS wirkung(
                beleg TEXT NOT NULL,
                ziel TEXT NOT NULL,
                art TEXT NOT NULL
            )""",
            "CREATE INDEX IF NOT EXISTS wirkung_ziel ON wirkung(ziel)",
            "CREATE INDEX IF NOT EXISTS beziehung_kennung ON beziehung(kennung)"
        )
    }

    init {
        SCHEMA.forEach { driver.execute(it) }
        driver.execute("PRAGMA user_version = 3")
    }

    fun ensureEntry(bezeichnung: String, typ: String = "bezugspunkt"): String {
        val existing = driver.query(
            "SELECT id FROM eintrag WHERE bezeichnung = ? AND typ = ? AND status != ? ORDER BY rowid DESC LIMIT 1",
            listOf(bezeichnung, typ, RETIRED)
        ).firstOrNull()
        if (existing != null) return existing["id"] as String
        val id = newId()
        driver.execute(
            """INSERT INTO eintrag(
                fassung, id, bezeichnung, inhalt, typ, status, quelle, zeitpunkt, gilt_unter, entstanden_aus
            ) VALUES (?,?,?,?,?,?,?,?,?,?)""",
            listOf(
                newId(), id, bezeichnung, "{}", typ, CONFIRMED, "Synthetischer Test",
                Instant.now().toString(), null, "[]"
            )
        )
        return id
    }

    fun addRelationIfAbsent(
        von: String,
        typ: String,
        nach: String,
        status: String = CONFIRMED,
        quelle: String = "Synthetischer Test",
        entstandenAus: List<String> = emptyList(),
        kennung: String? = null
    ): RelationWrite {
        val existing = driver.query(
            "SELECT id, status, kennung FROM beziehung WHERE von = ? AND typ = ? AND nach = ? ORDER BY rowid DESC LIMIT 1",
            listOf(von, typ, nach)
        ).firstOrNull()
        if (existing != null && existing["status"] == status) {
            return RelationWrite(existing["id"] as String, false)
        }
        val id = newId()
        val origins = entstandenAus.ifEmpty {
            if (existing != null) listOf(existing["id"] as String) else emptyList()
        }
        val stableKennung = kennung ?: (existing?.get("kennung") as String?) ?: id
        val originJson = origins.joinToString(prefix = "[", postfix = "]") { "\"$it\"" }
        driver.execute(
            """INSERT INTO beziehung(
                id, von, typ, nach, status, quelle, zeitpunkt, entstanden_aus, gilt_unter, kennung
            ) VALUES (?,?,?,?,?,?,?,?,?,?)""",
            listOf(
                id, von, typ, nach, status, quelle, Instant.now().toString(),
                originJson, null, stableKennung
            )
        )
        return RelationWrite(id, true)
    }

    fun findRelation(von: String, typ: String, nach: String): Map<String, Any?>? =
        driver.query(
            "SELECT * FROM beziehung WHERE von = ? AND typ = ? AND nach = ? ORDER BY rowid DESC LIMIT 1",
            listOf(von, typ, nach)
        ).firstOrNull()

    fun latestGearRelation(): GearRelation? {
        val row = driver.query(
            """SELECT
                rel.id AS id, rel.kennung AS kennung, rel.status AS status,
                source_entry.id AS driver_id, target_entry.id AS driven_id,
                source_entry.bezeichnung AS driver, target_entry.bezeichnung AS driven
            FROM beziehung AS rel
            JOIN eintrag AS source_entry ON source_entry.id = rel.von
            JOIN eintrag AS target_entry ON target_entry.id = rel.nach
            WHERE rel.typ = 'treibt_an'
            ORDER BY rel.rowid DESC LIMIT 1"""
        ).firstOrNull() ?: return null
        return GearRelation(
            id = row["id"] as String,
            kennung = row["kennung"] as String?,
            status = row["status"] as String,
            driverId = row["driver_id"] as String,
            drivenId = row["driven_id"] as String,
            driver = row["driver"] as String,
            driven = row["driven"] as String
        )
    }

    fun drivenBy(driverName: String): String? = relatedName(driverName, true)

    fun driverFor(drivenName: String): String? = relatedName(drivenName, false)

    fun relationCount(): Long =
        (driver.query("SELECT COUNT(*) AS count FROM beziehung").first()["count"] as Number).toLong()

    fun relationStatus(id: String): String? =
        driver.query("SELECT status FROM beziehung WHERE id = ?", listOf(id)).firstOrNull()?.get("status") as String?

    fun <T> transaction(block: () -> T): T = driver.transaction(block)

    private fun relatedName(name: String, forward: Boolean): String? {
        val sql = if (forward) {
            """SELECT target_entry.bezeichnung AS name
            FROM beziehung AS rel
            JOIN eintrag AS source_entry ON source_entry.id = rel.von
            JOIN eintrag AS target_entry ON target_entry.id = rel.nach
            WHERE source_entry.bezeichnung = ? AND rel.typ = 'treibt_an'
              AND rel.status = 'bestätigt'
              AND source_entry.status != 'veraltet' AND target_entry.status != 'veraltet'
            ORDER BY rel.rowid DESC LIMIT 1"""
        } else {
            """SELECT source_entry.bezeichnung AS name
            FROM beziehung AS rel
            JOIN eintrag AS source_entry ON source_entry.id = rel.von
            JOIN eintrag AS target_entry ON target_entry.id = rel.nach
            WHERE target_entry.bezeichnung = ? AND rel.typ = 'treibt_an'
              AND rel.status = 'bestätigt'
              AND source_entry.status != 'veraltet' AND target_entry.status != 'veraltet'
            ORDER BY rel.rowid DESC LIMIT 1"""
        }
        return driver.query(sql, listOf(name)).firstOrNull()?.get("name") as String?
    }

    private fun newId(): String = UUID.randomUUID().toString()

    override fun close() = driver.close()
}

data class RelationWrite(val id: String, val created: Boolean)

data class GearRelation(
    val id: String,
    val kennung: String?,
    val status: String,
    val driverId: String,
    val drivenId: String,
    val driver: String,
    val driven: String
)
