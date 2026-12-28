package org.groteck.luna.core

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

class GroCodeInterpreter {
    fun execute(source: String): String {
        if (source.length > MAX_PROGRAM_LENGTH) {
            throw GroCodeException("Programm ist zu lang (maximal $MAX_PROGRAM_LENGTH Zeichen).")
        }
        val statements = Parser(Tokenizer(source).tokenize()).parseProgram()
        return Runner().run(statements)
    }

    companion object {
        const val MAX_PROGRAM_LENGTH = 20000
        internal const val MAX_LOOP_ROUNDS = 100000
        internal const val MAX_CALL_DEPTH = 1000
        internal const val MAX_STEPS = 100000
        internal val KEYWORDS = listOf(
            "FUNKTION", "SOLANGE", "GROTECK", "DRUCKE", "FALSCH", "NICHTS",
            "NICHT", "SONST", "WENN", "WAHR", "ODER", "GIB", "UND"
        )
        internal val RESERVED = setOf("FÜR", "BIS", "VON")
        internal val CONSTANTS = mapOf<String, Any?>("WAHR" to true, "FALSCH" to false, "NICHTS" to null)
        internal val SEAL = """╔════════════════════════════════════════════╗
║  GroCode — Programmieren auf Deutsch       ║
║  Erfunden von Dennis C. Großer (GroTeck)   ║
║  Ausgearbeitet mit Kimi und Claude         ║
║  Sprache der Dichter und Denker.           ║
╚════════════════════════════════════════════╝"""
    }
}

class GroCodeException(message: String) : Exception(message)

private enum class TokenKind {
    COMMAND, NAME, NUMBER, TEXT, SYMBOL, END, EOF
}

private data class Token(val kind: TokenKind, val value: String?, val line: Int)

private class Tokenizer(private val source: String) {
    fun tokenize(): List<Token> {
        val tokens = mutableListOf<Token>()
        var index = 0
        var line = 1
        var parentheses = 0
        while (index < source.length) {
            val char = source[index]
            if (char == '\n') {
                line++
                index++
                continue
            }
            if (char.isWhitespace()) {
                index++
                continue
            }
            if (char == '#') {
                while (index < source.length && source[index] != '\n') index++
                continue
            }
            val textEnd = when (char) {
                '„' -> "“”\""
                '“' -> "”\""
                '"' -> "\""
                else -> null
            }
            if (textEnd != null) {
                var end = index + 1
                while (end < source.length && !textEnd.contains(source[end])) end++
                if (end >= source.length) {
                    throw GroCodeException("Zeile $line: Text geöffnet, aber nie geschlossen (P2).")
                }
                val text = source.substring(index + 1, end)
                tokens += Token(TokenKind.TEXT, text, line)
                line += text.count { it == '\n' }
                index = end + 1
                continue
            }
            if (char.isDigit()) {
                val start = index
                var end = index
                while (end < source.length && source[end].isDigit()) end++
                if (end + 1 < source.length && source[end] == '.' && source[end + 1].isDigit()) {
                    end++
                    while (end < source.length && source[end].isDigit()) end++
                }
                if (parentheses == 0 && end + 1 < source.length && source[end] == ',' && source[end + 1].isDigit()) {
                    val wrong = source.substring(start, end + 2)
                    throw GroCodeException(
                        "Zeile $line: „$wrong…“: Komma ist keine Zahl (P6). Dezimalzahl mit Punkt schreiben."
                    )
                }
                tokens += Token(TokenKind.NUMBER, source.substring(start, end), line)
                index = end
                continue
            }
            if (char.isLetter() || char == '_') {
                var end = index
                while (end < source.length && (source[end].isLetter() || source[end].isDigit() || source[end] == '_')) end++
                tokens += splitWord(source.substring(index, end), line)
                index = end
                continue
            }
            val pair = source.substring(index, minOf(index + 2, source.length))
            if (pair in setOf("=>", "<=", ">=")) {
                tokens += Token(TokenKind.SYMBOL, if (pair == "=>") "⇒" else pair, line)
                index += 2
                continue
            }
            if (char == '.' || char == '!') {
                tokens += Token(TokenKind.END, char.toString(), line)
                index++
                continue
            }
            if (char == '(' || char == ')') {
                parentheses += if (char == '(') 1 else -1
            }
            if ("⇒<>=+-*/(),:".contains(char)) {
                tokens += Token(TokenKind.SYMBOL, char.toString(), line)
                index++
                continue
            }
            if (char == '≤' || char == '≥') {
                tokens += Token(TokenKind.SYMBOL, if (char == '≤') "<=" else ">=", line)
                index++
                continue
            }
            if (char == '→') {
                throw GroCodeException("Zeile $line: „→“ ist kein Zuweisungszeichen. Bitte ⇒ benutzen.")
            }
            throw GroCodeException("Zeile $line: Das Zeichen „$char“ hat noch keine Bedeutung.")
        }
        tokens += Token(TokenKind.EOF, null, line)
        return tokens
    }

