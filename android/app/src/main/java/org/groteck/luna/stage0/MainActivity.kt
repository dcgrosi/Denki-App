package org.groteck.luna.stage0

import android.app.Activity
import android.app.AlertDialog
import android.content.res.Configuration
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.groteck.luna.core.GroCodeController
import org.groteck.luna.core.GroCodeHistoryStore
import org.groteck.luna.core.GroCodeRun
import org.groteck.luna.core.LunaDialogController
import org.groteck.luna.core.LunaOverview
import org.groteck.luna.core.LunaStore
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private lateinit var contentScroll: ScrollView
    private lateinit var content: LinearLayout
    private lateinit var decision: LinearLayout
    private lateinit var decisionCancel: Button
    private lateinit var messageInput: EditText
    private lateinit var sendButton: Button
    private lateinit var bottomNav: LinearLayout
    private lateinit var store: LunaStore
    private lateinit var controller: LunaDialogController
    private lateinit var groCodeController: GroCodeController

    private val executor = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())
    private val messages = mutableListOf<ChatMessage>()
    private var chatCard: LinearLayout? = null
    private var overview: LunaOverview? = null
    private var overviewFailed = false
    private var busy = false
    private var groCodeRunning = false
    private var destroyed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        contentScroll = findViewById(R.id.content_scroll)
        content = findViewById(R.id.content)
        decision = findViewById(R.id.decision)
        decisionCancel = findViewById(R.id.decision_cancel)
        messageInput = findViewById(R.id.message_input)
        sendButton = findViewById(R.id.send_button)
        bottomNav = findViewById(R.id.bottom_nav)
        val driver = AndroidSqlDriver(applicationContext)
        store = LunaStore(driver)
        controller = LunaDialogController(store)
        groCodeController = GroCodeController(GroCodeHistoryStore(driver))
        restoreMessages(savedInstanceState)
        setupActions()
        renderContent()
        scrollToChatEnd()
        refreshOverview()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        renderContent()
        scrollToChatEnd()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putStringArrayList(
            "messages",
            ArrayList(messages.map { (if (it.fromUser) "1:" else "0:") + it.text })
        )
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        destroyed = true
        if (::store.isInitialized) executor.execute { store.close() }
        executor.shutdown()
        super.onDestroy()
    }

    private fun setupActions() {
        sendButton.setOnClickListener { sendCurrentMessage() }
        messageInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendCurrentMessage()
                true
            } else {
                false
            }
        }
        decisionCancel.setOnClickListener { sendText("nein") }
        findViewById<Button>(R.id.dictate_button).setOnClickListener {
            showNotConnected("Diktieren")
        }
        findViewById<Button>(R.id.photo_button).setOnClickListener {
            showNotConnected("Foto")
        }
        buildNavigation()
    }

    private fun buildNavigation() {
        bottomNav.removeAllViews()
        val entries = listOf(
            "Mehr:", "Lernen", "Texte", "Fotos", "Netz", "Regeln",
            "Module", "GroCode", "Wörter", "Satzformen", "Einstellungen"
        )
        entries.forEach { label ->
            val button = Button(this).apply {
                text = label
                textSize = 12f
                isAllCaps = false
                minWidth = dp(72)
                setOnClickListener { onNavigation(label) }
            }
            bottomNav.addView(
                button,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
        }
    }

    private fun onNavigation(label: String) {
        when (label) {
            "Mehr:" -> showInfo(
                "Hilfe",
                "Schreib „hilfe“ in den Chat. Gespeichert wird nur nach deiner ausdrücklichen Freigabe."
            )
            "Netz" -> showInfo(
                "Universum",
                overview?.let { "${it.nodeCount} Knoten · ${it.relationCount} Beziehungen" }
                    ?: "Der Speicher wird noch gelesen."
            )
            "Regeln" -> showInfo(
                "Regeln",
                "Speichern nur nach ausdrücklicher Freigabe. Alte Fassungen bleiben erhalten. Alles bleibt lokal."
            )
            "Module" -> showInfo(
                "Module",
                "Verbunden: lokaler Dialog, SQLite-Speicher und GroCode-Teilumfang.\n\n" +
                    "Noch nicht portiert: Kugel, Winzling, Lernen und Modulimport."
            )
            "GroCode" -> showGroCodeDialog()
            "Einstellungen" -> showInfo(
                "Einstellungen",
                "Lokaler Speicher: luna-android.db\nKeine Cloud.\nKeine App-Berechtigungen.\n" +
                    "Diktieren und Foto sind in dieser Stufe aus."
            )
            else -> showNotConnected(label)
        }
    }

    private fun sendCurrentMessage() {
        val text = messageInput.text.toString().trim()
        if (text.isEmpty()) {
            messageInput.error = "Bitte schreib eine Nachricht."
            return
        }
        messageInput.error = null
        sendText(text)
    }

    private fun sendText(text: String) {
        if (busy) return
        messages += ChatMessage(true, text)
        messageInput.setText("")
        setBusy(true)
        renderContent()
        scrollToChatEnd()
        async({ controller.submit(text) }) { response ->
            messages += ChatMessage(
                false,
                response?.text ?: "Der lokale Vorgang ist fehlgeschlagen. Bitte versuche es erneut."
            )
            setBusy(false)
            renderContent()
            scrollToChatEnd()
            refreshOverview()
        }
    }

    private fun refreshOverview() {
        async({ store.overview() }) { result ->
            overview = result
            overviewFailed = result == null
            renderContent()
        }
    }

    private fun showNodeDialog() {
        if (busy) return
        val input = EditText(this).apply {
            hint = "Name des Knotenpunkts"
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
            setSingleLine()
            setPadding(dp(16), dp(8), dp(16), dp(8))
        }
        AlertDialog.Builder(this)
            .setTitle("+ neuer Knotenpunkt")
            .setView(input)
            .setNegativeButton("abbrechen", null)
            .setPositiveButton("Speichern") { _, _ ->
                val name = input.text.toString().trim()
                setBusy(true)
                async({ controller.createNode(name) }) { response ->
                    setBusy(false)
                    showInfo(
                        "Knotenpunkt",
                        response?.text ?: "Der lokale Vorgang ist fehlgeschlagen. Bitte versuche es erneut."
                    )
                    renderContent()
                    refreshOverview()
                }
            }
            .show()
    }

    private fun setBusy(value: Boolean) {
        busy = value
        sendButton.isEnabled = !value
        messageInput.isEnabled = !value
        updateDecision()
    }

    private fun updateDecision() {
        val pending = controller.hasPendingDecision
        decision.visibility = if (pending) View.VISIBLE else View.GONE
        decisionCancel.isEnabled = !busy
    }

    private fun renderContent() {
        content.removeAllViews()
        chatCard = null
        val wide = resources.configuration.screenWidthDp >= 840
        content.orientation = if (wide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        if (wide) {
            buildLeftCard(content, 1.0f)
            buildCenterCard(content, 1.4f)
            buildRightCard(content, 1.0f)
        } else {
            buildCenterCard(content, null)
            buildLeftCard(content, null)
            buildRightCard(content, null)
        }
        updateDecision()
    }

    private fun scrollToChatEnd() {
        val card = chatCard ?: return
        card.post {
            if (destroyed || resources.configuration.screenWidthDp >= 840) return@post
            val target = maxOf(0, card.bottom - contentScroll.height + dp(24))
            contentScroll.smoothScrollTo(0, target)
        }
    }

    private fun buildLeftCard(parent: LinearLayout, weight: Float?) {
        val card = card(parent, weight)
        button(card, "+ Lernen aus Text / Foto") { showNotConnected("Lernen aus Text / Foto") }
        button(card, "GroCode öffnen") { showGroCodeDialog() }
        section(card, "WARTET AUF DICH")
        waitTile(
            card,
            "Prüfliste",
            if (controller.hasPendingDecision) "1" else "0"
        ) {
            showInfo(
                "Prüfliste",
                if (controller.hasPendingDecision) {
                    "Ein Vorschlag wartet auf deine Entscheidung im Chat."
                } else {
                    "Keine offene Freigabe."
                }
            )
        }
        waitTile(card, "Eingang", "–") { showNotConnected("Modulimport") }
        waitTile(card, "Vermutungen", "–") { showNotConnected("Vermutungen") }
        waitTile(card, "Lücken (offene Ziele)", "–") { showNotConnected("Lücken") }
        waitTile(card, "Doppelt?", "–") { showNotConnected("Duplikatprüfung") }
        waitTile(card, "Widerspruch", overview?.contradictionCount?.toString() ?: "–") {
            showInfo(
                "Widerspruch",
                overview?.let {
                    "${it.contradictionCount} widersprochene Fassungen. Alte Fassungen bleiben erhalten."
                } ?: "Der Speicher wird noch gelesen."
            )
        }
        section(card, "MEINE KNOTENPUNKTE")
        when {
            overviewFailed -> text(card, "Knotenpunkte sind nicht lesbar.", color = resolveColor(R.color.luna_red))
            overview == null -> text(card, "Speicher wird gelesen …", color = resolveColor(R.color.luna_muted))
            overview!!.nodeNames.isEmpty() -> text(card, "Noch keine Knotenpunkte …")
            else -> overview!!.nodeNames.forEach { name -> text(card, "• $name") }
        }
        button(card, "+ neuer Knotenpunkt") { showNodeDialog() }
    }

    private fun buildCenterCard(parent: LinearLayout, weight: Float?) {
        val card = card(parent, weight)
        chatCard = card
        section(card, "Luna")
        messages.forEach { message ->
            val messageColor = if (message.fromUser) resolveColor(R.color.luna_text) else resolveColor(R.color.luna_purple)
            text(card, if (message.fromUser) "Du" else "Luna", 12f, messageColor, true)
            text(card, message.text, 16f, messageColor)
            space(card)
        }
    }

    private fun buildRightCard(parent: LinearLayout, weight: Float?) {
        val card = card(parent, weight)
        section(card, "UNIVERSUM")
        val universeText = when {
            overviewFailed -> "Speicher nicht lesbar"
            overview == null -> "Speicher wird gelesen …"
            else -> "${overview!!.nodeCount} Knoten · ${overview!!.relationCount} Beziehungen\n" +
                "Netzwerkgrafik noch nicht verbunden"
        }
        TextView(this).apply {
            text = universeText
            setTextColor(resolveColor(R.color.luna_card))
            textSize = 16f
            gravity = Gravity.CENTER
            minHeight = dp(120)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            setBackgroundResource(R.drawable.universe_background)
            card.addView(
                this,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
        }
        section(card, "ZUSTAND")
        text(
            card,
            "Sprachzentrum: aus\n" +
                "Lokaler SQLite-Speicher: ${if (overviewFailed) "Fehler" else "bereit"}\n" +
                "GroCode: lokaler Teilumfang\n" +
                "Ausgang: nichts freigegeben\nKeine Cloud · keine Freigabe nach außen",
            14f
        )
        section(card, "HEUTE")
        text(
            card,
            overview?.let { "${it.entriesToday} neue Einträge · ${it.relationsToday} neue Beziehungen" }
                ?: "Noch keine Daten gelesen.",
            14f
        )
        section(card, "FREIGABE (wem du was zeigst)")
        text(card, "privat: dieser Speicher\nArbeit: aus\nöffentlich: aus", 14f)
    }

    private fun waitTile(parent: LinearLayout, label: String, count: String, action: () -> Unit) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
            setBackgroundResource(R.drawable.tile_background)
            isClickable = true
            isFocusable = true
            contentDescription = "$label: $count"
            setOnClickListener { action() }
        }
        val params = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(4) }
        parent.addView(row, params)
        text(row, label, 14f, weight = 1f)
        TextView(this).apply {
            text = count
            setTextColor(resolveColor(R.color.luna_muted))
            textSize = 14f
            row.addView(
                this,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
        }
    }

    private fun card(parent: LinearLayout, weight: Float?): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
            setBackgroundResource(R.drawable.card_background)
        }
        val params = if (weight == null) {
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        } else {
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight)
        }
        params.setMargins(dp(4), dp(4), dp(4), dp(4))
        parent.addView(card, params)
        return card
    }

    private fun section(parent: LinearLayout, label: String) {
        text(parent, label, 13f, resolveColor(R.color.luna_muted), true).apply {
            setPadding(0, dp(12), 0, dp(4))
        }
    }

    private fun text(
        parent: ViewGroup,
        value: String,
        size: Float = 16f,
        color: Int = resolveColor(R.color.luna_text),
        bold: Boolean = false,
        weight: Float? = null
    ): TextView {
        val view = TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }
        val params = if (weight == null) {
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        } else {
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight)
        }
        parent.addView(view, params)
        return view
    }

    private fun button(parent: LinearLayout, label: String, action: () -> Unit) {
        val button = Button(this).apply {
            text = label
            isAllCaps = false
            setOnClickListener { action() }
        }
        parent.addView(
            button,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(4) }
        )
    }

    private fun space(parent: LinearLayout) {
        val view = View(this)
        parent.addView(view, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(8)))
    }

    private fun showGroCodeDialog() {
        if (groCodeRunning) return
        val input = EditText(this).apply {
            setText(GROCODE_EXAMPLE)
            hint = "GroCode-Programm"
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
            gravity = Gravity.TOP or Gravity.START
            minLines = 8
            maxLines = 12
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        val output = TextView(this).apply {
            text = getString(R.string.grocode_no_run)
            textSize = 14f
            setTextColor(resolveColor(R.color.luna_text))
            setPadding(dp(4), dp(8), dp(4), dp(4))
        }
        val view = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(4), dp(8), dp(4))
        }
        text(
            view,
            "Lokaler Teilumfang: FUNKTION, WENN/SONST, SOLANGE, ⇒, Rechnen und DRUCKE. " +
                "Programm und Lauf bleiben nur in diesem Speicher.",
            12f,
            resolveColor(R.color.luna_muted)
        )
        view.addView(
            input,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(220)).apply { topMargin = dp(8) }
        )
        view.addView(
            output,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        val dialog = AlertDialog.Builder(this)
            .setTitle("GroCode")
            .setView(view)
            .setNegativeButton("Schließen", null)
            .setPositiveButton("Ausführen", null)
            .create()
        dialog.setOnShowListener {
            val executeButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            executeButton.setOnClickListener {
                if (groCodeRunning) return@setOnClickListener
                val program = input.text.toString()
                if (program.isBlank()) {
                    input.error = "Bitte schreib ein GroCode-Programm."
                    return@setOnClickListener
                }
                input.error = null
                groCodeRunning = true
                executeButton.isEnabled = false
                output.text = getString(R.string.grocode_running)
                async({ groCodeController.execute(program) }) { run ->
                    groCodeRunning = false
                    executeButton.isEnabled = true
                    output.text = run?.let { formatGroCodeRun(it) }
                        ?: "Der lokale Vorgang ist fehlgeschlagen. Bitte versuche es erneut."
                }
            }
        }
        dialog.show()
        async({
            groCodeController.latest()?.let { formatGroCodeRun(it) } ?: getString(R.string.grocode_no_run)
        }) { latestText ->
            if (!groCodeRunning) output.text = latestText
        }
    }

    private fun formatGroCodeRun(run: GroCodeRun): String {
        val result = run.error ?: run.output.ifEmpty { "Programm beendet ohne Ausgabe." }
        return "Lauf ${run.id} · ${run.status}\n$result\n\nLokal angehängt; alte Läufe bleiben erhalten."
    }

    private fun showNotConnected(feature: String) {
        showInfo(
            "Noch nicht verbunden",
            "$feature ist in dieser Stufe noch nicht verbunden. Die Funktion wird nicht vorgetäuscht."
        )
    }

    private fun showInfo(title: String, message: String) {
        if (destroyed) return
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("OK", null)
            .show()
    }

    private fun restoreMessages(savedInstanceState: Bundle?) {
        val saved = savedInstanceState?.getStringArrayList("messages")
        if (saved.isNullOrEmpty()) {
            messages += ChatMessage(false, "Hallo, ich bin Luna. Wie heißt du?")
            return
        }
        saved.forEach { value ->
            if (value.length >= 2) {
                messages += ChatMessage(value[0] == '1', value.substring(2))
            }
        }
    }

    private fun <T : Any> async(block: () -> T, result: (T?) -> Unit) {
        executor.execute {
            val value = try {
                block()
            } catch (_: Exception) {
                null
            }
            handler.post {
                if (!destroyed) result(value)
            }
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun resolveColor(id: Int): Int = getColor(id)
}

private data class ChatMessage(val fromUser: Boolean, val text: String)

private const val GROCODE_EXAMPLE = "FUNKTION verdopple(x):( x*2⇒y. GIB y. ).\n" +
    "DRUCKE„Hallo von Luna! Ergebnis: “+verdopple(21).\n"
