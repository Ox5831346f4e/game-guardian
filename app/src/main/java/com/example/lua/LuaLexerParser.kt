package com.example.lua

class LuaSyntaxException(message: String, val line: Int) : RuntimeException("Line $line: $message")

class LuaRuntimeException(message: String, val line: Int = 0) :
    RuntimeException(if (line > 0) "Line $line: $message" else message)

internal enum class TokenType {
    IDENT, NUMBER, STRING,
    LOCAL, FUNCTION, END, IF, THEN, ELSEIF, ELSE,
    WHILE, DO, FOR, IN, REPEAT, UNTIL, RETURN, BREAK,
    AND, OR, NOT, TRUE, FALSE, NIL,
    PLUS, MINUS, STAR, SLASH, PERCENT, CARET, HASH,
    DOTDOT, EQ, NEQ, LT, LTE, GT, GTE, ASSIGN,
    LPAREN, RPAREN, LBRACE, RBRACE, LBRACKET, RBRACKET,
    COMMA, SEMI, COLON, DOT, EOF
}

internal data class Token(val type: TokenType, val lexeme: String, val line: Int)

internal sealed class LuaStmt(val line: Int) {
    class LocalDecl(val names: List<String>, val values: List<LuaExpr>, line: Int) : LuaStmt(line)
    class Assign(val targets: List<LuaExpr>, val values: List<LuaExpr>, line: Int) : LuaStmt(line)
    class ExprCall(val expr: LuaExpr, line: Int) : LuaStmt(line)
    class If(
        val branches: List<Pair<LuaExpr, List<LuaStmt>>>,
        val elseBody: List<LuaStmt>,
        line: Int
    ) : LuaStmt(line)
    class While(val cond: LuaExpr, val body: List<LuaStmt>, line: Int) : LuaStmt(line)
    class Repeat(val body: List<LuaStmt>, val cond: LuaExpr, line: Int) : LuaStmt(line)
    class NumericFor(
        val varName: String,
        val start: LuaExpr,
        val stop: LuaExpr,
        val step: LuaExpr?,
        val body: List<LuaStmt>,
        line: Int
    ) : LuaStmt(line)
    class GenericFor(
        val names: List<String>,
        val iterExpr: LuaExpr,
        val body: List<LuaStmt>,
        line: Int
    ) : LuaStmt(line)
    class FuncDecl(val path: List<String>, val isLocal: Boolean, val params: List<String>, val body: List<LuaStmt>, line: Int) : LuaStmt(line)
    class Return(val values: List<LuaExpr>, line: Int) : LuaStmt(line)
    class Break(line: Int) : LuaStmt(line)
    class DoBlock(val body: List<LuaStmt>, line: Int) : LuaStmt(line)
}

internal sealed class LuaExpr(val line: Int) {
    class NilLit(line: Int) : LuaExpr(line)
    class BoolLit(val value: Boolean, line: Int) : LuaExpr(line)
    class NumLit(val value: Double, line: Int) : LuaExpr(line)
    class StrLit(val value: String, line: Int) : LuaExpr(line)
    class Ident(val name: String, line: Int) : LuaExpr(line)
    class TableLit(val entries: List<Pair<LuaExpr?, LuaExpr>>, line: Int) : LuaExpr(line)
    class FuncExpr(val params: List<String>, val body: List<LuaStmt>, line: Int) : LuaExpr(line)
    class Index(val target: LuaExpr, val key: LuaExpr, line: Int) : LuaExpr(line)
    class Call(val callee: LuaExpr, val args: List<LuaExpr>, val selfArg: LuaExpr? = null, line: Int) : LuaExpr(line)
    class Unary(val op: TokenType, val expr: LuaExpr, line: Int) : LuaExpr(line)
    class Binary(val op: TokenType, val left: LuaExpr, val right: LuaExpr, line: Int) : LuaExpr(line)
}

