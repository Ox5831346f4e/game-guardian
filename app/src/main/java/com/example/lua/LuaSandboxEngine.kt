package com.example.lua

import com.example.data.LogLevel
import com.example.data.MockMemoryEntry
import com.example.data.MockMemoryType
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sqrt
import kotlin.random.Random

internal sealed class LuaValue {
    data object Nil : LuaValue()
    data class Bool(val value: Boolean) : LuaValue()
    data class Num(val value: Double) : LuaValue()
    data class Str(val value: String) : LuaValue()
    class Table(val map: LinkedHashMap<Any, LuaValue> = LinkedHashMap()) : LuaValue() {
        fun length(): Int {
            var i = 1
            while (map[i.toDouble()] != null && map[i.toDouble()] != Nil) i++
            return i - 1
        }
    }
    class NativeFunc(val name: String, val fn: (List<LuaValue>) -> LuaValue) : LuaValue()
    class Closure(val params: List<String>, val body: List<LuaStmt>, val env: LuaEnv) : LuaValue()

    fun isTruthy(): Boolean = when (this) {
        Nil -> false
        is Bool -> value
        else -> true
    }

    fun formatString(): String = when (this) {
        Nil -> "nil"
        is Bool -> value.toString()
        is Num -> {
            if (value.isFinite() && value == value.toLong().toDouble()) value.toLong().toString()
            else value.toString()
        }
        is Str -> value
        is Table -> "table(${map.size})"
        is NativeFunc -> "function:$name"
        is Closure -> "function"
    }

    fun asDouble(): Double? = when (this) {
        is Num -> value
        is Str -> value.trim().let {
            if (it.startsWith("0x", ignoreCase = true)) it.substring(2).toLongOrNull(16)?.toDouble()
            else it.toDoubleOrNull()
        }
        else -> null
    }

    fun keyOrNull(): Any? = when (this) {
        Nil -> null
        is Bool -> value
        is Num -> value
        is Str -> value
        else -> this
    }
}

internal class LuaEnv(private val parent: LuaEnv? = null) {
    private val vars = HashMap<String, LuaValue>()

    fun define(name: String, value: LuaValue) {
        vars[name] = value
    }

    fun get(name: String): LuaValue =
        vars[name] ?: parent?.get(name) ?: LuaValue.Nil

    fun assign(name: String, value: LuaValue) {
        if (name in vars) {
            vars[name] = value
        } else if (parent != null && parent.has(name)) {
            parent.assign(name, value)
        } else {
            vars[name] = value
        }
    }

    private fun has(name: String): Boolean = name in vars || (parent?.has(name) == true)
}

data class LuaExecutionResult(
    val success: Boolean,
    val errorMessage: String? = null,
    val toastMessage: String? = null,
    val matchCount: Int = 0,
    val stepsExecuted: Int = 0
)

