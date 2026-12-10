package com.techullurgy.codehorn.fake

import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * The answers of the five seeded problems, so custom testcases (which the user types in the console) get a real expected
 * value. Problems made through the admin API have no reference here; their custom testcases expect an empty answer.
 */
@org.springframework.stereotype.Component
class Reference(private val mapper: ObjectMapper) {
    /** Returns the expected output for [inputs] (one JSON value per line), or null if there is no reference for [slug]. */
    fun expected(slug: String, inputs: List<String>): String? = try {
        val v = inputs.map { mapper.readTree(it) }
        when (slug) {
            "two-sum" -> twoSum(v[0].ints(), v[1].asInt())
            "valid-parentheses" -> validParentheses(v[0].asString()).toString()
            "longest-substring-without-repeating-characters" -> longestSubstring(v[0].asString()).toString()
            "container-with-most-water" -> container(v[0].ints()).toString()
            "median-of-two-sorted-arrays" -> median(v[0].ints(), v[1].ints()).toString()
            else -> null
        }
    } catch (e: Exception) { null }

    private fun JsonNode.ints(): List<Int> = toList().map { it.asInt() }

    private fun twoSum(nums: List<Int>, target: Int): String {
        val seen = HashMap<Int, Int>()
        nums.forEachIndexed { i, n -> seen[target - n]?.let { return "[$it,$i]" }; seen[n] = i }
        return "[]"
    }

    private fun validParentheses(s: String): Boolean {
        val pairs = mapOf(')' to '(', ']' to '[', '}' to '{')
        val stack = ArrayDeque<Char>()
        for (c in s) if (c in pairs.values) stack.addLast(c) else if (c in pairs) { if (stack.removeLastOrNull() != pairs[c]) return false }
        return stack.isEmpty()
    }

    private fun longestSubstring(s: String): Int {
        var best = 0; var start = 0; val last = HashMap<Char, Int>()
        s.forEachIndexed { i, c -> last[c]?.let { if (it >= start) start = it + 1 }; last[c] = i; best = maxOf(best, i - start + 1) }
        return best
    }

    private fun container(h: List<Int>): Int {
        var l = 0; var r = h.size - 1; var best = 0
        while (l < r) { best = maxOf(best, minOf(h[l], h[r]) * (r - l)); if (h[l] < h[r]) l++ else r-- }
        return best
    }

    private fun median(a: List<Int>, b: List<Int>): Double {
        val m = (a + b).sorted()
        if (m.isEmpty()) return 0.0
        return if (m.size % 2 == 1) m[m.size / 2].toDouble() else (m[m.size / 2 - 1] + m[m.size / 2]) / 2.0
    }
}