internal object LuaLexer {
    private val keywords = mapOf(
        "local" to TokenType.LOCAL,
        "function" to TokenType.FUNCTION,
        "end" to TokenType.END,
        "if" to TokenType.IF,
        "then" to TokenType.THEN,
        "elseif" to TokenType.ELSEIF,
        "else" to TokenType.ELSE,
        "while" to TokenType.WHILE,
        "do" to TokenType.DO,
        "for" to TokenType.FOR,
        "in" to TokenType.IN,
        "repeat" to TokenType.REPEAT,
        "until" to TokenType.UNTIL,
        "return" to TokenType.RETURN,
        "break" to TokenType.BREAK,
        "and" to TokenType.AND,
        "or" to TokenType.OR,
        "not" to TokenType.NOT,
        "true" to TokenType.TRUE,
        "false" to TokenType.FALSE,
        "nil" to TokenType.NIL
    )

    fun tokenize(source: String): List<Token> {
        val tokens = ArrayList<Token>()
        var i = 0
        var line = 1
        val n = source.length

        while (i < n) {
            val c = source[i]
            when {
                c == ' ' || c == '\t' || c == '\r' -> i++
                c == '\n' -> {
                    line++
                    i++
                }
                c == '-' && i + 1 < n && source[i + 1] == '-' -> {
                    i += 2
                    if (i + 1 < n && source[i] == '[' && source[i + 1] == '[') {
                        i += 2
                        while (i + 1 < n && !(source[i] == ']' && source[i + 1] == ']')) {
                            if (source[i] == '\n') line++
                            i++
                        }
                        if (i + 1 < n) i += 2
                    } else {
                        while (i < n && source[i] != '\n') i++
                    }
                }
                c == '"' || c == '\'' -> {
                    val startLine = line
                    val quote = c
                    i++
                    val sb = StringBuilder()
                    var closed = false
                    while (i < n) {
                        val ch = source[i]
                        if (ch == '\\' && i + 1 < n) {
                            i++
                            when (val esc = source[i]) {
                                'n' -> sb.append('\n')
                                't' -> sb.append('\t')
                                'r' -> sb.append('\r')
                                '\\' -> sb.append('\\')
                                '"' -> sb.append('"')
                                '\'' -> sb.append('\'')
                                else -> sb.append(esc)
                            }
                            i++
                        } else if (ch == quote) {
                            closed = true
                            i++
                            break
                        } else {
                            if (ch == '\n') line++
                            sb.append(ch)
                            i++
                        }
                    }
                    if (!closed) throw LuaSyntaxException("Unterminated string literal", startLine)
                    tokens.add(Token(TokenType.STRING, sb.toString(), startLine))
                }
                c.isDigit() -> {
                    val start = i
                    if (c == '0' && i + 1 < n && (source[i + 1] == 'x' || source[i + 1] == 'X')) {
                        i += 2
                        while (i < n && (source[i].isDigit() || source[i] in 'a'..'f' || source[i] in 'A'..'F')) i++
                    } else {
                        while (i < n && source[i].isDigit()) i++
                        if (i < n && source[i] == '.' && i + 1 < n && source[i + 1].isDigit()) {
                            i++
                            while (i < n && source[i].isDigit()) i++
                        }
                        if (i < n && (source[i] == 'e' || source[i] == 'E')) {
                            i++
                            if (i < n && (source[i] == '+' || source[i] == '-')) i++
                            while (i < n && source[i].isDigit()) i++
                        }
                    }
                    tokens.add(Token(TokenType.NUMBER, source.substring(start, i), line))
                }
                c.isLetter() || c == '_' -> {
                    val start = i
                    while (i < n && (source[i].isLetterOrDigit() || source[i] == '_')) i++
                    val word = source.substring(start, i)
                    tokens.add(Token(keywords[word] ?: TokenType.IDENT, word, line))
                }
                else -> {
                    val two = if (i + 1 < n) source.substring(i, i + 2) else ""
                    val tok = when (two) {
                        ".." -> TokenType.DOTDOT
                        "==" -> TokenType.EQ
                        "~=" -> TokenType.NEQ
                        "<=" -> TokenType.LTE
                        ">=" -> TokenType.GTE
                        else -> null
                    }
                    if (tok != null) {
                        tokens.add(Token(tok, two, line))
                        i += 2
                    } else {
                        val single = when (c) {
                            '+' -> TokenType.PLUS
                            '-' -> TokenType.MINUS
                            '*' -> TokenType.STAR
                            '/' -> TokenType.SLASH
                            '%' -> TokenType.PERCENT
                            '^' -> TokenType.CARET
                            '#' -> TokenType.HASH
                            '<' -> TokenType.LT
                            '>' -> TokenType.GT
                            '=' -> TokenType.ASSIGN
                            '(' -> TokenType.LPAREN
                            ')' -> TokenType.RPAREN
                            '{' -> TokenType.LBRACE
                            '}' -> TokenType.RBRACE
                            '[' -> TokenType.LBRACKET
                            ']' -> TokenType.RBRACKET
                            ',' -> TokenType.COMMA
                            ';' -> TokenType.SEMI
                            ':' -> TokenType.COLON
                            '.' -> TokenType.DOT
                            else -> throw LuaSyntaxException("Unexpected character '$c'", line)
                        }
                        tokens.add(Token(single, c.toString(), line))
                        i++
                    }
                }
            }
        }
        tokens.add(Token(TokenType.EOF, "", line))
        return tokens
    }
}

