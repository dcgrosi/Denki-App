package org.groteck.luna.core

import java.nio.file.Files
import java.nio.file.Path
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class GearControllerTest {
    private lateinit var directory: Path
    private lateinit var databasePath: Path
    private lateinit var driver: JdbcSqlDriver
    private lateinit var store: LunaStore
    private lateinit var controller: GearController

    @Before
    fun setUp() {
        directory = Files.createTempDirectory("luna-stage1")
        databasePath = directory.resolve("test.db")
        open()
    }

    @After
    fun tearDown() {
        driver.close()
        directory.toFile().deleteRecursively()
    }

    @Test
    fun approvalBothDirectionsAndRestart() {
        assertEquals("candidate", controller.submit(STATEMENT).kind)
        assertEquals(0L, store.relationCount())
        assertEquals("stored", controller.submit("ja").kind)
        assertEquals(1L, store.relationCount())
        assertEquals("Zahnrad B", controller.submit(FORWARD_QUESTION).text)
        assertEquals("Zahnrad A", controller.submit(REVERSE_QUESTION).text)

        restart()

        assertEquals("Zahnrad B", controller.submit(FORWARD_QUESTION).text)
        assertEquals("Zahnrad A", controller.submit(REVERSE_QUESTION).text)
        assertEquals(1L, store.relationCount())
    }

    @Test
    fun duplicateDoesNotCreateSecondEdge() {
        confirmInitial()
        controller.submit(STATEMENT)
        assertEquals("duplicate", controller.submit("ja").kind)
        assertEquals(1L, store.relationCount())
    }

    @Test
    fun rejectionAndUnknownInputDoNotWrite() {
        controller.submit(STATEMENT)
        assertEquals("rejected", controller.submit("nein").kind)
        assertEquals(0L, store.relationCount())
        assertEquals("no_candidate", controller.submit("ja").kind)
        assertEquals("unknown", controller.submit("Hallo").kind)
        assertEquals(0L, store.relationCount())
    }

    @Test
    fun contradictionRemainsCandidateUntilConfirmation() {
        confirmInitial()
        val previous = store.latestGearRelation()!!

        assertEquals("candidate", controller.submit("Das stimmt nicht.").kind)
        assertEquals(1L, store.relationCount())
        assertEquals("stored", controller.submit("ja").kind)

        assertEquals(2L, store.relationCount())
        assertEquals(LunaStore.CONFIRMED, store.relationStatus(previous.id))
        val current = store.latestGearRelation()!!
        assertEquals(LunaStore.REFUTED, current.status)
        assertEquals(previous.kennung, current.kennung)
        val origins = driver.query(
            "SELECT entstanden_aus FROM beziehung WHERE id = ?",
            listOf(current.id)
        ).first()["entstanden_aus"] as String
        assertTrue(origins.contains(previous.id))
    }

    @Test
    fun databaseCopyLeavesSourceByteIdentical() {
        confirmInitial()
        driver.close()
        val sourcePath = databasePath
        val sourceBytes = Files.readAllBytes(sourcePath)
        val targetPath = directory.resolve("kopie.db")

        DatabaseFile.copy(sourcePath.toFile(), targetPath.toFile())

        assertArrayEquals(sourceBytes, Files.readAllBytes(sourcePath))
        databasePath = targetPath
        open()
        assertEquals("Zahnrad B", controller.submit(FORWARD_QUESTION).text)
        assertEquals(1L, store.relationCount())
        assertArrayEquals(sourceBytes, Files.readAllBytes(sourcePath))
    }

    @Test
    fun schemaMatchesStageZero() {
        val version = driver.query("PRAGMA user_version").first()["user_version"] as Number
        assertEquals(3, version.toInt())
        val tables = driver.query("SELECT name FROM sqlite_master WHERE type = 'table'")
            .map { it["name"] as String }
            .toSet()
        assertTrue(tables.containsAll(setOf("eintrag", "beziehung", "beleg", "wirkung")))
        val columns = driver.query("PRAGMA table_info(beziehung)").map { it["name"] as String }
        assertEquals(
            listOf(
                "id", "von", "typ", "nach", "status", "quelle", "zeitpunkt",
                "entstanden_aus", "vorher", "gilt_unter", "kennung"
            ),
            columns
        )
    }

    private fun confirmInitial() {
        controller.submit(STATEMENT)
        assertEquals("stored", controller.submit("ja").kind)
    }

    private fun restart() {
        driver.close()
        open()
    }

    private fun open() {
        driver = JdbcSqlDriver(databasePath)
        store = LunaStore(driver)
        controller = GearController(store)
    }

    companion object {
        private const val STATEMENT = "Zahnrad A treibt Zahnrad B an."
        private const val FORWARD_QUESTION = "Was wird von Zahnrad A angetrieben?"
        private const val REVERSE_QUESTION = "Was treibt Zahnrad B an?"
    }
}