    private fun splitWord(word: String, line: Int): List<Token> {
        if (word in GroCodeInterpreter.RESERVED) {
            throw GroCodeException("Zeile $line: „$word“ ist reserviert und kommt später.")
        }
        for (command in GroCodeInterpreter.KEYWORDS) {
            if (word == command) return listOf(Token(TokenKind.COMMAND, command, line))
            if (word.startsWith(command)) {
                val rest = word.substring(command.length)
                if (rest[0].isLowerCase() || (rest[0].isUpperCase() && rest.length > 1 && rest[1].isLowerCase())) {
                    return listOf(Token(TokenKind.COMMAND, command, line)) + splitWord(rest, line)
                }
            }
        }
        return listOf(Token(TokenKind.NAME, word, line))
    }
}

private sealed interface Expression
private data class LiteralExpression(val value: Any?) : Expression
private data class NameExpression(val name: String, val line: Int) : Expression
private data class CallExpression(val name: String, val arguments: List<Expression>, val line: Int) : Expression
private data class UnaryExpression(val operator: String, val value: Expression, val line: Int) : Expression
private data class BinaryExpression(
    val operator: String,
    val left: Expression,
    val right: Expression,
    val line: Int
) : Expression

private sealed interface Statement
private data class PrintStatement(val value: Expression) : Statement
private data class AssignStatement(val name: String, val value: Expression) : Statement
private data class ExpressionStatement(val value: Expression) : Statement
private data class IfStatement(
    val condition: Expression,
    val thenBranch: List<Statement>,
    val elseBranch: List<Statement>?
) : Statement
private data class WhileStatement(val condition: Expression, val body: List<Statement>, val line: Int) : Statement
private data class FunctionStatement(val name: String, val parameters: List<String>, val body: List<Statement>) : Statement
private data class ReturnStatement(val value: Expression) : Statement
private data class BlockStatement(val statements: List<Statement>) : Statement
private object SealStatement : Statement

private class Parser(private val tokens: List<Token>) {
    private var index = 0
    private val scopes = mutableListOf<MutableSet<String>>(mutableSetOf())
    private val functions = mutableMapOf<String, Int>()
    private var inFunction = false

    fun parseProgram(): List<Statement> {
        val statements = mutableListOf<Statement>()
        while (!isKind(TokenKind.EOF)) statements += parseStatement()
        return statements
    }

    private fun parseStatement(): Statement {
        if (isCommand("WENN")) return parseIf()
        if (isCommand("SONST")) {
            val token = current()
            throw error(token.line, "SONST ohne WENN davor (P1: ohne zwei keine drei).")
        }
        if (isCommand("SOLANGE")) return parseWhile()
        if (isCommand("FUNKTION")) return parseFunction()
        if (isCommand("GROTECK")) {
            index++
            take(TokenKind.END, error = "GROTECK ohne Punkt am Ende (P3).")
            return SealStatement
        }
        val actions = parseActions()
        take(TokenKind.END, error = "Satz ohne Punkt am Ende (P3).")
        return BlockStatement(actions)
    }

    private fun parseIf(): Statement {
        index++
        val condition = parseCondition()
        take(TokenKind.SYMBOL, ":", "Nach der WENN-Bedingung fehlt der Doppelpunkt.")
        val thenBranch = parseActions()
        take(TokenKind.END, error = "WENN-Satz ohne Punkt am Ende (P3).")
        var elseBranch: List<Statement>? = null
        if (isCommand("SONST")) {
            index++
            take(TokenKind.SYMBOL, ":", "Nach SONST fehlt der Doppelpunkt.")
            elseBranch = parseActions()
            take(TokenKind.END, error = "SONST-Satz ohne Punkt am Ende (P3).")
        }
        return IfStatement(condition, thenBranch, elseBranch)
    }