internal class LuaParser(private val tokens: List<Token>) {
    private var pos = 0

    fun parseChunk(): List<LuaStmt> {
        val body = parseBlock(setOf(TokenType.EOF))
        expect(TokenType.EOF, "end of script")
        return body
    }

    private fun peek(offset: Int = 0): Token =
        tokens.getOrElse(pos + offset) { tokens.last() }

    private fun advance(): Token = tokens[pos++].also {
        if (pos > tokens.size) pos = tokens.size
    }

    private fun match(type: TokenType): Boolean {
        if (peek().type == type) {
            advance()
            return true
        }
        return false
    }

    private fun expect(type: TokenType, label: String): Token {
        val t = peek()
        if (t.type != type) {
            throw LuaSyntaxException("Expected $label, found '${t.lexeme.ifEmpty { t.type.name }}'", t.line)
        }
        return advance()
    }

    private fun parseBlock(stopTokens: Set<TokenType>): List<LuaStmt> {
        val list = ArrayList<LuaStmt>()
        while (peek().type !in stopTokens && peek().type != TokenType.EOF) {
            if (match(TokenType.SEMI)) continue
            list.add(parseStmt())
        }
        return list
    }

    private fun parseStmt(): LuaStmt {
        val t = peek()
        return when (t.type) {
            TokenType.LOCAL -> parseLocal()
            TokenType.FUNCTION -> parseFunctionDecl(isLocal = false)
            TokenType.IF -> parseIf()
            TokenType.WHILE -> parseWhile()
            TokenType.REPEAT -> parseRepeat()
            TokenType.FOR -> parseFor()
            TokenType.DO -> {
                advance()
                val body = parseBlock(setOf(TokenType.END))
                expect(TokenType.END, "'end'")
                LuaStmt.DoBlock(body, t.line)
            }
            TokenType.RETURN -> {
                advance()
                val vals = if (peek().type in setOf(TokenType.END, TokenType.ELSE, TokenType.ELSEIF, TokenType.UNTIL, TokenType.SEMI, TokenType.EOF)) {
                    emptyList()
                } else {
                    parseExprList()
                }
                match(TokenType.SEMI)
                LuaStmt.Return(vals, t.line)
            }
            TokenType.BREAK -> {
                advance()
                LuaStmt.Break(t.line)
            }
            else -> parseExprOrAssign()
        }
    }

