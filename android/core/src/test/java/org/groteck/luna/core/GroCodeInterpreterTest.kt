package org.groteck.luna.core

import java.nio.file.Files
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class GroCodeInterpreterTest {
    @Test
    fun goldenSuccessAndBand3LoopMatchReference() {
        assertEquals("Hallo von Luna! Ergebnis: 42\n", GroCodeInterpreter().execute(SUCCESS))
        assertEquals(
            "Runde 1\nRunde 2\nRunde 3\n",
            GroCodeInterpreter().execute("1⇒zaehler.\nSOLANGE zaehler<=3:DRUCKE„Runde “+zaehler,zaehler+1⇒zaehler.\n")
        )
    }

    @Test
    fun fullBand3ExampleMatchesHandyReference() {
        assertEquals(FULL_OUTPUT, GroCodeInterpreter().execute(FULL_EXAMPLE))
    }

    @Test
    fun goldenErrorsMatchReference() {
        assertGroError("Zeile 1: Teilen durch 0 geht nicht.", "DRUCKE(1/0).\n")
        assertGroError(
            "Zeile 1: „fehlt“ ist nicht angesagt. Erst einen Wert geben (Z3), nicht raten.",
            "DRUCKE(fehlt(1)).\n"
        )
        assertGroError(
            "Zeile 1: „fehlt“ ist nicht angesagt. Erst einen Wert geben (Z3), nicht raten.",
            "DRUCKE(fehlt).\n"
        )
    }

    @Test
    fun modulwahlMatchesAll32ReferenceCombinations() {
        val expected = listOf(
            "STOPP:WURZEL", "STOPP:WURZEL", "STOPP:WURZEL", "STOPP:WURZEL",
            "STOPP:WURZEL", "STOPP:WURZEL", "STOPP:WURZEL", "STOPP:WURZEL",
            "STOPP:WURZEL", "STOPP:WURZEL", "STOPP:WURZEL", "STOPP:WURZEL",
            "STOPP:WURZEL", "STOPP:WURZEL", "STOPP:WURZEL", "STOPP:WURZEL",
            "SCHLAFEN", "SCHLAFEN", "SCHLAFEN", "SCHLAFEN",
            "SCHLAFEN", "SCHLAFEN", "SCHLAFEN", "SCHLAFEN",
            "LUECKE", "LUECKE", "LUECKE", "LUECKE",
            "VORLEGEN", "VORLEGEN", "RUHE", "WEITER"
        )
        for (mask in 0 until 32) {
            val values = listOf(
                (mask and 16) != 0,
                (mask and 8) != 0,
                (mask and 4) != 0,
                (mask and 2) != 0,
                (mask and 1) != 0
            )
            val arguments = values.joinToString(",") { if (it) "WAHR" else "FALSCH" }
            val output = GroCodeInterpreter().execute(MODULWAHL + "DRUCKE durchlass($arguments).\n")
            assertEquals("Kombination $mask", expected[mask] + "\n", output)
        }
    }

    @Test
    fun commentsAndSealFollowHandyInterpreter() {
        val output = GroCodeInterpreter().execute("# Notiz\nDRUCKE„ok“.\nGROTECK.\n")
        assertTrue(output.startsWith("ok\n╔"))
        assertTrue(output.endsWith("╚════════════════════════════════════════════╝\n"))
    }

    @Test
    fun historySurvivesRestartAndOnlyAppends() {
        val directory = Files.createTempDirectory("luna-grocode")
        val databasePath = directory.resolve("test.db")
        val clock = Clock.fixed(Instant.parse("2026-12-18T12:00:00Z"), ZoneOffset.UTC)
        var driver = JdbcSqlDriver(databasePath)
        try {
            var history = GroCodeHistoryStore(driver, clock)
            var controller = GroCodeController(history)
            val first = controller.execute(SUCCESS)
            assertNull(first.error)
            assertEquals(1L, history.count())

            driver.close()
            driver = JdbcSqlDriver(databasePath)
            history = GroCodeHistoryStore(driver, clock)
            controller = GroCodeController(history)

            assertEquals(first.output, history.latest()!!.output)
            assertEquals(first.program, history.latest()!!.program)
            val second = controller.execute("DRUCKE(1/0).\n")
            assertEquals(1, second.error?.let { 1 } ?: 0)
            assertEquals(2L, history.count())
            assertEquals(
                "Hallo von Luna! Ergebnis: 42\n",
                driver.query("SELECT ausgabe FROM grocode_lauf WHERE id = 1").first()["ausgabe"]
            )
        } finally {
            driver.close()
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun lengthAndUnknownCharacterAreRejected() {
        assertGroError(
            "Programm ist zu lang (maximal 20000 Zeichen).",
            " ".repeat(GroCodeInterpreter.MAX_PROGRAM_LENGTH + 1)
        )
        assertGroError("Zeile 1: Das Zeichen „?“ hat noch keine Bedeutung.", "DRUCKE„x“?\n")
    }

    private fun assertGroError(expected: String, program: String) {
        try {
            GroCodeInterpreter().execute(program)
            fail("Erwarteter GroFehler fehlt: $expected")
        } catch (error: GroCodeException) {
            assertEquals(expected, error.message)
        }
    }

    companion object {
        private const val SUCCESS = "FUNKTION verdopple(x):( x*2⇒y. GIB y. ).\n" +
            "DRUCKE„Hallo von Luna! Ergebnis: “+verdopple(21).\n"
        private val FULL_EXAMPLE = """
# Weiche mit Dazu in der Bedingung
WAHR⇒regen,WAHR⇒kalt.
WENN regen,kalt:DRUCKE„nimm Regenjacke“.SONST:DRUCKE„nimm Mantel“.
950⇒preisMitRabatt.
WENN preisMitRabatt>1000:DRUCKE„Mensch entscheidet“.SONST:DRUCKE„antworte selbst“.
0.19⇒FESTsteuersatz.
FUNKTION brutto(netto):netto*(1+FESTsteuersatz)⇒summe,GIB summe.
DRUCKE„Brutto: “+brutto(100)+„ €“.
1⇒zaehler.
SOLANGE zaehler<=3:DRUCKE„Runde “+zaehler,zaehler+1⇒zaehler.
FALSCH⇒kalt.
WENN regen:(WENN kalt:DRUCKE„Jacke“.SONST:DRUCKE„Schirm“.).SONST:DRUCKE„nichts“.
FUNKTION fak(n):(WENN n<=1:GIB 1.SONST:GIB n*fak(n-1).).
DRUCKE„5! = “+fak(5).
GROTECK.
""".trimIndent()
        private val FULL_OUTPUT = """nimm Regenjacke
antworte selbst
Brutto: 119 €
Runde 1
Runde 2
Runde 3
Schirm
5! = 120
╔════════════════════════════════════════════╗
║  GroCode — Programmieren auf Deutsch       ║
║  Erfunden von Dennis C. Großer (GroTeck)   ║
║  Ausgearbeitet mit Kimi und Claude         ║
║  Sprache der Dichter und Denker.           ║
╚════════════════════════════════════════════╝
""".trimIndent() + "\n"
        private val MODULWAHL = """# Entscheidung am Durchlass. Keine eigenmächtige Aktivierung.
FUNKTION durchlass(wurzel,bedarf,angebot,erlaubt,neu):(
 WENN NICHTwurzel:GIB„STOPP:WURZEL“.
 WENN NICHTbedarf:GIB„SCHLAFEN“.
 WENN NICHTangebot:GIB„LUECKE“.
 WENN NICHTerlaubt:GIB„VORLEGEN“.
 WENN NICHTneu:GIB„RUHE“.
 GIB„WEITER“.
).
"""
    }
}
