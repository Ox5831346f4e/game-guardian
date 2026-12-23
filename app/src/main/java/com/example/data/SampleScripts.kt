package com.example.data

object SampleScripts {
    data class BuiltinTemplate(
        val fileName: String,
        val content: String
    )

    val all: List<BuiltinTemplate> = listOf(
        BuiltinTemplate(
            fileName = "sandbox_hp_boost.lua",
            content = """
                -- X140N Sandbox Test: Search & Edit Mock Player HP
                -- Runs strictly inside X140N's simulated memory store.
                local target = gg.getTargetInfo()
                print("Target label: " .. target.packageName)

                gg.clearResults()
                gg.searchNumber(100, gg.TYPE_DWORD)
                local count = gg.getResultsCount()
                print("Initial matches for 100 (DWORD): " .. count)

                local results = gg.getResults(10)
                for i, entry in ipairs(results) do
                    print(string.format("  [%d] %s = %s", i, entry.address, tostring(entry.value)))
                end

                if count > 0 then
                    gg.editAll(999, gg.TYPE_DWORD)
                    gg.toast("Mock DWORD 100 -> 999 (" .. count .. " edited)")
                else
                    gg.toast("No mock entries matched 100")
                end
            """.trimIndent()
        ),
        BuiltinTemplate(
            fileName = "speed_float_probe.lua",
            content = """
                -- X140N Sandbox Test: Inspect & Tune Float Move Speed
                gg.clearResults()
                gg.searchNumber(1.5, gg.TYPE_FLOAT)
                local found = gg.getResults(5)
                print("Float matches for 1.5: " .. #found)

                for i, row in ipairs(found) do
                    print("Found " .. row.address .. " -> " .. tostring(row.value))
                    mem.write(row.address, 2.75)
                    mem.freeze(row.address, true)
                end

                if #found > 0 then
                    gg.toast("Move speed tuned to 2.75 and frozen")
                else
                    -- Reset hint via direct address write
                    print("Tip: reset sandbox memory to restore 1.5")
                    gg.toast("No FLOAT 1.5 found in sandbox")
                end
            """.trimIndent()
        ),
        BuiltinTemplate(
            fileName = "gold_economy_audit.lua",
            content = """
                -- X140N Sandbox Test: Enumerate & Audit Mock Gold/Score
                local entries = mem.list()
                print("Scanning " .. #entries .. " sandbox slots...")

                local totalDword = 0
                for i, e in ipairs(entries) do
                    if e.type == "DWORD" then
                        totalDword = totalDword + 1
                    end
                    if e.label == "Gold Coins" then
                        local prev = mem.read(e.address)
                        local nextVal = tonumber(prev) + 5000
                        mem.write(e.address, nextVal)
                        print("Gold Coins: " .. tostring(prev) .. " -> " .. tostring(nextVal))
                    end
                end

                print("DWORD entries inspected: " .. totalDword)
                gg.toast("Gold audit complete (+5000 mock coins)")
            """.trimIndent()
        )
    )
}