    private fun parseLocal(): LuaStmt {
        val line = advance().line
        if (peek().type == TokenType.FUNCTION) {
            return parseFunctionDecl(isLocal = true)
        }
        val names = mutableListOf(expect(TokenType.IDENT, "variable name").lexeme)
        while (match(TokenType.COMMA)) {
            names.add(expect(TokenType.IDENT, "variable name").lexeme)
        }
        val values = if (match(TokenType.ASSIGN)) parseExprList() else emptyList()
        return LuaStmt.LocalDecl(names, values, line)
    }

    private fun parseFunctionDecl(isLocal: Boolean): LuaStmt {
        val line = expect(TokenType.FUNCTION, "'function'").line
        val path = mutableListOf(expect(TokenType.IDENT, "function name").lexeme)
        while (!isLocal && match(TokenType.DOT)) {
            path.add(expect(TokenType.IDENT, "member name").lexeme)
        }
        val params = parseParamList()
        val body = parseBlock(setOf(TokenType.END))
        expect(TokenType.END, "'end'")
        return LuaStmt.FuncDecl(path, isLocal, params, body, line)
    }

    private fun parseParamList(): List<String> {
        expect(TokenType.LPAREN, "'('")
        val params = ArrayList<String>()
        if (peek().type != TokenType.RPAREN) {
            params.add(expect(TokenType.IDENT, "parameter name").lexeme)
            while (match(TokenType.COMMA)) {
                params.add(expect(TokenType.IDENT, "parameter name").lexeme)
            }
        }
        expect(TokenType.RPAREN, "')'")
        return params
    }

    private fun parseIf(): LuaStmt {
        val line = expect(TokenType.IF, "'if'").line
        val branches = ArrayList<Pair<LuaExpr, List<LuaStmt>>>()
        val cond = parseExpr()
        expect(TokenType.THEN, "'then'")
        branches.add(cond to parseBlock(setOf(TokenType.ELSEIF, TokenType.ELSE, TokenType.END)))

        while (match(TokenType.ELSEIF)) {
            val eCond = parseExpr()
            expect(TokenType.THEN, "'then'")
            branches.add(eCond to parseBlock(setOf(TokenType.ELSEIF, TokenType.ELSE, TokenType.END)))
        }
        val elseBody = if (match(TokenType.ELSE)) {
            parseBlock(setOf(TokenType.END))
        } else emptyList()
        expect(TokenType.END, "'end'")
        return LuaStmt.If(branches, elseBody, line)
    }

    private fun parseWhile(): LuaStmt {
        val line = expect(TokenType.WHILE, "'while'").line
        val cond = parseExpr()
        expect(TokenType.DO, "'do'")
        val body = parseBlock(setOf(TokenType.END))
        expect(TokenType.END, "'end'")
        return LuaStmt.While(cond, body, line)
    }

    private fun parseRepeat(): LuaStmt {
        val line = expect(TokenType.REPEAT, "'repeat'").line
        val body = parseBlock(setOf(TokenType.UNTIL))
        expect(TokenType.UNTIL, "'until'")
        val cond = parseExpr()
        return LuaStmt.Repeat(body, cond, line)
    }

    private fun parseFor(): LuaStmt {
        val line = expect(TokenType.FOR, "'for'").line
        val first = expect(TokenType.IDENT, "loop variable").lexeme
        if (match(TokenType.ASSIGN)) {
            val start = parseExpr()
            expect(TokenType.COMMA, "','")
            val stop = parseExpr()
            val step = if (match(TokenType.COMMA)) parseExpr() else null
            expect(TokenType.DO, "'do'")
            val body = parseBlock(setOf(TokenType.END))
            expect(TokenType.END, "'end'")
            return LuaStmt.NumericFor(first, start, stop, step, body, line)
        }
        val names = mutableListOf(first)
        while (match(TokenType.COMMA)) {
            names.add(expect(TokenType.IDENT, "loop variable").lexeme)
        }
        expect(TokenType.IN, "'in'")
        val iterExpr = parseExpr()
        expect(TokenType.DO, "'do'")
        val body = parseBlock(setOf(TokenType.END))
        expect(TokenType.END, "'end'")
        return LuaStmt.GenericFor(names, iterExpr, body, line)
    }

