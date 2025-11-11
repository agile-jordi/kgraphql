package com.agilogy.kgraphql.parser

import arrow.core.Either
import com.agilogy.kgraphql.executable.ExecutableDocument
import com.agilogy.kgraphql.schema.SchemaDocument
import com.github.h0tk3y.betterParse.grammar.parseToEnd
import com.github.h0tk3y.betterParse.lexer.CharToken
import com.github.h0tk3y.betterParse.lexer.LiteralToken
import com.github.h0tk3y.betterParse.lexer.RegexToken
import com.github.h0tk3y.betterParse.lexer.Token
import com.github.h0tk3y.betterParse.lexer.TokenMatch
import com.github.h0tk3y.betterParse.parser.AlternativesFailure
import com.github.h0tk3y.betterParse.parser.ErrorResult
import com.github.h0tk3y.betterParse.parser.MismatchedToken
import com.github.h0tk3y.betterParse.parser.NoMatchingToken
import com.github.h0tk3y.betterParse.parser.ParseException
import com.github.h0tk3y.betterParse.parser.UnexpectedEof
import com.github.h0tk3y.betterParse.parser.UnparsedRemainder
import kotlin.math.max
import kotlin.math.min

fun parseGraphQlExecutableDocument(document: String): Either<ParseError, ExecutableDocument> =
    parse(document, ExecutableGraphQlGrammar)

fun parseGraphQlSchemaDocument(document: String): Either<ParseError, SchemaDocument> =
    parse(document, SchemaGraphQlGrammar)

private fun <A> parse(document: String, grammar: GraphQlGrammar<A>): Either<ParseError, A> =
    Either.catchOrThrow<ParseException, _> { grammar.parseToEnd(document) }
        .mapLeft { ParseError(it.errorResult, document) }

data class ParseError(val errorResult: ErrorResult, val input: String) {

    val inputLength = input.length
    val inputLines = input.lines()

    val alternatives: List<ErrorResult> = run {
        val allAlternatives =
            errorResult.alternatives.map { it to it.position(inputLength, inputLines.size) }
        val maxOffset = allAlternatives.maxOf { it.second.offset }
        allAlternatives
            .filter { it.second.offset == maxOffset }
            .sortedByDescending { it.second.offset }
            .map { it.first }
    }

    val position = alternatives.first().position(inputLength, inputLines.size)

    val expectedOneOf: List<String> by lazy {
        alternatives
            .map {
                when (it) {
                    is UnparsedRemainder -> "<end of input>"
                    is NoMatchingToken -> "<a valid token>"
                    is MismatchedToken -> it.expected.describe()
                    is UnexpectedEof -> it.expected.describe()
                    else -> throw IllegalArgumentException("Unexpected error: $errorResult")
                }
            }
            .distinct()
            .sorted()
    }

    val found: String =
        when (val e = alternatives.first()) {
            is UnparsedRemainder -> e.startsWith.type.toString()
            is NoMatchingToken -> "no matching token"
            is MismatchedToken -> e.found.text
            is UnexpectedEof -> "<end of input>"
            else -> throw IllegalArgumentException("Unexpected error: $e")
        }

    val message: String = run {
        val expected =
            if (expectedOneOf.size == 1) expectedOneOf.first()
            else "one of ${expectedOneOf.dropLast(1).joinToString(", ")} or ${expectedOneOf.last()}"
        "Expected $expected but found: $found"
    }

    fun describe(): String {
        val lines = input.lines()
        val previousLines =
            lines
                .subList(max(0, position.row - 4), min(position.row, lines.size))
                .joinToString("\n")
        val error = " ".repeat(position.column - 1) + "↑ $message"
        val nextLines =
            input
                .lines()
                .subList(max(0, position.row), min(position.row + 4, lines.size))
                .joinToString("\n")
        return "Error parsing document:\n\n```\n$previousLines\n$error\n$nextLines```\n"
    }

    override fun toString(): String = describe()
}

data class Position(val offset: Int, val row: Int, val column: Int)

private val TokenMatch.position
    get() = Position(offset, row, column)

// private fun ErrorResult.describe(): String =
//    when (this) {
//        is AlternativesFailure ->
//            "Multiple possible errors:\n${errors.joinToString("\n") { " - ${it.describe()}"  }}"
//        is UnparsedRemainder -> "Expected the end of input"
//        is NoMatchingToken -> TODO()
//        is MismatchedToken -> TODO()
//        is UnexpectedEof -> TODO()
//        else -> "Unexpected error: $this"
//    }

private val ErrorResult.alternatives: List<ErrorResult>
    get() =
        when (this) {
            is AlternativesFailure -> errors.flatMap { it.alternatives }
            else -> listOf(this)
        }

private fun ErrorResult.position(inputLength: Int, inputLines: Int): Position =
    when (this) {
        is UnparsedRemainder -> startsWith.position
        is NoMatchingToken -> tokenMismatch.position
        is MismatchedToken -> found.position
        is UnexpectedEof -> Position(inputLength, inputLines, 0)
        else -> throw IllegalArgumentException("Unknown error: $this")
    }

private fun Token.describe(): String =
    when (this) {
        StringParser.token -> name!!
        is CharToken -> "`$text`"
        is LiteralToken -> "`$text`"
        is RegexToken -> name ?: toString()
        else -> name ?: toString()
    }
