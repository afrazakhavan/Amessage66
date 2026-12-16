package com.example.domain.classifier

import java.util.ArrayDeque

/**
 * High-speed pure-Kotlin Aho-Corasick multi-pattern string matcher.
 * Matches hundreds of keywords/phrases in a single O(text.length + hits) pass
 * with optional exact whole-word boundary verification.
 */
class AhoCorasickMatcher<T> private constructor(
    private val nodes: Array<Node>,
    private val entries: Array<Entry<T>>
) {
    data class PatternSpec<T>(
        val pattern: String,
        val payload: T,
        val wholeWordOnly: Boolean = false
    )

    private class Entry<T>(
        val length: Int,
        val payload: T,
        val wholeWordOnly: Boolean
    )

    private class Node {
        var fail: Int = 0
        var outIds: IntArray = EMPTY_INT_ARRAY

        // Compact inline arrays handle small fanout (<= 8) with zero HashMap allocation;
        // spills to HashMap only for high-fanout nodes such as root.
        private var smallKeys: CharArray? = null
        private var smallTargets: IntArray? = null
        private var smallSize: Int = 0
        private var map: HashMap<Char, Int>? = null

        fun nextState(ch: Char): Int {
            val m = map
            if (m != null) {
                return m[ch] ?: -1
            }
            val keys = smallKeys ?: return -1
            val targets = smallTargets ?: return -1
            for (i in 0 until smallSize) {
                if (keys[i] == ch) return targets[i]
            }
            return -1
        }

        fun putChild(ch: Char, state: Int) {
            val existingMap = map
            if (existingMap != null) {
                existingMap[ch] = state
                return
            }
            val keys = smallKeys
            val targets = smallTargets
            if (keys == null || targets == null) {
                smallKeys = CharArray(4).apply { this[0] = ch }
                smallTargets = IntArray(4).apply { this[0] = state }
                smallSize = 1
                return
            }
            for (i in 0 until smallSize) {
                if (keys[i] == ch) {
                    targets[i] = state
                    return
                }
            }
            if (smallSize < keys.size) {
                keys[smallSize] = ch
                targets[smallSize] = state
                smallSize++
                return
            }
            if (smallSize < INLINE_LIMIT) {
                val nextCap = (keys.size * 2).coerceAtMost(INLINE_LIMIT)
                smallKeys = keys.copyOf(nextCap).apply { this[smallSize] = ch }
                smallTargets = targets.copyOf(nextCap).apply { this[smallSize] = state }
                smallSize++
                return
            }
            val promoted = HashMap<Char, Int>(smallSize * 2)
            for (i in 0 until smallSize) {
                promoted[keys[i]] = targets[i]
            }
            promoted[ch] = state
            map = promoted
            smallKeys = null
            smallTargets = null
            smallSize = 0
        }

        fun forEachChild(action: (Char, Int) -> Unit) {
            val m = map
            if (m != null) {
                for ((k, v) in m) {
                    action(k, v)
                }
                return
            }
            val keys = smallKeys ?: return
            val targets = smallTargets ?: return
            for (i in 0 until smallSize) {
                action(keys[i], targets[i])
            }
        }
    }

    val size: Int get() = entries.size

    fun isEmpty(): Boolean = entries.isEmpty()

    /**
     * Scans [corpus] once and invokes [onMatch] at most once per unique registered pattern entry.
     */
    fun findAllUnique(corpus: String, onMatch: (T) -> Unit) {
        if (entries.isEmpty() || corpus.isEmpty()) return
        val seen = BooleanArray(entries.size)
        var state = 0
        val len = corpus.length
        for (i in 0 until len) {
            val ch = corpus[i]
            var next = nodes[state].nextState(ch)
            while (next == -1 && state != 0) {
                state = nodes[state].fail
                next = nodes[state].nextState(ch)
            }
            state = if (next == -1) 0 else next

            val outs = nodes[state].outIds
            if (outs.isNotEmpty()) {
                for (k in outs.indices) {
                    val patId = outs[k]
                    if (seen[patId]) continue
                    val entry = entries[patId]
                    if (entry.wholeWordOnly) {
                        val start = i - entry.length + 1
                        val end = i + 1
                        val leftOk = start == 0 || !PersianTextNormalizer.isWordChar(corpus[start - 1])
                        val rightOk = end == len || !PersianTextNormalizer.isWordChar(corpus[end])
                        if (!leftOk || !rightOk) continue
                    }
                    seen[patId] = true
                    onMatch(entry.payload)
                }
            }
        }
    }

    /**
     * Non-inline helper returning payloads list directly when convenient.
     */
    fun findFirstMatch(corpus: String): T? {
        if (entries.isEmpty() || corpus.isEmpty()) return null
        var state = 0
        val len = corpus.length
        for (i in 0 until len) {
            val ch = corpus[i]
            var next = nodes[state].nextState(ch)
            while (next == -1 && state != 0) {
                state = nodes[state].fail
                next = nodes[state].nextState(ch)
            }
            state = if (next == -1) 0 else next

            val outs = nodes[state].outIds
            if (outs.isNotEmpty()) {
                for (k in outs.indices) {
                    val patId = outs[k]
                    val entry = entries[patId]
                    if (entry.wholeWordOnly) {
                        val start = i - entry.length + 1
                        val end = i + 1
                        val leftOk = start == 0 || !PersianTextNormalizer.isWordChar(corpus[start - 1])
                        val rightOk = end == len || !PersianTextNormalizer.isWordChar(corpus[end])
                        if (!leftOk || !rightOk) continue
                    }
                    return entry.payload
                }
            }
        }
        return null
    }

    companion object {
        private val EMPTY_INT_ARRAY = IntArray(0)
        private const val INLINE_LIMIT = 8

        fun <T> empty(): AhoCorasickMatcher<T> = AhoCorasickMatcher(arrayOf(Node()), emptyArray())

        fun <T> build(specs: List<PatternSpec<T>>): AhoCorasickMatcher<T> {
            val valid = specs.filter { it.pattern.isNotEmpty() }
            if (valid.isEmpty()) return empty()

            val nodeList = ArrayList<Node>(valid.size * 4).apply { add(Node()) }
            val entryList = ArrayList<Entry<T>>(valid.size)

            for (spec in valid) {
                var state = 0
                val pat = spec.pattern
                for (i in 0 until pat.length) {
                    val ch = pat[i]
                    var child = nodeList[state].nextState(ch)
                    if (child == -1) {
                        child = nodeList.size
                        nodeList.add(Node())
                        nodeList[state].putChild(ch, child)
                    }
                    state = child
                }
                val patId = entryList.size
                entryList.add(
                    Entry(
                        length = pat.length,
                        payload = spec.payload,
                        wholeWordOnly = spec.wholeWordOnly
                    )
                )
                val prev = nodeList[state].outIds
                nodeList[state].outIds = if (prev.isEmpty()) {
                    intArrayOf(patId)
                } else {
                    prev + patId
                }
            }

            val queue = ArrayDeque<Int>()
            nodeList[0].forEachChild { _, child ->
                nodeList[child].fail = 0
                queue.add(child)
            }

            while (queue.isNotEmpty()) {
                val curr = queue.removeFirst()
                nodeList[curr].forEachChild { ch, child ->
                    var failState = nodeList[curr].fail
                    while (failState != 0 && nodeList[failState].nextState(ch) == -1) {
                        failState = nodeList[failState].fail
                    }
                    val target = nodeList[failState].nextState(ch)
                    val resolvedFail = if (target == -1 || target == child) 0 else target
                    nodeList[child].fail = resolvedFail

                    val failOuts = nodeList[resolvedFail].outIds
                    if (failOuts.isNotEmpty()) {
                        val ownOuts = nodeList[child].outIds
                        nodeList[child].outIds = if (ownOuts.isEmpty()) {
                            failOuts
                        } else {
                            ownOuts + failOuts
                        }
                    }
                    queue.add(child)
                }
            }

            @Suppress("UNCHECKED_CAST")
            val typedEntries = entryList.toTypedArray() as Array<Entry<T>>
            return AhoCorasickMatcher(
                nodes = nodeList.toTypedArray(),
                entries = typedEntries
            )
        }
    }
}