    private fun parseWhile(): Statement {
        val start = take(TokenKind.COMMAND, "SOLANGE")
        val condition = parseCondition()
        take(TokenKind.SYMBOL, ":", "Nach der SOLANGE-Bedingung fehlt der Doppelpunkt.")
        val body = parseActions()
        take(TokenKind.END, error = "SOLANGE-Satz ohne Punkt am Ende (P3).")
        return WhileStatement(condition, body, start.line)
    }

    private fun parseFunction(): Statement {
        val start = take(TokenKind.COMMAND, "FUNKTION")
        if (inFunction) throw error(start.line, "FUNKTION in FUNKTION geht noch nicht.")
        val nameToken = take(TokenKind.NAME, error = "Nach FUNKTION fehlt der Name.")
        val name = nameToken.value!!
        if (isDeclared(name) || functions.containsKey(name)) {
            throw error(nameToken.line, "„$name“ gibt es schon (R5: nie überschreiben).")
        }
        val parameters = mutableListOf<String>()
        if (isSymbol("(")) {
            index++
            while (!isSymbol(")")) {
                parameters += take(TokenKind.NAME, error = "In der Klammer gehört ein Name.").value!!
                if (!isSymbol(")")) take(TokenKind.SYMBOL, ",")
            }
            index++
        }
        take(TokenKind.SYMBOL, ":", "Nach dem Funktionsnamen fehlt der Doppelpunkt.")
        functions[name] = parameters.size
        scopes += parameters.toMutableSet()
        inFunction = true
        val body = try {
            parseActions()
        } finally {
            inFunction = false
            scopes.removeAt(scopes.lastIndex)
        }
        take(TokenKind.END, error = "FUNKTION ohne Punkt am Ende (P3).")
        return FunctionStatement(name, parameters, body)
    }

    private fun parseActions(): List<Statement> {
        val actions = mutableListOf<Statement>()
        while (true) {
            if (isCommand("GIB")) {
                val token = current()
                if (!inFunction) throw error(token.line, "GIB geht nur in einer FUNKTION.")
                index++
                actions += ReturnStatement(parseExpression())
                if (!isKind(TokenKind.END)) {
                    throw error(token.line, "Nach GIB ist die FUNKTION zu Ende, hier muss der Punkt kommen.")
                }
                return actions
            }
            actions += parseAction()
            if (isSymbol(",")) {
                index++
                continue
            }
            return actions
        }
    }

    private fun parseAction(): Statement {
        val token = current()
        if (isCommand("DRUCKE")) {
            index++
            if (isSymbol(":")) index++
            return PrintStatement(parseExpression())
        }
        if (isSymbol("(") && isBlock()) return parseBlock()
        if (token.kind == TokenKind.COMMAND && token.value in setOf("WENN", "SOLANGE", "FUNKTION", "SONST", "GROTECK")) {
            throw error(token.line, "${token.value} in einem anderen Satz bitte in Klammern setzen: (${token.value} … .)")
        }
        if (token.kind == TokenKind.END) throw error(token.line, "Hier fehlt eine Aktion vor dem Punkt.")
        val start = index
        val value = parseExpression()
        if (isSymbol("⇒")) {
            index++
            val target = take(TokenKind.NAME, error = "Nach ⇒ muss ein Name kommen.")
            val name = target.value!!
            if (name.startsWith("FEST") && isDeclared(name)) {
                throw error(token.line, "„$name“ ist FEST und darf nicht geändert werden.")
            }
            if (functions.containsKey(name)) throw error(token.line, "„$name“ ist eine FUNKTION, kein Ding.")
            scopes.last() += name
            return AssignStatement(name, value)
        }
        val first = tokens[start]
        if (first.kind == TokenKind.NAME && functions.containsKey(first.value)) return ExpressionStatement(value)
        throw error(token.line, "Dieser Ausdruck tut nichts. Fehlt ⇒name oder DRUCKE?")
    }

