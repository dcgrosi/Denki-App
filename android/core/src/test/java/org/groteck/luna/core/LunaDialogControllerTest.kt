package org.groteck.luna.core

import java.nio.file.Files
import java.nio.file.Path
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class LunaDialogControllerTest {
    private lateinit var directory: Path
    private lateinit var databasePath: Path
    private lateinit var driver: JdbcSqlDriver
    private lateinit var store: LunaStore
    private lateinit var controller: LunaDialogController

    @Before
    fun setUp() {
        directory = Files.createTempDirectory("luna-stage2")
        databasePath = directory.resolve("test.db")
        open()
    }

    @After
    fun tearDown() {
        driver.close()
        directory.toFile().deleteRecursively()
    }

    @Test
    fun nameIsStoredOnlyAfterApprovalAndSurvivesRestart() {
        assertEquals("candidate", controller.submit("Ich heiße Ada.").kind)
        assertTrue(controller.hasPendingDecision)
        assertEquals(0L, store.overview().nodeCount)

        assertEquals("stored", controller.submit("Ja").kind)
        assertFalse(controller.hasPendingDecision)
        assertEquals(1L, store.overview().nodeCount)
        assertEquals(1L, store.overview().entriesToday)

        restart()

        assertEquals(1L, store.overview().nodeCount)
        assertEquals(
            "Lokaler Dialog",
            driver.query("SELECT quelle FROM eintrag WHERE typ = 'name'").first()["quelle"]
        )
        controller.submit("Ich heiße Ada.")
        assertEquals("duplicate", controller.submit("ja").kind)
        assertEquals(1L, store.overview().nodeCount)
    }

    @Test
    fun rejectionAndUnknownInputDoNotWrite() {
        controller.submit("Ich heiße Ada.")
        assertEquals("candidate", controller.submit("Zahnrad A treibt Zahnrad B an.").kind)
        assertEquals(0L, store.overview().nodeCount)
        assertEquals("rejected", controller.submit("nein").kind)
        assertEquals("unknown", controller.submit("unbekannt").kind)
        assertEquals(0L, store.overview().nodeCount)
        assertEquals(0L, store.relationCount())
    }

    @Test
    fun gearDecisionCannotBeReplacedByAnotherStatement() {
        assertEquals("candidate", controller.submit(STATEMENT).kind)
        assertEquals("candidate", controller.submit("Ich heiße Ada.").kind)
        assertEquals(0L, store.overview().nodeCount)

        assertEquals("stored", controller.submit("ja").kind)

        assertEquals(2L, store.overview().nodeCount)
        assertEquals(1L, store.relationCount())
        assertEquals("Lokaler Dialog", driver.query("SELECT quelle FROM beziehung").first()["quelle"])
        assertFalse(controller.hasPendingDecision)
    }

    @Test
    fun nodeCreationValidatesAndDeduplicates() {
        assertEquals("unknown", controller.createNode(" ").kind)
        assertEquals("stored", controller.createNode(" Ada ! ").kind)
        assertEquals("duplicate", controller.createNode("Ada").kind)
        assertEquals(listOf("Ada"), store.nodeNames())
        assertEquals(
            "Lokale Oberfläche",
            driver.query("SELECT quelle FROM eintrag WHERE typ = 'knotenpunkt'").first()["quelle"]
        )

        val response = controller.submit("zeige knoten")

        assertEquals("answer", response.kind)
        assertTrue(response.text.contains("Ada"))
        assertEquals(1L, store.overview().nodeCount)
    }

    @Test
    fun overviewCountsNodesRelationsContradictionsAndToday() {
        controller.createNode("Knoten")
        controller.submit(STATEMENT)
        controller.submit("ja")
        controller.submit("Das stimmt nicht.")
        controller.submit("ja")

        val overview = store.overview()

        assertEquals(3L, overview.nodeCount)
        assertEquals(2L, overview.relationCount)
        assertEquals(1L, overview.contradictionCount)
        assertEquals(3L, overview.entriesToday)
        assertEquals(2L, overview.relationsToday)
        assertEquals(listOf("Knoten"), overview.nodeNames)
    }

    private fun restart() {
        driver.close()
        open()
    }

    private fun open() {
        driver = JdbcSqlDriver(databasePath)
        val clock = Clock.fixed(Instant.parse("2026-12-18T12:00:00Z"), ZoneOffset.UTC)
        store = LunaStore(driver, clock)
        controller = LunaDialogController(store)
    }

    companion object {
        private const val STATEMENT = "Zahnrad A treibt Zahnrad B an."
    }
}
