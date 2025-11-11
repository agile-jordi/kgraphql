package com.agilogy.kgraphql.parser

import com.github.h0tk3y.betterParse.combinators.map
import com.github.h0tk3y.betterParse.lexer.Token
import com.github.h0tk3y.betterParse.parser.Parser

object StringParser {

    val token: Token =
        object : Token("string", ignored = false) {
            override fun match(input: CharSequence, fromIndex: Int): Int =
                parseString(input, fromIndex, null).first
        }

    val string: Parser<String> = token map { parseString(it.text, 0, StringBuilder()).second }

    private fun parseString(
        input: CharSequence,
        fromIndex: Int,
        stringBuilder: StringBuilder?,
    ): Pair<Int, String> {

        tailrec fun stringChars(
            input: CharSequence,
            fromIndex: Int,
            current: Int,
            acc: StringBuilder?,
        ): Pair<Int, String> {
            if (input.startsWith("\"", current)) {
                return (current + 1 - fromIndex) to (acc?.toString() ?: "")
            }
            if (input.startsWith("\\u", current)) {
                TODO()
            }
            if (input.startsWith("\\", current)) {
                val char =
                    when (val c = input[current + 1]) {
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
                return if (char == null) fromIndex to ""
                else stringChars(input, fromIndex, current + 2, acc?.also { it.append(char) })
            }
            return stringChars(
                input,
                fromIndex,
                current + 1,
                acc?.also { it.append(input[current]) },
            )
        }

        tailrec fun blockStringChars(
            input: CharSequence,
            fromIndex: Int,
            current: Int,
            acc: StringBuilder?,
        ): Pair<Int, String> {
            if (input.startsWith("\"\"\"", current)) {
                return (current + 3 - fromIndex) to (acc?.toString()?.trimIndentation() ?: "")
            }
            return if (input.startsWith("\\\"\"\"", current)) {
                blockStringChars(input, fromIndex, current + 4, acc?.also { it.append("\"\"\"") })
            } else {
                blockStringChars(
                    input,
                    fromIndex,
                    current + 1,
                    acc?.also { it.append(input[current]) },
                )
            }
        }

        return if (input.startsWith("\"\"\"", fromIndex)) {
            blockStringChars(input, fromIndex, fromIndex + 3, stringBuilder)
        } else if (input.startsWith("\"\"", fromIndex)) {
            2 to ""
        } else if (input.startsWith("\"", fromIndex)) {
            stringChars(input, fromIndex, fromIndex + 1, stringBuilder)
        } else {
            0 to ""
        }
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