class LuaSandboxEngine(
    private val memoryStore: MockMemoryStore,
    private val maxSteps: Int = 50_000
) {
    private class ReturnSignal(val values: List<LuaValue>) : RuntimeException()
    private class BreakSignal : RuntimeException()

    fun execute(
        source: String,
        targetPackage: String,
        targetAppLabel: String,
        isCancelled: () -> Boolean,
        onLog: (LogLevel, String) -> Unit
    ): LuaExecutionResult {
        val tokens = try {
            LuaLexer.tokenize(source)
        } catch (e: LuaSyntaxException) {
            onLog(LogLevel.ERROR, e.message ?: "Syntax error")
            return LuaExecutionResult(success = false, errorMessage = e.message)
        }

        val stmts = try {
            LuaParser(tokens).parseChunk()
        } catch (e: LuaSyntaxException) {
            onLog(LogLevel.ERROR, e.message ?: "Parse error")
            return LuaExecutionResult(success = false, errorMessage = e.message)
        }

        var steps = 0
        var lastToast: String? = null
        val startMs = System.currentTimeMillis()
        val global = LuaEnv()

        fun tick(line: Int) {
            steps++
            if (isCancelled()) {
                throw LuaRuntimeException("Script stopped by user.", line)
            }
            if (steps > maxSteps) {
                throw LuaRuntimeException("Sandbox step limit exceeded ($maxSteps ops).", line)
            }
        }

        installStdlib(global, onLog, startMs)
        installSandboxApis(
            global = global,
            targetPackage = targetPackage,
            targetAppLabel = targetAppLabel,
            isCancelled = isCancelled,
            onLog = onLog,
            onToast = { lastToast = it }
        )

        return try {
            evalBlock(stmts, global, ::tick)
            LuaExecutionResult(
                success = true,
                toastMessage = lastToast,
                matchCount = memoryStore.getResultsCount(),
                stepsExecuted = steps
            )
        } catch (_: ReturnSignal) {
            LuaExecutionResult(
                success = true,
                toastMessage = lastToast,
                matchCount = memoryStore.getResultsCount(),
                stepsExecuted = steps
            )
        } catch (e: LuaRuntimeException) {
            val msg = e.message ?: "Runtime error"
            onLog(LogLevel.ERROR, msg)
            LuaExecutionResult(
                success = false,
                errorMessage = msg,
                toastMessage = lastToast,
                matchCount = memoryStore.getResultsCount(),
                stepsExecuted = steps
            )
        } catch (e: Exception) {
            val msg = e.message ?: "Unexpected sandbox failure"
            onLog(LogLevel.ERROR, msg)
            LuaExecutionResult(
                success = false,
                errorMessage = msg,
                toastMessage = lastToast,
                matchCount = memoryStore.getResultsCount(),
                stepsExecuted = steps
            )
        }
    }

    private fun installStdlib(env: LuaEnv, onLog: (LogLevel, String) -> Unit, startMs: Long) {
        env.define("print", LuaValue.NativeFunc("print") { args ->
            onLog(LogLevel.INFO, args.joinToString("\t") { it.formatString() })
            LuaValue.Nil
        })
        env.define("tostring", LuaValue.NativeFunc("tostring") { args ->
            LuaValue.Str((args.firstOrNull() ?: LuaValue.Nil).formatString())
        })
        env.define("tonumber", LuaValue.NativeFunc("tonumber") { args ->
            val d = args.firstOrNull()?.asDouble()
            if (d != null) LuaValue.Num(d) else LuaValue.Nil
        })
        env.define("type", LuaValue.NativeFunc("type") { args ->
            val label = when (args.firstOrNull() ?: LuaValue.Nil) {
                LuaValue.Nil -> "nil"
                is LuaValue.Bool -> "boolean"
                is LuaValue.Num -> "number"
                is LuaValue.Str -> "string"
                is LuaValue.Table -> "table"
                is LuaValue.NativeFunc, is LuaValue.Closure -> "function"
            }
            LuaValue.Str(label)
        })
        env.define("ipairs", LuaValue.NativeFunc("ipairs") { args ->
            args.firstOrNull() as? LuaValue.Table ?: LuaValue.Table()
        })
        env.define("pairs", LuaValue.NativeFunc("pairs") { args ->
            args.firstOrNull() as? LuaValue.Table ?: LuaValue.Table()
        })

        val mathTbl = LuaValue.Table().apply {
            map["abs"] = LuaValue.NativeFunc("math.abs") { LuaValue.Num(abs(it.firstOrNull()?.asDouble() ?: 0.0)) }
            map["floor"] = LuaValue.NativeFunc("math.floor") { LuaValue.Num(floor(it.firstOrNull()?.asDouble() ?: 0.0)) }
            map["ceil"] = LuaValue.NativeFunc("math.ceil") { LuaValue.Num(ceil(it.firstOrNull()?.asDouble() ?: 0.0)) }
            map["round"] = LuaValue.NativeFunc("math.round") { LuaValue.Num(round(it.firstOrNull()?.asDouble() ?: 0.0)) }
            map["sqrt"] = LuaValue.NativeFunc("math.sqrt") { LuaValue.Num(sqrt(max(0.0, it.firstOrNull()?.asDouble() ?: 0.0))) }
            map["min"] = LuaValue.NativeFunc("math.min") { args ->
                LuaValue.Num(args.mapNotNull { it.asDouble() }.minOrNull() ?: 0.0)
            }
            map["max"] = LuaValue.NativeFunc("math.max") { args ->
                LuaValue.Num(args.mapNotNull { it.asDouble() }.maxOrNull() ?: 0.0)
            }
            map["random"] = LuaValue.NativeFunc("math.random") { args ->
                when (args.size) {
                    0 -> LuaValue.Num(Random.nextDouble())
                    1 -> {
                        val upper = max(1, (args[0].asDouble() ?: 1.0).toInt())
                        LuaValue.Num(Random.nextInt(1, upper + 1).toDouble())
                    }
                    else -> {
                        val low = (args[0].asDouble() ?: 0.0).toInt()
                        val high = max(low, (args[1].asDouble() ?: low.toDouble()).toInt())
                        LuaValue.Num(Random.nextInt(low, high + 1).toDouble())
                    }
                }
            }
            map["pi"] = LuaValue.Num(Math.PI)
        }
        env.define("math", mathTbl)

        val stringTbl = LuaValue.Table().apply {
            map["len"] = LuaValue.NativeFunc("string.len") {
                LuaValue.Num((it.firstOrNull()?.formatString()?.length ?: 0).toDouble())
            }
            map["upper"] = LuaValue.NativeFunc("string.upper") {
                LuaValue.Str((it.firstOrNull()?.formatString() ?: "").uppercase())
            }
            map["lower"] = LuaValue.NativeFunc("string.lower") {
                LuaValue.Str((it.firstOrNull()?.formatString() ?: "").lowercase())
            }
            map["sub"] = LuaValue.NativeFunc("string.sub") { args ->
                val s = args.firstOrNull()?.formatString() ?: ""
                val startIdx = ((args.getOrNull(1)?.asDouble()?.toInt() ?: 1) - 1).coerceIn(0, s.length)
                val endIdx = (args.getOrNull(2)?.asDouble()?.toInt() ?: s.length).coerceIn(0, s.length)
                if (endIdx < startIdx) LuaValue.Str("") else LuaValue.Str(s.substring(startIdx, endIdx))
            }
            map["find"] = LuaValue.NativeFunc("string.find") { args ->
                val s = args.firstOrNull()?.formatString() ?: ""
                val needle = args.getOrNull(1)?.formatString() ?: ""
                val idx = s.indexOf(needle)
                if (idx >= 0) LuaValue.Num((idx + 1).toDouble()) else LuaValue.Nil
            }
            map["format"] = LuaValue.NativeFunc("string.format") { args ->
                val fmt = args.firstOrNull()?.formatString() ?: ""
                val rest = args.drop(1).map { v ->
                    when (v) {
                        is LuaValue.Num -> if (v.value == v.value.toLong().toDouble()) v.value.toLong() else v.value
                        else -> v.formatString()
                    }
                }
                LuaValue.Str(formatLuaString(fmt, rest))
            }
        }
        env.define("string", stringTbl)

        val tableTbl = LuaValue.Table().apply {
            map["insert"] = LuaValue.NativeFunc("table.insert") { args ->
                val t = args.firstOrNull() as? LuaValue.Table ?: return@NativeFunc LuaValue.Nil
                val value = args.getOrNull(1) ?: LuaValue.Nil
                t.map[(t.length() + 1).toDouble()] = value
                LuaValue.Nil
            }
            map["remove"] = LuaValue.NativeFunc("table.remove") { args ->
                val t = args.firstOrNull() as? LuaValue.Table ?: return@NativeFunc LuaValue.Nil
                val len = t.length()
                if (len == 0) return@NativeFunc LuaValue.Nil
                t.map.remove(len.toDouble()) ?: LuaValue.Nil
            }
            map["concat"] = LuaValue.NativeFunc("table.concat") { args ->
                val t = args.firstOrNull() as? LuaValue.Table ?: return@NativeFunc LuaValue.Str("")
                val sep = args.getOrNull(1)?.formatString() ?: ""
                val sb = mutableListOf<String>()
                for (i in 1..t.length()) {
                    sb.add((t.map[i.toDouble()] ?: LuaValue.Nil).formatString())
                }
                LuaValue.Str(sb.joinToString(sep))
            }
        }
        env.define("table", tableTbl)

        val osTbl = LuaValue.Table().apply {
            map["time"] = LuaValue.NativeFunc("os.time") { LuaValue.Num((System.currentTimeMillis() / 1000L).toDouble()) }
            map["clock"] = LuaValue.NativeFunc("os.clock") { LuaValue.Num((System.currentTimeMillis() - startMs) / 1000.0) }
        }
        env.define("os", osTbl)
    }

    private fun installSandboxApis(
        global: LuaEnv,
        targetPackage: String,
        targetAppLabel: String,
        isCancelled: () -> Boolean,
        onLog: (LogLevel, String) -> Unit,
        onToast: (String) -> Unit
    ) {
        fun entryToTable(entry: MockMemoryEntry): LuaValue.Table = LuaValue.Table().apply {
            map["address"] = LuaValue.Str(entry.addressHex)
            map["rawAddress"] = LuaValue.Num(entry.address.toDouble())
            map["label"] = LuaValue.Str(entry.label)
            map["category"] = LuaValue.Str(entry.category)
            map["type"] = LuaValue.Str(entry.type.label)
            map["flags"] = LuaValue.Num(entry.type.ggConst.toDouble())
            map["value"] = entry.value.toDoubleOrNull()?.let { LuaValue.Num(it) } ?: LuaValue.Str(entry.value)
            map["freeze"] = LuaValue.Bool(entry.frozen)
        }

        fun resolveAddressArg(v: LuaValue?): Long? = when (v) {
            is LuaValue.Num -> v.value.toLong()
            is LuaValue.Str -> MockMemoryStore.parseAddress(v.value)
            else -> null
        }

        val ggTbl = LuaValue.Table().apply {
            MockMemoryType.entries.forEach { t ->
                map["TYPE_${t.label}"] = LuaValue.Num(t.ggConst.toDouble())
            }
            map["clearResults"] = LuaValue.NativeFunc("gg.clearResults") {
                memoryStore.clearResults()
                LuaValue.Nil
            }
            map["searchNumber"] = LuaValue.NativeFunc("gg.searchNumber") { args ->
                val value = args.firstOrNull()?.formatString() ?: ""
                val type = args.getOrNull(1)?.asDouble()?.toInt()?.let { MockMemoryType.fromGgType(it) }
                val matches = memoryStore.searchNumber(value, type)
                onLog(LogLevel.INFO, "gg.searchNumber($value, ${type?.label ?: "ANY"}) -> ${matches.size} hit(s)")
                LuaValue.Num(matches.size.toDouble())
            }
            map["refineNumber"] = LuaValue.NativeFunc("gg.refineNumber") { args ->
                val value = args.firstOrNull()?.formatString() ?: ""
                val type = args.getOrNull(1)?.asDouble()?.toInt()?.let { MockMemoryType.fromGgType(it) }
                val matches = memoryStore.refineNumber(value, type)
                onLog(LogLevel.INFO, "gg.refineNumber($value, ${type?.label ?: "ANY"}) -> ${matches.size} hit(s)")
                LuaValue.Num(matches.size.toDouble())
            }
            map["getResultsCount"] = LuaValue.NativeFunc("gg.getResultsCount") {
                LuaValue.Num(memoryStore.getResultsCount().toDouble())
            }
            map["getResults"] = LuaValue.NativeFunc("gg.getResults") { args ->
                val maxCount = args.firstOrNull()?.asDouble()?.toInt() ?: 100
                val list = memoryStore.getResults(maxCount)
                LuaValue.Table().apply {
                    list.forEachIndexed { idx, entry ->
                        map[(idx + 1).toDouble()] = entryToTable(entry)
                    }
                }
            }
            map["editAll"] = LuaValue.NativeFunc("gg.editAll") { args ->
                val value = args.firstOrNull()?.formatString() ?: ""
                val type = args.getOrNull(1)?.asDouble()?.toInt()?.let { MockMemoryType.fromGgType(it) }
                val count = memoryStore.editAll(value, type)
                onLog(LogLevel.INFO, "gg.editAll($value, ${type?.label ?: "ANY"}) -> edited $count slot(s)")
                LuaValue.Num(count.toDouble())
            }
            map["setValues"] = LuaValue.NativeFunc("gg.setValues") { args ->
                val tbl = args.firstOrNull() as? LuaValue.Table ?: return@NativeFunc LuaValue.Bool(false)
                var edited = 0
                for (i in 1..tbl.length()) {
                    val row = tbl.map[i.toDouble()] as? LuaValue.Table ?: continue
                    val addr = resolveAddressArg(row.map["address"] ?: row.map["rawAddress"]) ?: continue
                    val newVal = row.map["value"]?.formatString() ?: continue
                    if (memoryStore.writeByAddress(addr, newVal)) edited++
                    val freeze = row.map["freeze"]
                    if (freeze is LuaValue.Bool) memoryStore.setFrozen(addr, freeze.value)
                }
                onLog(LogLevel.INFO, "gg.setValues -> updated $edited slot(s)")
                LuaValue.Bool(edited > 0)
            }
            map["getValues"] = LuaValue.NativeFunc("gg.getValues") { args ->
                val tbl = args.firstOrNull() as? LuaValue.Table ?: return@NativeFunc LuaValue.Table()
                val out = LuaValue.Table()
                for (i in 1..tbl.length()) {
                    val row = tbl.map[i.toDouble()] as? LuaValue.Table ?: continue
                    val addr = resolveAddressArg(row.map["address"] ?: row.map["rawAddress"]) ?: continue
                    memoryStore.readByAddress(addr)?.let {
                        out.map[i.toDouble()] = entryToTable(it)
                    }
                }
                out
            }
            map["toast"] = LuaValue.NativeFunc("gg.toast") { args ->
                val msg = args.firstOrNull()?.formatString() ?: ""
                onToast(msg)
                onLog(LogLevel.TOAST, msg)
                LuaValue.Nil
            }
            map["alert"] = LuaValue.NativeFunc("gg.alert") { args ->
                val msg = args.firstOrNull()?.formatString() ?: ""
                onToast(msg)
                onLog(LogLevel.ALERT, msg)
                LuaValue.Num(1.0)
            }
            map["sleep"] = LuaValue.NativeFunc("gg.sleep") { args ->
                val ms = (args.firstOrNull()?.asDouble()?.toLong() ?: 0L).coerceIn(0L, 2000L)
                val step = 50L
                var remaining = ms
                while (remaining > 0L) {
                    if (isCancelled()) throw LuaRuntimeException("Script stopped during sleep.")
                    Thread.sleep(min(step, remaining))
                    remaining -= step
                }
                LuaValue.Nil
            }
            map["getTargetInfo"] = LuaValue.NativeFunc("gg.getTargetInfo") {
                LuaValue.Table().apply {
                    map["packageName"] = LuaValue.Str(targetPackage)
                    map["label"] = LuaValue.Str(targetAppLabel)
                    map["sandboxed"] = LuaValue.Bool(true)
                    map["mode"] = LuaValue.Str("MOCK_SANDBOX")
                }
            }
        }
        global.define("gg", ggTbl)

        val memTbl = LuaValue.Table().apply {
            map["list"] = LuaValue.NativeFunc("mem.list") {
                LuaValue.Table().apply {
                    memoryStore.entries.value.forEachIndexed { idx, entry ->
                        map[(idx + 1).toDouble()] = entryToTable(entry)
                    }
                }
            }
            map["read"] = LuaValue.NativeFunc("mem.read") { args ->
                val addr = resolveAddressArg(args.firstOrNull()) ?: return@NativeFunc LuaValue.Nil
                val entry = memoryStore.readByAddress(addr) ?: return@NativeFunc LuaValue.Nil
                entry.value.toDoubleOrNull()?.let { LuaValue.Num(it) } ?: LuaValue.Str(entry.value)
            }
            map["write"] = LuaValue.NativeFunc("mem.write") { args ->
                val addr = resolveAddressArg(args.firstOrNull()) ?: return@NativeFunc LuaValue.Bool(false)
                val newVal = args.getOrNull(1)?.formatString() ?: return@NativeFunc LuaValue.Bool(false)
                val ok = memoryStore.writeByAddress(addr, newVal)
                if (ok) onLog(LogLevel.INFO, "mem.write(0x${addr.toString(16).uppercase()}, $newVal)")
                LuaValue.Bool(ok)
            }
            map["freeze"] = LuaValue.NativeFunc("mem.freeze") { args ->
                val addr = resolveAddressArg(args.firstOrNull()) ?: return@NativeFunc LuaValue.Bool(false)
                val frozen = (args.getOrNull(1) ?: LuaValue.Bool(true)).isTruthy()
                val ok = memoryStore.setFrozen(addr, frozen)
                if (ok) onLog(LogLevel.INFO, "mem.freeze(0x${addr.toString(16).uppercase()}, $frozen)")
                LuaValue.Bool(ok)
            }
            map["search"] = LuaValue.NativeFunc("mem.search") { args ->
                val q = args.firstOrNull()?.formatString() ?: ""
                val type = args.getOrNull(1)?.formatString()?.let { label ->
                    MockMemoryType.entries.firstOrNull { it.label.equals(label, ignoreCase = true) }
                }
                val hits = memoryStore.searchNumber(q, type)
                LuaValue.Table().apply {
                    hits.forEachIndexed { idx, entry ->
                        map[(idx + 1).toDouble()] = entryToTable(entry)
                    }
                }
            }
        }
        global.define("mem", memTbl)
    }

    private fun evalBlock(stmts: List<LuaStmt>, env: LuaEnv, tick: (Int) -> Unit) {
        for (stmt in stmts) {
            evalStmt(stmt, env, tick)
        }
    }

    private fun evalStmt(stmt: LuaStmt, env: LuaEnv, tick: (Int) -> Unit) {
        tick(stmt.line)
        when (stmt) {
            is LuaStmt.LocalDecl -> {
                val vals = stmt.values.map { evalExpr(it, env, tick) }
                stmt.names.forEachIndexed { i, name ->
                    env.define(name, vals.getOrElse(i) { LuaValue.Nil })
                }
            }
            is LuaStmt.Assign -> {
                val vals = stmt.values.map { evalExpr(it, env, tick) }
                stmt.targets.forEachIndexed { i, target ->
                    val v = vals.getOrElse(i) { LuaValue.Nil }
                    when (target) {
                        is LuaExpr.Ident -> env.assign(target.name, v)
                        is LuaExpr.Index -> {
                            val tbl = evalExpr(target.target, env, tick) as? LuaValue.Table
                                ?: throw LuaRuntimeException("Attempt to index a non-table value", stmt.line)
                            val key = evalExpr(target.key, env, tick).keyOrNull()
                                ?: throw LuaRuntimeException("Table index cannot be nil", stmt.line)
                            if (v == LuaValue.Nil) tbl.map.remove(key) else tbl.map[key] = v
                        }
                        else -> throw LuaRuntimeException("Invalid assignment target", stmt.line)
                    }
                }
            }
            is LuaStmt.ExprCall -> evalExpr(stmt.expr, env, tick)
            is LuaStmt.DoBlock -> evalBlock(stmt.body, LuaEnv(env), tick)
            is LuaStmt.If -> {
                for ((cond, body) in stmt.branches) {
                    if (evalExpr(cond, env, tick).isTruthy()) {
                        evalBlock(body, LuaEnv(env), tick)
                        return
                    }
                }
                if (stmt.elseBody.isNotEmpty()) {
                    evalBlock(stmt.elseBody, LuaEnv(env), tick)
                }
            }
            is LuaStmt.While -> {
                while (evalExpr(stmt.cond, env, tick).isTruthy()) {
                    tick(stmt.line)
                    try {
                        evalBlock(stmt.body, LuaEnv(env), tick)
                    } catch (_: BreakSignal) {
                        break
                    }
                }
            }
            is LuaStmt.Repeat -> {
                do {
                    tick(stmt.line)
                    try {
                        evalBlock(stmt.body, LuaEnv(env), tick)
                    } catch (_: BreakSignal) {
                        break
                    }
                } while (!evalExpr(stmt.cond, env, tick).isTruthy())
            }
            is LuaStmt.NumericFor -> {
                val start = evalExpr(stmt.start, env, tick).asDouble()
                    ?: throw LuaRuntimeException("'for' start must be a number", stmt.line)
                val stop = evalExpr(stmt.stop, env, tick).asDouble()
                    ?: throw LuaRuntimeException("'for' limit must be a number", stmt.line)
                val step = stmt.step?.let { evalExpr(it, env, tick).asDouble() } ?: 1.0
                if (step == 0.0) throw LuaRuntimeException("'for' step cannot be zero", stmt.line)
                var cur = start
                while (if (step > 0) cur <= stop else cur >= stop) {
                    tick(stmt.line)
                    val scope = LuaEnv(env)
                    scope.define(stmt.varName, LuaValue.Num(cur))
                    try {
                        evalBlock(stmt.body, scope, tick)
                    } catch (_: BreakSignal) {
                        break
                    }
                    cur += step
                }
            }
            is LuaStmt.GenericFor -> {
                val iterVal = evalExpr(stmt.iterExpr, env, tick)
                val tbl = iterVal as? LuaValue.Table
                    ?: throw LuaRuntimeException("Expected table in generic 'for' loop", stmt.line)
                val isIpairs = stmt.iterExpr is LuaExpr.Call &&
                    (stmt.iterExpr.callee as? LuaExpr.Ident)?.name == "ipairs"

                if (isIpairs) {
                    val len = tbl.length()
                    for (i in 1..len) {
                        tick(stmt.line)
                        val scope = LuaEnv(env)
                        stmt.names.getOrNull(0)?.let { scope.define(it, LuaValue.Num(i.toDouble())) }
                        stmt.names.getOrNull(1)?.let { scope.define(it, tbl.map[i.toDouble()] ?: LuaValue.Nil) }
                        try {
                            evalBlock(stmt.body, scope, tick)
                        } catch (_: BreakSignal) {
                            break
                        }
                    }
                } else {
                    val snapshot = tbl.map.entries.toList()
                    for ((k, v) in snapshot) {
                        tick(stmt.line)
                        val scope = LuaEnv(env)
                        val kVal = when (k) {
                            is Double -> LuaValue.Num(k)
                            is String -> LuaValue.Str(k)
                            is Boolean -> LuaValue.Bool(k)
                            else -> LuaValue.Str(k.toString())
                        }
                        stmt.names.getOrNull(0)?.let { scope.define(it, kVal) }
                        stmt.names.getOrNull(1)?.let { scope.define(it, v) }
                        try {
                            evalBlock(stmt.body, scope, tick)
                        } catch (_: BreakSignal) {
                            break
                        }
                    }
                }
            }
            is LuaStmt.FuncDecl -> {
                val closure = LuaValue.Closure(stmt.params, stmt.body, env)
                if (stmt.isLocal || stmt.path.size == 1) {
                    if (stmt.isLocal) env.define(stmt.path.first(), closure)
                    else env.assign(stmt.path.first(), closure)
                } else {
                    var target = env.get(stmt.path.first()) as? LuaValue.Table
                        ?: throw LuaRuntimeException("Table '${stmt.path.first()}' not found", stmt.line)
                    for (i in 1 until stmt.path.lastIndex) {
                        target = target.map[stmt.path[i]] as? LuaValue.Table
                            ?: throw LuaRuntimeException("Nested table '${stmt.path[i]}' not found", stmt.line)
                    }
                    target.map[stmt.path.last()] = closure
                }
            }
            is LuaStmt.Return -> {
                throw ReturnSignal(stmt.values.map { evalExpr(it, env, tick) })
            }
            is LuaStmt.Break -> throw BreakSignal()
        }
    }

    private fun evalExpr(expr: LuaExpr, env: LuaEnv, tick: (Int) -> Unit): LuaValue {
        return when (expr) {
            is LuaExpr.NilLit -> LuaValue.Nil
            is LuaExpr.BoolLit -> LuaValue.Bool(expr.value)
            is LuaExpr.NumLit -> LuaValue.Num(expr.value)
            is LuaExpr.StrLit -> LuaValue.Str(expr.value)
            is LuaExpr.Ident -> env.get(expr.name)
            is LuaExpr.FuncExpr -> LuaValue.Closure(expr.params, expr.body, env)
            is LuaExpr.TableLit -> {
                val tbl = LuaValue.Table()
                var nextIdx = 1.0
                for ((kExpr, vExpr) in expr.entries) {
                    val v = evalExpr(vExpr, env, tick)
                    if (kExpr == null) {
                        tbl.map[nextIdx++] = v
                    } else {
                        val k = evalExpr(kExpr, env, tick).keyOrNull()
                        if (k != null && v != LuaValue.Nil) tbl.map[k] = v
                    }
                }
                tbl
            }
            is LuaExpr.Index -> {
                val target = evalExpr(expr.target, env, tick)
                val key = evalExpr(expr.key, env, tick).keyOrNull()
                    ?: return LuaValue.Nil
                when (target) {
                    is LuaValue.Table -> target.map[key] ?: LuaValue.Nil
                    else -> throw LuaRuntimeException("Cannot index non-table value", expr.line)
                }
            }
            is LuaExpr.Call -> {
                val callee = evalExpr(expr.callee, env, tick)
                val args = ArrayList<LuaValue>(expr.args.size + 1)
                if (expr.selfArg != null) args.add(evalExpr(expr.selfArg, env, tick))
                expr.args.forEach { args.add(evalExpr(it, env, tick)) }
                invoke(callee, args, expr.line, tick)
            }
            is LuaExpr.Unary -> {
                val v = evalExpr(expr.expr, env, tick)
                when (expr.op) {
                    TokenType.NOT -> LuaValue.Bool(!v.isTruthy())
                    TokenType.MINUS -> LuaValue.Num(-(v.asDouble()
                        ?: throw LuaRuntimeException("Cannot negate non-number", expr.line)))
                    TokenType.HASH -> when (v) {
                        is LuaValue.Str -> LuaValue.Num(v.value.length.toDouble())
                        is LuaValue.Table -> LuaValue.Num(v.length().toDouble())
                        else -> throw LuaRuntimeException("Length operator unsupported on value", expr.line)
                    }
                    else -> LuaValue.Nil
                }
            }
            is LuaExpr.Binary -> {
                if (expr.op == TokenType.AND) {
                    val l = evalExpr(expr.left, env, tick)
                    return if (!l.isTruthy()) l else evalExpr(expr.right, env, tick)
                }
                if (expr.op == TokenType.OR) {
                    val l = evalExpr(expr.left, env, tick)
                    return if (l.isTruthy()) l else evalExpr(expr.right, env, tick)
                }
                val l = evalExpr(expr.left, env, tick)
                val r = evalExpr(expr.right, env, tick)
                when (expr.op) {
                    TokenType.DOTDOT -> LuaValue.Str(l.formatString() + r.formatString())
                    TokenType.EQ -> LuaValue.Bool(luaEquals(l, r))
                    TokenType.NEQ -> LuaValue.Bool(!luaEquals(l, r))
                    TokenType.LT -> LuaValue.Bool(compareValues(l, r, expr.line) < 0)
                    TokenType.LTE -> LuaValue.Bool(compareValues(l, r, expr.line) <= 0)
                    TokenType.GT -> LuaValue.Bool(compareValues(l, r, expr.line) > 0)
                    TokenType.GTE -> LuaValue.Bool(compareValues(l, r, expr.line) >= 0)
                    TokenType.PLUS -> LuaValue.Num(requireNum(l, expr.line) + requireNum(r, expr.line))
                    TokenType.MINUS -> LuaValue.Num(requireNum(l, expr.line) - requireNum(r, expr.line))
                    TokenType.STAR -> LuaValue.Num(requireNum(l, expr.line) * requireNum(r, expr.line))
                    TokenType.SLASH -> {
                        val denom = requireNum(r, expr.line)
                        if (denom == 0.0) throw LuaRuntimeException("Division by zero", expr.line)
                        LuaValue.Num(requireNum(l, expr.line) / denom)
                    }
                    TokenType.PERCENT -> LuaValue.Num(requireNum(l, expr.line) % requireNum(r, expr.line))
                    TokenType.CARET -> LuaValue.Num(requireNum(l, expr.line).pow(requireNum(r, expr.line)))
                    else -> LuaValue.Nil
                }
            }
        }
    }

    private fun invoke(
        callee: LuaValue,
        args: List<LuaValue>,
        line: Int,
        tick: (Int) -> Unit
    ): LuaValue {
        return when (callee) {
            is LuaValue.NativeFunc -> callee.fn(args)
            is LuaValue.Closure -> {
                val scope = LuaEnv(callee.env)
                callee.params.forEachIndexed { idx, p ->
                    scope.define(p, args.getOrElse(idx) { LuaValue.Nil })
                }
                try {
                    evalBlock(callee.body, scope, tick)
                    LuaValue.Nil
                } catch (ret: ReturnSignal) {
                    ret.values.firstOrNull() ?: LuaValue.Nil
                }
            }
            else -> throw LuaRuntimeException("Attempt to call a non-function value", line)
        }
    }

    private fun requireNum(v: LuaValue, line: Int): Double =
        v.asDouble() ?: throw LuaRuntimeException("Expected number, got '${v.formatString()}'", line)

    private fun luaEquals(a: LuaValue, b: LuaValue): Boolean = when {
        a === LuaValue.Nil && b === LuaValue.Nil -> true
        a is LuaValue.Bool && b is LuaValue.Bool -> a.value == b.value
        a is LuaValue.Num && b is LuaValue.Num -> a.value == b.value
        a is LuaValue.Str && b is LuaValue.Str -> a.value == b.value
        else -> a === b
    }

    private fun compareValues(a: LuaValue, b: LuaValue, line: Int): Int {
        if (a is LuaValue.Num && b is LuaValue.Num) return a.value.compareTo(b.value)
        if (a is LuaValue.Str && b is LuaValue.Str) return a.value.compareTo(b.value)
        throw LuaRuntimeException("Cannot compare incompatible values", line)
    }

    private fun formatLuaString(format: String, args: List<Any>): String {
        var idx = 0
        val out = StringBuilder()
        var i = 0
        while (i < format.length) {
            if (format[i] == '%' && i + 1 < format.length) {
                i++
                val spec = format[i]
                if (spec == '%') {
                    out.append('%')
                } else {
                    val value = args.getOrNull(idx++)
                    when (spec) {
                        'd', 'i' -> out.append((value as? Number)?.toLong()?.toString() ?: value.toString())
                        'f' -> out.append((value as? Number)?.toDouble()?.let { String.format("%.2f", it) } ?: value.toString())
                        's' -> out.append(value?.toString() ?: "nil")
                        'x' -> out.append((value as? Number)?.toLong()?.toString(16) ?: value.toString())
                        'X' -> out.append((value as? Number)?.toLong()?.toString(16)?.uppercase() ?: value.toString())
                        else -> out.append("%$spec")
                    }
                }
            } else {
                out.append(format[i])
            }
            i++
        }
        return out.toString()
    }
}
