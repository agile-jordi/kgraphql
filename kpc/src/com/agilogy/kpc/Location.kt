package com.agilogy.kpc

data class Location(val input: String, val offset: Int) {
    val line by lazy { input.take(offset).count { it == '\n' } + 1 }
    val column by lazy {
        input.take(offset).lastIndexOf("\n").takeIf { it >= 0 }?.let { offset - it } ?: (offset + 1)
    }

    val remaining
        get() = input.drop(offset)

    fun advanceBy(n: Int) = copy(offset = offset + n)

    fun toError(message: String, isCommitted: Boolean): ParseResult.Error =
        ParseResult.Error(iListOf(this to message), isCommitted)

    /* Returns the line corresponding to this location */
    val currentLine: String
        get() = if (input.length <= 1) "" else input.lines().drop(line - 1).firstOrNull() ?: ""

    override fun toString(): String =
        """Location("<input>", offset = $offset, line = $line, column = $column)"""
}
