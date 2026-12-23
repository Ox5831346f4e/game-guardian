package com.example

import com.example.data.LogLevel
import com.example.data.SampleScripts
import com.example.lua.LuaSandboxEngine
import com.example.lua.MockMemoryStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LuaSandboxEngineTest {

    @Test
    fun `hp boost script searches and edits mock DWORD entries`() {
        val store = MockMemoryStore()
        val engine = LuaSandboxEngine(store)
        val logs = mutableListOf<Pair<LogLevel, String>>()
        val script = SampleScripts.all.first { it.fileName == "sandbox_hp_boost.lua" }.content

        val result = engine.execute(
            source = script,
            targetPackage = "com.x140n.injector",
            targetAppLabel = "X140N Injector",
            isCancelled = { false },
            onLog = { lvl, msg -> logs.add(lvl to msg) }
        )

        assertTrue("Expected success, got error: ${result.errorMessage}", result.success)
        assertEquals(2, result.matchCount)
        assertEquals("999", store.readByAddress(0x1000A004L)?.value)
        assertEquals("999", store.readByAddress(0x1000A008L)?.value)
        assertTrue(logs.any { it.first == LogLevel.TOAST })
    }

    @Test
    fun `speed float script edits and freezes move speed`() {
        val store = MockMemoryStore()
        val engine = LuaSandboxEngine(store)
        val script = SampleScripts.all.first { it.fileName == "speed_float_probe.lua" }.content

        val result = engine.execute(
            source = script,
            targetPackage = "com.x140n.injector",
            targetAppLabel = "X140N Injector",
            isCancelled = { false },
            onLog = { _, _ -> }
        )

        assertTrue("Expected success, got error: ${result.errorMessage}", result.success)
        val moveSpeed = store.readByAddress(0x1000A030L)
        assertEquals("2.75", moveSpeed?.value)
        assertTrue(moveSpeed?.frozen == true)
    }

    @Test
    fun `gold economy script increments gold coins`() {
        val store = MockMemoryStore()
        val engine = LuaSandboxEngine(store)
        val script = SampleScripts.all.first { it.fileName == "gold_economy_audit.lua" }.content

        val result = engine.execute(
            source = script,
            targetPackage = "com.x140n.injector",
            targetAppLabel = "X140N Injector",
            isCancelled = { false },
            onLog = { _, _ -> }
        )

        assertTrue("Expected success, got error: ${result.errorMessage}", result.success)
        assertEquals("6250", store.readByAddress(0x1000A020L)?.value)
    }

    @Test
    fun `infinite loop is halted by sandbox step budget`() {
        val store = MockMemoryStore()
        val engine = LuaSandboxEngine(store, maxSteps = 500)
        val result = engine.execute(
            source = "while true do end",
            targetPackage = "com.x140n.injector",
            targetAppLabel = "X140N Injector",
            isCancelled = { false },
            onLog = { _, _ -> }
        )

        assertFalse(result.success)
        assertNotNull(result.errorMessage)
        assertTrue(result.errorMessage!!.contains("limit", ignoreCase = true))
    }

    @Test
    fun `syntax error reports line number`() {
        val store = MockMemoryStore()
        val engine = LuaSandboxEngine(store)
        val result = engine.execute(
            source = "local x = 1\nif x == 1 then\n  print(x)",
            targetPackage = "com.x140n.injector",
            targetAppLabel = "X140N Injector",
            isCancelled = { false },
            onLog = { _, _ -> }
        )

        assertFalse(result.success)
        assertTrue(result.errorMessage?.startsWith("Line ") == true)
    }
}
