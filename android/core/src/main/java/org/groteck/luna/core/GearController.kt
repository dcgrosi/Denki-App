package org.groteck.luna.core

class GearController(
    private val store: LunaStore,
    private val quelle: String = "Synthetischer Test"
) {
    private data class Candidate(val driver: String, val driven: String, val contradiction: Boolean = false)

    private val statement = Regex("^Zahnrad\\s+(.+?)\\s+treibt\\s+Zahnrad\\s+(.+?)\\s+an\\.$")
    private val forwardQuestion = Regex("^Was wird von Zahnrad (.+?) angetrieben\\?$")
    private val reverseQuestion = Regex("^Was treibt Zahnrad (.+?) an\\?$")
    private var candidate: Candidate? = null

    val hasPendingDecision: Boolean
        get() = candidate != null

    fun submit(text: String): GearResponse {
        val trimmed = text.trim()
        if (trimmed == "ja") return confirm()
        if (trimmed == "nein") return reject()
        if (trimmed == "Das stimmt nicht.") return contradict()

        forwardQuestion.matchEntire(trimmed)?.let { match ->
            val name = "Zahnrad ${match.groupValues[1].trim()}"
            return answer(store.drivenBy(name))
        }
        reverseQuestion.matchEntire(trimmed)?.let { match ->
            val name = "Zahnrad ${match.groupValues[1].trim()}"
            return answer(store.driverFor(name))
        }
        statement.matchEntire(trimmed)?.let { match ->
            val driver = "Zahnrad ${match.groupValues[1].trim()}"
            val driven = "Zahnrad ${match.groupValues[2].trim()}"
            if (driver == driven) return GearResponse("unknown", "Ein Zahnrad kann nicht sich selbst antreiben.")
            candidate = Candidate(driver, driven)
            return GearResponse("candidate", "$driver treibt $driven an.\nSoll ich das speichern? (ja/nein)")
        }
        return GearResponse("unknown", "Das habe ich nicht erkannt. Ich rate nicht.")
    }

    private fun confirm(): GearResponse {
        val current = candidate ?: return GearResponse("no_candidate", "Es gibt keinen offenen Kandidaten.")
        val response = store.transaction {
            val driverId = store.ensureEntry(current.driver, quelle = quelle)
            val drivenId = store.ensureEntry(current.driven, quelle = quelle)
            if (current.contradiction) {
                val previous = store.findRelation(driverId, "treibt_an", drivenId)
                    ?: return@transaction GearResponse("no_candidate", "Der ursprüngliche Zusammenhang fehlt.")
                store.addRelationIfAbsent(
                    von = driverId,
                    typ = "treibt_an",
                    nach = drivenId,
                    status = LunaStore.REFUTED,
                    quelle = quelle,
                    entstandenAus = listOf(previous["id"] as String),
                    kennung = previous["kennung"] as String?
                )
                GearResponse("stored", "Widerspruch als neue Fassung gespeichert. Die alte Fassung bleibt erhalten.")
            } else {
                val result = store.addRelationIfAbsent(driverId, "treibt_an", drivenId, quelle = quelle)
                if (result.created) {
                    GearResponse("stored", "Gespeichert.")
                } else {
                    GearResponse("duplicate", "Das ist bereits gespeichert.")
                }
            }
        }
        candidate = null
        return response
    }

    private fun reject(): GearResponse {
        candidate = null
        return GearResponse("rejected", "Nicht gespeichert.")
    }

    private fun contradict(): GearResponse {
        val current = candidate
        if (current != null) {
            candidate = current.copy(contradiction = true)
        } else {
            val latest = store.latestGearRelation()
                ?: return GearResponse("unknown", "Es gibt keinen gespeicherten Zahnrad-Zusammenhang.")
            candidate = Candidate(latest.driver, latest.driven, contradiction = true)
        }
        return GearResponse("candidate", "Widerspruch nur als Kandidat notiert. Soll ich ihn speichern? (ja/nein)")
    }

    private fun answer(name: String?): GearResponse =
        GearResponse("answer", name ?: "Dazu steht nichts im Speicher.")
}

data class GearResponse(val kind: String, val text: String)