    private fun parseExprOrAssign(): LuaStmt {
        val first = parseSuffixExpr()
        if (peek().type == TokenType.ASSIGN || peek().type == TokenType.COMMA) {
            val targets = mutableListOf(first)
            while (match(TokenType.COMMA)) {
                targets.add(parseSuffixExpr())
            }
            expect(TokenType.ASSIGN, "'='")
            val values = parseExprList()
            return LuaStmt.Assign(targets, values, first.line)
        }
        return LuaStmt.ExprCall(first, first.line)
    }

    private fun parseExprList(): List<LuaExpr> {
        val list = mutableListOf(parseExpr())
        while (match(TokenType.COMMA)) {
            list.add(parseExpr())
        }
        return list
    }

    private fun parseExpr(): LuaExpr = parseOr()

    private fun parseOr(): LuaExpr {
        var left = parseAnd()
        while (peek().type == TokenType.OR) {
            val op = advance()
            left = LuaExpr.Binary(op.type, left, parseAnd(), op.line)
        }
        return left
    }

    private fun parseAnd(): LuaExpr {
        var left = parseCmp()
        while (peek().type == TokenType.AND) {
            val op = advance()
            left = LuaExpr.Binary(op.type, left, parseCmp(), op.line)
        }
        return left
    }

    private fun parseCmp(): LuaExpr {
        var left = parseConcat()
        while (peek().type in setOf(TokenType.EQ, TokenType.NEQ, TokenType.LT, TokenType.LTE, TokenType.GT, TokenType.GTE)) {
            val op = advance()
            left = LuaExpr.Binary(op.type, left, parseConcat(), op.line)
        }
        return left
    }

    private fun parseConcat(): LuaExpr {
        val left = parseAdd()
        if (peek().type == TokenType.DOTDOT) {
            val op = advance()
            return LuaExpr.Binary(op.type, left, parseConcat(), op.line)
        }
        return left
    }

    private fun parseAdd(): LuaExpr {
        var left = parseMul()
        while (peek().type == TokenType.PLUS || peek().type == TokenType.MINUS) {
            val op = advance()
            left = LuaExpr.Binary(op.type, left, parseMul(), op.line)
        }
        return left
    }

    private fun parseMul(): LuaExpr {
        var left = parseUnary()
        while (peek().type in setOf(TokenType.STAR, TokenType.SLASH, TokenType.PERCENT)) {
            val op = advance()
            left = LuaExpr.Binary(op.type, left, parseUnary(), op.line)
        }
        return left
    }

    private fun parseUnary(): LuaExpr {
        val t = peek()
        if (t.type in setOf(TokenType.NOT, TokenType.MINUS, TokenType.HASH)) {
            advance()
            return LuaExpr.Unary(t.type, parseUnary(), t.line)
        }
        return parsePow()
    }

    private fun parsePow(): LuaExpr {
        val left = parseSuffixExpr()
        if (peek().type == TokenType.CARET) {
            val op = advance()
            return LuaExpr.Binary(op.type, left, parseUnary(), op.line)
        }
        return left
    }

