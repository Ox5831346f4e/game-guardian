package com.example.lua

import com.example.data.MockMemoryEntry
import com.example.data.MockMemoryType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.abs

class MockMemoryStore {
    private val _entries = MutableStateFlow(seedEntries())
    val entries: StateFlow<List<MockMemoryEntry>> = _entries.asStateFlow()

    private val _lastSearchResults = MutableStateFlow<List<Long>>(emptyList())
    val lastSearchResults: StateFlow<List<Long>> = _lastSearchResults.asStateFlow()

    fun clearResults() {
        _lastSearchResults.value = emptyList()
    }

    fun searchNumber(queryValue: String, type: MockMemoryType? = null): List<MockMemoryEntry> {
        val current = _entries.value
        val matches = current.filter { entry ->
            (type == null || entry.type == type) && valuesMatch(entry.value, queryValue, entry.type)
        }
        _lastSearchResults.value = matches.map { it.address }
        return matches
    }

    fun refineNumber(queryValue: String, type: MockMemoryType? = null): List<MockMemoryEntry> {
        val prev = _lastSearchResults.value.toSet()
        if (prev.isEmpty()) return searchNumber(queryValue, type)
        val current = _entries.value
        val matches = current.filter { entry ->
            entry.address in prev &&
                (type == null || entry.type == type) &&
                valuesMatch(entry.value, queryValue, entry.type)
        }
        _lastSearchResults.value = matches.map { it.address }
        return matches
    }

    fun getResults(maxCount: Int): List<MockMemoryEntry> {
        val limit = maxCount.coerceIn(0, 500)
        val addrOrder = _lastSearchResults.value
        val map = _entries.value.associateBy { it.address }
        return addrOrder.mapNotNull { map[it] }.take(limit)
    }

    fun getResultsCount(): Int = _lastSearchResults.value.size

    fun readByAddress(address: Long): MockMemoryEntry? =
        _entries.value.firstOrNull { it.address == address }

    fun writeByAddress(address: Long, newValue: String, forceEvenIfFrozen: Boolean = true): Boolean {
        var changed = false
        _entries.update { list ->
            list.map { entry ->
                if (entry.address == address) {
                    changed = true
                    if (!forceEvenIfFrozen && entry.frozen) entry
                    else entry.copy(value = normalizeValue(newValue, entry.type))
                } else {
                    entry
                }
            }
        }
        return changed
    }

    fun editAll(newValue: String, type: MockMemoryType? = null): Int {
        val targets = _lastSearchResults.value.toSet()
        if (targets.isEmpty()) return 0
        var count = 0
        _entries.update { list ->
            list.map { entry ->
                if (entry.address in targets && (type == null || entry.type == type)) {
                    count++
                    entry.copy(value = normalizeValue(newValue, entry.type))
                } else {
                    entry
                }
            }
        }
        return count
    }

    fun setFrozen(address: Long, frozen: Boolean): Boolean {
        var found = false
        _entries.update { list ->
            list.map { entry ->
                if (entry.address == address) {
                    found = true
                    entry.copy(frozen = frozen)
                } else {
                    entry
                }
            }
        }
        return found
    }

    fun resetAll() {
        _entries.value = seedEntries()
        _lastSearchResults.value = emptyList()
    }

    private fun valuesMatch(actual: String, expected: String, type: MockMemoryType): Boolean {
        return when (type) {
            MockMemoryType.FLOAT, MockMemoryType.DOUBLE -> {
                val a = actual.toDoubleOrNull()
                val e = expected.toDoubleOrNull()
                if (a != null && e != null) abs(a - e) < 0.001 else actual.equals(expected, ignoreCase = true)
            }
            else -> {
                val a = actual.toDoubleOrNull()?.toLong()
                val e = expected.toDoubleOrNull()?.toLong()
                if (a != null && e != null) a == e else actual.equals(expected, ignoreCase = true)
            }
        }
    }

    private fun normalizeValue(raw: String, type: MockMemoryType): String {
        val trimmed = raw.trim()
        return when (type) {
            MockMemoryType.DWORD, MockMemoryType.QWORD, MockMemoryType.WORD, MockMemoryType.BYTE -> {
                trimmed.toDoubleOrNull()?.toLong()?.toString() ?: trimmed
            }
            MockMemoryType.FLOAT, MockMemoryType.DOUBLE -> {
                val d = trimmed.toDoubleOrNull()
                if (d == null) trimmed
                else if (d == d.toLong().toDouble()) "${d.toLong()}.0"
                else String.format("%.4f", d).trimEnd('0').trimEnd('.')
            }
        }
    }

    companion object {
        fun parseAddress(raw: String): Long? {
            val cleaned = raw.trim()
            return when {
                cleaned.startsWith("0x", ignoreCase = true) ->
                    cleaned.substring(2).toLongOrNull(16)
                else -> cleaned.toLongOrNull()
            }
        }

        fun seedEntries(): List<MockMemoryEntry> = listOf(
            MockMemoryEntry(0x1000A004L, "Player HP", "VITALS", MockMemoryType.DWORD, "100", "100"),
            MockMemoryEntry(0x1000A008L, "Max HP", "VITALS", MockMemoryType.DWORD, "100", "100"),
            MockMemoryEntry(0x1000A00CL, "Shield Energy", "VITALS", MockMemoryType.FLOAT, "75.5", "75.5"),
            MockMemoryEntry(0x1000A010L, "Stamina Pool", "VITALS", MockMemoryType.FLOAT, "100.0", "100.0"),
            MockMemoryEntry(0x1000A020L, "Gold Coins", "ECONOMY", MockMemoryType.DWORD, "1250", "1250"),
            MockMemoryEntry(0x1000A024L, "Gem Tokens", "ECONOMY", MockMemoryType.DWORD, "40", "40"),
            MockMemoryEntry(0x1000A028L, "XP Balance", "ECONOMY", MockMemoryType.QWORD, "48200", "48200"),
            MockMemoryEntry(0x1000A030L, "Move Speed", "PHYSICS", MockMemoryType.FLOAT, "1.5", "1.5"),
            MockMemoryEntry(0x1000A034L, "Jump Height", "PHYSICS", MockMemoryType.FLOAT, "3.2", "3.2"),
            MockMemoryEntry(0x1000A038L, "Gravity Scale", "PHYSICS", MockMemoryType.DOUBLE, "9.81", "9.81"),
            MockMemoryEntry(0x1000A040L, "Ammo Reserve", "COMBAT", MockMemoryType.WORD, "30", "30"),
            MockMemoryEntry(0x1000A044L, "Crit Rate %", "COMBAT", MockMemoryType.BYTE, "15", "15"),
            MockMemoryEntry(0x1000A048L, "Damage Mult", "COMBAT", MockMemoryType.FLOAT, "1.0", "1.0"),
            MockMemoryEntry(0x1000A050L, "Match Score", "SESSION", MockMemoryType.DWORD, "4200", "4200"),
            MockMemoryEntry(0x1000A054L, "Sandbox Flag", "DEBUG", MockMemoryType.BYTE, "1", "1")
        )
    }
}