    private fun isBlock(): Boolean {
        var depth = 0
        var cursor = index
        while (tokens[cursor].kind != TokenKind.EOF) {
            val token = tokens[cursor]
            if (token.kind == TokenKind.SYMBOL && token.value == "(") {
                depth++
            } else if (token.kind == TokenKind.SYMBOL && token.value == ")") {
                depth--
                if (depth == 0) return false
            } else if (token.kind == TokenKind.END && depth == 1) {
                return true
            }
            cursor++
        }
        return false
    }

    private fun parseBlock(): Statement {
        val opening = take(TokenKind.SYMBOL, "(")
        val statements = mutableListOf<Statement>()
        while (!isSymbol(")")) {
            if (isKind(TokenKind.EOF)) {
                throw error(opening.line, "Klammer geöffnet, aber nie geschlossen (P2).")
            }
            statements += parseStatement()
        }
        index++
        return BlockStatement(statements)
    }

    private fun parseCondition(): Expression {
        var value = parseExpression()
        while (isSymbol(",")) {
            index++
            value = BinaryExpression("UND", value, parseExpression(), current().line)
        }
        return value
    }

    private fun parseExpression(): Expression {
        var left = parseAnd()
        while (isCommand("ODER")) {
            index++
            left = BinaryExpression("ODER", left, parseAnd(), current().line)
        }
        return left
    }

    private fun parseAnd(): Expression {
        var left = parseNot()
        while (isCommand("UND")) {
            index++
            left = BinaryExpression("UND", left, parseNot(), current().line)
        }
        return left
    }

    private fun parseNot(): Expression {
        if (isCommand("NICHT")) {
            val token = current()
            index++
            return UnaryExpression("NICHT", parseNot(), token.line)
        }
        return parseComparison()
    }

    private fun parseComparison(): Expression {
        var left = parseSum()
        if (current().kind == TokenKind.SYMBOL && current().value in setOf("=", "<", ">", "<=", ">=")) {
            val operator = take(TokenKind.SYMBOL)
            left = BinaryExpression(operator.value!!, left, parseSum(), operator.line)
        }
        return left
    }

    private fun parseSum(): Expression {
        var left = parseProduct()
        while (current().kind == TokenKind.SYMBOL && current().value in setOf("+", "-")) {
            val operator = take(TokenKind.SYMBOL)
            left = BinaryExpression(operator.value!!, left, parseProduct(), operator.line)
        }
        return left
    }

    private fun parseProduct(): Expression {
        var left = parsePrimary()
        while (current().kind == TokenKind.SYMBOL && current().value in setOf("*", "/")) {
            val operator = take(TokenKind.SYMBOL)
            left = BinaryExpression(operator.value!!, left, parsePrimary(), operator.line)
        }
        return left
    }

    private fun parsePrimary(): Expression {
        val token = current()
        if (isSymbol("-")) {
            index++
            return UnaryExpression("MINUS", parsePrimary(), token.line)
        }
        if (token.kind == TokenKind.NUMBER) {
            index++
            val value = try {
                if (token.value!!.contains('.')) token.value!!.toDouble() else token.value!!.toLong()
            } catch (_: NumberFormatException) {
                throw error(token.line, "Zahl „${token.value}“ ist nicht lesbar.")
            }
            return LiteralExpression(value)
        }
        if (token.kind == TokenKind.TEXT) {
            index++
            return LiteralExpression(token.value)
        }
        if (token.kind == TokenKind.COMMAND && token.value in GroCodeInterpreter.CONSTANTS) {
            index++
            return LiteralExpression(GroCodeInterpreter.CONSTANTS[token.value])
        }
        if (isSymbol("(")) {
            index++
            val value = parseCondition()
            take(TokenKind.SYMBOL, ")", "Klammer geöffnet, aber nicht geschlossen (P2).")
            return value
        }
        if (token.kind == TokenKind.NAME) {
            index++
            val name = token.value!!
            if (functions.containsKey(name)) {
                val arguments = mutableListOf<Expression>()
                if (isSymbol("(")) {
                    index++
                    while (!isSymbol(")")) {
                        arguments += parseExpression()
                        if (!isSymbol(")")) {
                            take(TokenKind.SYMBOL, ",", "Zwischen zwei Werten in der Klammer fehlt das Komma.")
                        }
                    }
                    index++
                }
                val expected = functions[name]!!
                if (arguments.size != expected) {
                    throw error(token.line, "„$name“ braucht $expected Wert(e), bekommen: ${arguments.size}.")
                }
                return CallExpression(name, arguments, token.line)
            }
            if (!isDeclared(name)) {
                throw error(token.line, "„$name“ ist nicht angesagt. Erst einen Wert geben (Z3), nicht raten.")
            }
            return NameExpression(name, token.line)
        }
        throw error(token.line, "Hier fehlt ein Wert, gefunden: „${found(token)}“.")
    }

