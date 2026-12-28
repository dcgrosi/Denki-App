package org.groteck.luna.core

class LunaDialogController(private val store: LunaStore) {
    private val gearController = GearController(store, "Lokaler Dialog")
    private var pendingName: String? = null

    val hasPendingDecision: Boolean
        get() = pendingName != null || gearController.hasPendingDecision

    fun submit(text: String): DialogResponse {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return DialogResponse("unknown", "Bitte schreib eine Nachricht.")

        pendingName?.let { name ->
            return when {
                trimmed.equals("ja", ignoreCase = true) -> confirmName(name)
                trimmed.equals("nein", ignoreCase = true) -> {
                    pendingName = null
                    DialogResponse("rejected", "Nicht gespeichert.")
                }
                else -> DialogResponse(
                    "candidate",
                    "Bitte entscheide zuerst über den offenen Vorschlag: ja oder nein."
                )
            }
        }

        if (gearController.hasPendingDecision && !isGearDecision(trimmed)) {
            return DialogResponse(
                "candidate",
                "Bitte entscheide zuerst über den offenen Vorschlag: ja oder nein."
            )
        }

        when (trimmed.lowercase()) {
            "hilfe" -> return DialogResponse(
                "answer",
                "Ich verstehe in dieser Stufe: „Ich heiße …“, „Zahnrad A treibt Zahnrad B an.“, " +
                    "die Zahnrad-Fragen, „zeige knoten“ und „hilfe“. Gespeichert wird erst nach deinem Ja."
            )
            "hallo", "hi" -> return DialogResponse(
                "answer",
                "Hallo! Ich bin Luna. Du kannst mir zum Beispiel deinen Namen sagen."
            )
            "wie heißt du?" -> return DialogResponse("answer", "Ich bin Luna.")
            "zeige knoten" -> {
                val names = store.nodeNames()
                return DialogResponse(
                    "answer",
                    if (names.isEmpty()) "Noch keine Knotenpunkte." else names.joinToString("\n")
                )
            }
        }

        NAME.matchEntire(trimmed)?.let { match ->
            val name = cleanName(match.groupValues[1])
            if (name != null) {
                pendingName = name
                return DialogResponse("candidate", "Soll ich mir den Namen „$name“ merken? (ja/nein)")
            }
        }

        val gearResponse = gearController.submit(normalizeGearDecision(trimmed))
        return DialogResponse(gearResponse.kind, gearResponse.text)
    }

    fun createNode(name: String): DialogResponse {
        val cleaned = cleanName(name)
            ?: return DialogResponse("unknown", "Bitte gib einen Namen mit höchstens 80 Zeichen ein.")
        return store.transaction {
            if (store.entryId(cleaned, "knotenpunkt") != null) {
                DialogResponse("duplicate", "Dieser Knotenpunkt ist bereits gespeichert.")
            } else {
                store.ensureEntry(cleaned, "knotenpunkt", "Lokale Oberfläche")
                DialogResponse("stored", "Knotenpunkt gespeichert.")
            }
        }
    }

    private fun confirmName(name: String): DialogResponse {
        val response = store.transaction {
            if (store.entryId(name, "name") != null) {
                DialogResponse("duplicate", "Diesen Namen kenne ich bereits.")
            } else {
                store.ensureEntry(name, "name", "Lokaler Dialog")
                DialogResponse("stored", "Namen gespeichert. Er bleibt auf diesem Gerät.")
            }
        }
        pendingName = null
        return response
    }

    private fun isGearDecision(text: String): Boolean =
        text.equals("ja", ignoreCase = true) ||
            text.equals("nein", ignoreCase = true) ||
            text.equals("Das stimmt nicht.", ignoreCase = true)

    private fun normalizeGearDecision(text: String): String = when {
        text.equals("ja", ignoreCase = true) -> "ja"
        text.equals("nein", ignoreCase = true) -> "nein"
        text.equals("Das stimmt nicht.", ignoreCase = true) -> "Das stimmt nicht."
        else -> text
    }

    private fun cleanName(value: String): String? {
        val cleaned = value.trim().trimEnd('.', '!').trim()
        return cleaned.takeIf {
            it.isNotEmpty() && it.length <= 80 && it.none { char -> Character.isISOControl(char) }
        }
    }

    companion object {
        private val NAME = Regex(
            "^(?:ich heiße|ich bin|mein name ist)\\s+(.+?)[.!]?$",
            RegexOption.IGNORE_CASE
        )
    }
}

data class DialogResponse(val kind: String, val text: String)