    private fun parseSuffixExpr(): LuaExpr {
        var expr = parsePrimary()
        while (true) {
            expr = when (peek().type) {
                TokenType.DOT -> {
                    val line = advance().line
                    val name = expect(TokenType.IDENT, "field name").lexeme
                    LuaExpr.Index(expr, LuaExpr.StrLit(name, line), line)
                }
                TokenType.LBRACKET -> {
                    val line = advance().line
                    val key = parseExpr()
                    expect(TokenType.RBRACKET, "']'")
                    LuaExpr.Index(expr, key, line)
                }
                TokenType.COLON -> {
                    val line = advance().line
                    val method = expect(TokenType.IDENT, "method name").lexeme
                    val args = parseCallArgs()
                    val callee = LuaExpr.Index(expr, LuaExpr.StrLit(method, line), line)
                    LuaExpr.Call(callee, args, selfArg = expr, line = line)
                }
                TokenType.LPAREN, TokenType.STRING, TokenType.LBRACE -> {
                    val line = peek().line
                    val args = parseCallArgs()
                    LuaExpr.Call(expr, args, line = line)
                }
                else -> break
            }
        }
        return expr
    }

    private fun parseCallArgs(): List<LuaExpr> {
        return when (peek().type) {
            TokenType.LPAREN -> {
                advance()
                val args = if (peek().type != TokenType.RPAREN) parseExprList() else emptyList()
                expect(TokenType.RPAREN, "')'")
                args
            }
            TokenType.STRING -> listOf(parsePrimary())
            TokenType.LBRACE -> listOf(parseTableLiteral())
            else -> throw LuaSyntaxException("Expected call arguments", peek().line)
        }
    }

    private fun parsePrimary(): LuaExpr {
        val t = peek()
        return when (t.type) {
            TokenType.NIL -> { advance(); LuaExpr.NilLit(t.line) }
            TokenType.TRUE -> { advance(); LuaExpr.BoolLit(true, t.line) }
            TokenType.FALSE -> { advance(); LuaExpr.BoolLit(false, t.line) }
            TokenType.NUMBER -> {
                advance()
                val raw = t.lexeme
                val value = if (raw.startsWith("0x", ignoreCase = true)) {
                    raw.substring(2).toLongOrNull(16)?.toDouble()
                        ?: throw LuaSyntaxException("Invalid hex literal '$raw'", t.line)
                } else {
                    raw.toDoubleOrNull()
                        ?: throw LuaSyntaxException("Invalid number '$raw'", t.line)
                }
                LuaExpr.NumLit(value, t.line)
            }
            TokenType.STRING -> { advance(); LuaExpr.StrLit(t.lexeme, t.line) }
            TokenType.IDENT -> { advance(); LuaExpr.Ident(t.lexeme, t.line) }
            TokenType.LPAREN -> {
                advance()
                val inner = parseExpr()
                expect(TokenType.RPAREN, "')'")
                inner
            }
            TokenType.LBRACE -> parseTableLiteral()
            TokenType.FUNCTION -> {
                advance()
                val params = parseParamList()
                val body = parseBlock(setOf(TokenType.END))
                expect(TokenType.END, "'end'")
                LuaExpr.FuncExpr(params, body, t.line)
            }
            else -> throw LuaSyntaxException("Unexpected token '${t.lexeme.ifEmpty { t.type.name }}'", t.line)
        }
    }

    private fun parseTableLiteral(): LuaExpr {
        val line = expect(TokenType.LBRACE, "'{'").line
        val entries = ArrayList<Pair<LuaExpr?, LuaExpr>>()
        while (peek().type != TokenType.RBRACE && peek().type != TokenType.EOF) {
            val pair = if (peek().type == TokenType.LBRACKET) {
                advance()
                val k = parseExpr()
                expect(TokenType.RBRACKET, "']'")
                expect(TokenType.ASSIGN, "'='")
                k to parseExpr()
            } else if (peek().type == TokenType.IDENT && peek(1).type == TokenType.ASSIGN) {
                val id = advance()
                advance() // '='
                LuaExpr.StrLit(id.lexeme, id.line) to parseExpr()
            } else {
                null to parseExpr()
            }
            entries.add(pair)
            if (!match(TokenType.COMMA) && !match(TokenType.SEMI)) break
        }
        expect(TokenType.RBRACE, "'}'")
        return LuaExpr.TableLit(entries, line)
    }
}