    private fun current(): Token = tokens[index]

    private fun isKind(kind: TokenKind): Boolean = current().kind == kind

    private fun isCommand(value: String): Boolean = current().kind == TokenKind.COMMAND && current().value == value

    private fun isSymbol(value: String): Boolean = current().kind == TokenKind.SYMBOL && current().value == value

    private fun take(kind: TokenKind, value: String? = null, error: String? = null): Token {
        val token = current()
        if (token.kind != kind || (value != null && token.value != value)) {
            val expected = value ?: if (kind == TokenKind.END) "Punkt" else kind.name
            throw GroCodeException(
                "Zeile ${token.line}: ${error ?: "Hier fehlt „$expected“, gefunden: „${found(token)}“."}"
            )
        }
        index++
        return token
    }

    private fun isDeclared(name: String): Boolean = scopes.any { name in it }

    private fun found(token: Token): String = if (token.kind == TokenKind.EOF) "Ende des Programms" else token.value ?: ""

    private fun error(line: Int, message: String) = GroCodeException("Zeile $line: $message")
}

private class ReturnSignal(val value: Any?) : RuntimeException()

private class Runner {
    private val world = mutableMapOf<String, Any?>()
    private val functions = mutableMapOf<String, FunctionStatement>()
    private val output = StringBuilder()
    private var depth = 0
    private var steps = 0

    fun run(statements: List<Statement>): String {
        executeStatements(statements, world)
        return output.toString()
    }

    private fun executeStatements(statements: List<Statement>, local: MutableMap<String, Any?>) {
        statements.forEach { execute(it, local) }
    }

    private fun execute(statement: Statement, local: MutableMap<String, Any?>) {
        steps++
        if (steps > GroCodeInterpreter.MAX_STEPS) {
            throw GroCodeException("Ausführung gestoppt: zu viele Schritte.")
        }
        when (statement) {
            is PrintStatement -> output.append(asGroText(evaluate(statement.value, local))).append('\n')
            is AssignStatement -> local[statement.name] = evaluate(statement.value, local)
            is ExpressionStatement -> evaluate(statement.value, local)
            is IfStatement -> {
                if (truth(evaluate(statement.condition, local))) {
                    executeStatements(statement.thenBranch, local)
                } else if (statement.elseBranch != null) {
                    executeStatements(statement.elseBranch, local)
                }
            }
            is WhileStatement -> {
                var rounds = 0
                while (truth(evaluate(statement.condition, local))) {
                    rounds++
                    if (rounds > GroCodeInterpreter.MAX_LOOP_ROUNDS) {
                        throw GroCodeException(
                            "Zeile ${statement.line}: SOLANGE läuft zu lange (über ${GroCodeInterpreter.MAX_LOOP_ROUNDS} Runden). Endlosschleife?"
                        )
                    }
                    executeStatements(statement.body, local)
                }
            }
            is FunctionStatement -> functions[statement.name] = statement
            is ReturnStatement -> throw ReturnSignal(evaluate(statement.value, local))
            is BlockStatement -> executeStatements(statement.statements, local)
            SealStatement -> output.append(GroCodeInterpreter.SEAL).append('\n')
        }
    }

    private fun evaluate(expression: Expression, local: MutableMap<String, Any?>): Any? = when (expression) {
        is LiteralExpression -> expression.value
        is NameExpression -> {
            if (local.containsKey(expression.name)) local[expression.name]
            else if (world.containsKey(expression.name)) world[expression.name]
            else throw GroCodeException("Zeile ${expression.line}: „${expression.name}“ hat an dieser Stelle noch keinen Wert.")
        }
        is CallExpression -> call(
            expression.name,
            expression.arguments.map { evaluate(it, local) },
            expression.line
        )
        is UnaryExpression -> {
            val value = evaluate(expression.value, local)
            if (expression.operator == "NICHT") !truth(value)
            else calculate("-", 0L, value, expression.line)
        }
        is BinaryExpression -> {
            if (expression.operator == "UND") {
                val left = evaluate(expression.left, local)
                if (truth(left)) evaluate(expression.right, local) else left
            } else if (expression.operator == "ODER") {
                val left = evaluate(expression.left, local)
                if (truth(left)) left else evaluate(expression.right, local)
            } else {
                val left = evaluate(expression.left, local)
                val right = evaluate(expression.right, local)
                if (expression.operator in setOf("=", "<", ">", "<=", ">=")) {
                    compare(expression.operator, left, right, expression.line)
                } else {
                    calculate(expression.operator, left, right, expression.line)
                }
            }
        }
    }

