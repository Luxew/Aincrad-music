package com.stash.app

/** Finds calls in Kotlin code, for the tests that watch over how the screens are written. */
internal object SourceCalls {

    /** A call: its [args] (between the parentheses), the [body] of its trailing lambda ("" without one) and its [line]. */
    data class Call(val name: String, val args: String, val body: String, val line: Int)

    /** The calls to [name] in [code], which [codeOnly] has cleaned. Its declarations don't count. */
    fun of(code: String, name: String): List<Call> = Regex("""(?<!fun )\b$name\(""").findAll(code).map { match ->
        val open = match.range.last
        val close = closing(code, open)
        val next = (close + 1 until code.length).firstOrNull { !code[it].isWhitespace() }
        val body = if (next != null && code[next] == '{') code.substring(next + 1, closing(code, next)) else ""
        Call(name, code.substring(open + 1, close), body, line = code.substring(0, match.range.first).count { it == '\n' } + 1)
    }.toList()

    /** The block given to the parameter [name] in [args] (`name = { … }`); null when there's none, or it isn't a plain block. */
    fun blockArgument(args: String, name: String): String? {
        var depth = 0
        for (i in args.indices) {
            when (args[i]) {
                '(', '{', '[' -> depth++
                ')', '}', ']' -> depth--
            }
            if (depth != 0 || !args.startsWith("$name = {", i)) continue
            if (i > 0 && (args[i - 1].isLetterOrDigit() || args[i - 1] == '.')) continue
            val open = args.indexOf('{', i)
            return args.substring(open, closing(args, open) + 1)
        }
        return null
    }

    /** Where the bracket at [open] closes; the last character when it never does. */
    private fun closing(code: String, open: Int): Int {
        val opening = code[open]
        val end = if (opening == '(') ')' else '}'
        var depth = 0
        for (i in open until code.length) {
            if (code[i] == opening) depth++
            if (code[i] == end && --depth == 0) return i
        }
        return code.length - 1
    }

    /**
     * [source] with its comments, strings and characters blanked out, line breaks kept: what is left are the brackets and
     * the names of the code itself. The code inside a string's `${…}` stays.
     */
    fun codeOnly(source: String): String {
        val out = StringBuilder(source)
        // What the reader is inside of: a string (1), a raw string (3), or a template's code (0) with its open braces.
        val inside = ArrayDeque<IntArray>()
        var i = 0
        fun blank(count: Int) {
            repeat(minOf(count, source.length - i)) {
                if (source[i] != '\n') out[i] = ' '
                i++
            }
        }
        while (i < source.length) {
            val top = inside.lastOrNull()
            if (top == null || top[0] == 0) {
                val char = if (source[i] == '\'') CHARACTER.matchAt(source, i) else null
                when {
                    source.startsWith("//", i) -> blank(source.indexOf('\n', i).let { if (it < 0) source.length else it } - i)
                    source.startsWith("/*", i) -> blank(source.indexOf("*/", i + 2).let { if (it < 0) source.length else it + 2 } - i)
                    char != null -> blank(char.value.length)
                    source.startsWith(RAW, i) -> { inside.addLast(intArrayOf(3)); blank(3) }
                    source[i] == '"' -> { inside.addLast(intArrayOf(1)); blank(1) }
                    top != null && source[i] == '{' -> { top[1]++; i++ }
                    top != null && source[i] == '}' -> if (top[1] == 0) { inside.removeLast(); blank(1) } else { top[1]--; i++ }
                    else -> i++
                }
            } else {
                when {
                    source.startsWith("\${", i) -> { inside.addLast(intArrayOf(0, 0)); blank(2) }
                    top[0] == 1 && source[i] == '\\' -> blank(2)
                    top[0] == 1 && source[i] == '"' -> { inside.removeLast(); blank(1) }
                    top[0] == 3 && source.startsWith(RAW, i) -> {
                        inside.removeLast()
                        blank((i until source.length).firstOrNull { source[it] != '"' }?.minus(i) ?: (source.length - i))
                    }
                    else -> blank(1)
                }
            }
        }
        return out.toString()
    }

    private const val RAW = "\"\"\""
    private val CHARACTER = Regex("""'(?:\\u[0-9a-fA-F]{4}|\\.|[^\\'])'""")
}
