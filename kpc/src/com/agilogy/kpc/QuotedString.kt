package com.agilogy.kpc

val quotedString: Parser<String> = Parser { l ->
    if (l.input.startsWith("\"\"", l.offset)) {
        "".success(2)
    } else if (l.input.startsWith("\"", l.offset)) {
        stringChars(l, l.offset + 1, StringBuilder())
    } else l.toError("Expected a string literal", false)
}

private tailrec fun stringChars(
    l: Location,
    current: Int,
    sb: StringBuilder?,
): ParseResult<String> {
    if (l.input.length == current)
        return l.copy(offset = current).toError("Expected closing quotes (`\"`) ", true)
    if (l.input.startsWith("\"", current)) {
        return (sb.toString()).success(current + 1 - l.offset)
    }
    if (l.input.startsWith("\\u", current)) {
        TODO()
    }
    if (l.input.startsWith("\\", current)) {
        val char =
            when (val c = l.input[current + 1]) {
                '"',
                '\\',
                '/' -> c

                'b' -> '\b'
                'f' -> '\u000c'
                'n' -> '\n'
                'r' -> '\r'
                't' -> '\t'
                else -> null
            }
        return if (char == null) l.toError("Expected valid escape character", true)
        else stringChars(l, current + 2, sb?.also { it.append(char) })
    }
    return stringChars(l, current + 1, sb?.also { it.append(l.input[current]) })
}

val trippleQuotedString: Parser<String> = Parser { l ->
    val res =
        if (l.input.startsWith("\"\"\"", l.offset)) {
            blockStringChars(l, l.offset + 3, StringBuilder())
        } else {
            l.toError("Expected \"\"\"", false)
        }
    res
}

private tailrec fun blockStringChars(
    l: Location,
    current: Int,
    acc: StringBuilder?,
): ParseResult<String> {
    if (l.input.startsWith("\"\"\"", current)) {
        return (acc?.toString()?.trimIndentation() ?: "").success(current + 3 - l.offset)
    }
    return if (l.input.startsWith("\\\"\"\"", current)) {
        blockStringChars(l, current + 4, acc?.also { it.append("\"\"\"") })
    } else {
        blockStringChars(l, current + 1, acc?.also { it.append(l.input[current]) })
    }
}

private fun String.trimIndentation(): String =
    if (isEmpty()) this
    else {
        val lines = lines().dropWhile { it.isBlank() }.dropLastWhile { it.isBlank() }
        val uniformIndentation =
            lines.filterNot { it.isBlank() }.minOf { it.takeWhile { it.isWhitespace() }.length }
        lines.joinToString("\n") { line -> line.drop(uniformIndentation) }
    }