    private fun call(name: String, arguments: List<Any?>, line: Int): Any? {
        val function = functions[name]
            ?: throw GroCodeException("Zeile $line: Die FUNKTION „$name“ wurde noch nicht ausgeführt (nicht definiert).")
        if (depth >= GroCodeInterpreter.MAX_CALL_DEPTH) {
            throw GroCodeException("Zeile $line: Eine FUNKTION ruft sich endlos selbst auf.")
        }
        val local = mutableMapOf<String, Any?>()
        function.parameters.forEachIndexed { index, parameter -> local[parameter] = arguments[index] }
        depth++
        try {
            executeStatements(function.body, local)
        } catch (signal: ReturnSignal) {
            return signal.value
        } finally {
            depth--
        }
        return null
    }

    private fun compare(operator: String, left: Any?, right: Any?, line: Int): Boolean {
        if (operator == "=") {
            return if (left is Number && right is Number) {
                left.toDouble() == right.toDouble()
            } else {
                left == right
            }
        }
        val result = when {
            left is Number && right is Number -> left.toDouble().compareTo(right.toDouble())
            left is String && right is String -> left.compareTo(right)
            else -> throw GroCodeException("Zeile $line: Falsche Art von Wert (Text mit Zahl verglichen).")
        }
        return when (operator) {
            "<" -> result < 0
            ">" -> result > 0
            "<=" -> result <= 0
            ">=" -> result >= 0
            else -> false
        }
    }

    private fun calculate(operator: String, left: Any?, right: Any?, line: Int): Any {
        if (operator == "+" && (left is String || right is String)) {
            return asGroText(left) + asGroText(right)
        }
        if (left is String || right is String) {
            throw GroCodeException("Zeile $line: Mit Text geht nur +. Rechnen braucht Zahlen.")
        }
        if (left !is Number || right !is Number) {
            val message = if (operator == "+") {
                "Falsche Art von Wert (Zahl mit Wahr/Nichts addiert)."
            } else {
                "Falsche Art von Wert (Rechnen mit Nichts)."
            }
            throw GroCodeException("Zeile $line: $message")
        }
        if (operator == "/" && right.toDouble() == 0.0) {
            throw GroCodeException("Zeile $line: Teilen durch 0 geht nicht.")
        }
        if (left is Double || right is Double || operator == "/") {
            val a = left.toDouble()
            val b = right.toDouble()
            return when (operator) {
                "+" -> a + b
                "-" -> a - b
                "*" -> a * b
                "/" -> a / b
                else -> throw GroCodeException("Zeile $line: Unbekannter Rechenbefehl.")
            }
        }
        val a = left.toLong()
        val b = right.toLong()
        return when (operator) {
            "+" -> a + b
            "-" -> a - b
            "*" -> a * b
            else -> throw GroCodeException("Zeile $line: Unbekannter Rechenbefehl.")
        }
    }

    private fun truth(value: Any?): Boolean = when (value) {
        null -> false
        is Boolean -> value
        is Number -> value.toDouble() != 0.0
        is String -> value.isNotEmpty()
        else -> true
    }

    private fun asGroText(value: Any?): String = when (value) {
        null -> "NICHTS"
        is Boolean -> if (value) "WAHR" else "FALSCH"
        is Double -> {
            if (value.isFinite() && value == Math.rint(value) && abs(value) <= Long.MAX_VALUE.toDouble()) {
                value.toLong().toString()
            } else {
                BigDecimal.valueOf(value).setScale(10, RoundingMode.HALF_EVEN).stripTrailingZeros().toPlainString()
            }
        }
        else -> value.toString()
    }
}
