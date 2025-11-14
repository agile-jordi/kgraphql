package com.agilogy.kpc

import arrow.core.Either
import arrow.core.NonEmptyList
import arrow.core.Tuple4
import arrow.core.Tuple5
import arrow.core.left
import arrow.core.right
import arrow.core.tail
import com.agilogy.kpc.Parser.Companion.string
import com.agilogy.kpc.Parser.Companion.success
import kotlin.enums.enumEntries
import kotlin.jvm.JvmName

abstract class Parser<out A> {

    abstract fun run(location: Location): ParseResult<A>

    fun parseCompletely(input: String): Either<ParseResult.Error, A> =
        when (val result = run(Location(input, 0))) {
            is ParseResult.Error -> result.left()
            is ParseResult.Success<A> -> result.result.right()
        }

    // -- Primitives ------------------------------------------------------------------------------

    // val slice: Parser<String>
    //     get() = TODO()

    fun label(msg: String): Parser<A> = Parser { l -> run(l).mapError { it.label(msg) } }

    infix fun scope(message: String): Parser<A> = Parser { l ->
        run(l).mapError { it.push(l, message) }
    }

    fun <B> flatMap(f: (A) -> Parser<B>): Parser<B> = Parser { l ->
        when (val result = run(l)) {
            is ParseResult.Error -> result
            is ParseResult.Success<A> ->
                f(result.result)
                    .run(l.advanceBy(result.length))
                    .addCommitIf(result.length > 0)
                    .advanceSuccessBy(result.length)
        }
    }

    fun attempt() = Parser { l -> run(l).uncommit() }

    // -- Combinators -----------------------------------------------------------------------------

    val zeroOrMore: Parser<IList<A>>
        get() = this * { zeroOrMore }.ref map { (h, t) -> h + t } or success(IList.Nil)

    val oneOrMore: Parser<NonEmptyList<A>>
        get() = this * zeroOrMore map { (h, t) -> NonEmptyList(h, t) }

    infix fun <B> map(f: (A) -> B): Parser<B> = flatMap { success(f(it)) }

    fun <B> product(other: Parser<B>): Parser<Pair<A, B>> = flatMap { a ->
        other.map { b -> a to b }
    }

    val token: Parser<A>
        get() = attempt() * -whitespace

    operator fun unaryMinus(): Parser<Unit> = map {}

    fun zeroOrMoreSeparatedBy(separator: Parser<*>): Parser<IList<A>> =
        oneOrMoreSeparatedBy(separator).map { it.toIList() } or success(IList.Nil)

    fun oneOrMoreSeparatedBy(separator: Parser<*>): Parser<NonEmptyList<A>> =
        this * (-separator * this).zeroOrMore map { (h, t) -> NonEmptyList(h, t) }

    fun repeat(n: Int): Parser<IList<A>> =
        if (n <= 0) success(IList.Nil) else (this * repeat(n - 1)) map { (h, t) -> h + t }

    // -- Companion Object -------------------------------------------------------------------------

    companion object {

        operator fun <A> invoke(f: (Location) -> ParseResult<A>): Parser<A> =
            object : Parser<A>() {
                override fun run(location: Location): ParseResult<A> = f(location)
            }

        // -- Primitives ------------------------------------------------------

        fun string(s: String): Parser<String> = Parser { l ->
            firstNonMatchingIndex(s, l.input, l.offset)?.let { i ->
                l.advanceBy(i).toError("expected '$s'", i != 0)
            } ?: s.success(s.length)
        }

        fun regex(regex: Regex): Parser<String> = Parser { l ->
            regex.matchAt(l.input, l.offset)?.let { match ->
                match.value.success(match.value.length)
            } ?: l.toError("Regex '${regex.pattern}'", false)
        }

        fun <A> success(a: A): Parser<A> = Parser { a.success(0) }

        fun fail(msg: String): Parser<Nothing> = Parser { l -> l.toError(msg, true) }

        val eof: Parser<Unit> = Parser { l ->
            if (l.offset == l.input.length) Unit.success(0) else l.toError("Expected EOF", false)
        }

        // -- Combinators -----------------------------------------------------

        fun token(s: String): Parser<String> = string(s).token

        val whitespace: Parser<String>
            get() = regex(Regex("\\s*"))

        val digits = regex(Regex("\\d+"))

        val doubleString: Parser<String>
            get() = regex(Regex("[-+]?([0-9]*\\.)?[0-9]+([eE][-+]?[0-9]+)?")).token

        /** Floating point literals, converted to a `Double`. */
        val double: Parser<Double>
            get() = doubleString.map { it.toDouble() }.label("double literal")
    }
}

fun firstNonMatchingIndex(expected: String, input: String, offset: Int): Int? {
    var i = 0
    while (i + offset < input.length && i < expected.length) {
        if (input[i + offset] != expected[i]) return i
        i++
    }
    return if (input.length - offset >= expected.length) null else input.length - offset
}

fun literalToken(s: String): Parser<String> = string(s).token

val <A> Parser<A>.unit: Parser<Unit>
    get() = map {}

val String.token: Parser<Unit>
    get() = string(this).token.unit

val String.opt: Parser<Unit>
    get() = string(this).token.unit.opt

val <A> Parser<A>.opt: Parser<A?>
    @JvmName("aParserOpt") get() = this or success(null)

val Parser<Unit>.opt: Parser<Unit>
    @JvmName("unitParserOpt") get() = this or success(Unit)

@JvmName("timesUnit")
operator fun <A> Parser<A>.times(other: Parser<Unit>): Parser<A> =
    product(other) map { (a, _) -> a }

@JvmName("timesUnit")
operator fun <A> Parser<A>.times(other: String): Parser<A> =
    product(string(other).token) map { (a, _) -> a }

@JvmName("times")
operator fun <A, B> Parser<A>.times(other: Parser<B>): Parser<Pair<A, B>> = product(other)

@JvmName("unitParserTimes")
operator fun <A> Parser<Unit>.times(other: Parser<A>): Parser<A> =
    product(other) map { (_, t) -> t }

@JvmName("unitParserTimes")
operator fun <A> String.times(other: Parser<A>): Parser<A> =
    literalToken(this).product(other) map { (_, t) -> t }

@JvmName("unitParserTimes")
operator fun String.times(other: String): Parser<Unit> =
    string(this).token.product(other.token) map { (_, t) -> t }

@JvmName("times2")
operator fun <A, B, C> Parser<Pair<A, B>>.times(other: Parser<C>): Parser<Triple<A, B, C>> =
    product(other) map { (ab, c) -> Triple(ab.first, ab.second, c) }

@JvmName("times3")
operator fun <A, B, C, D> Parser<Triple<A, B, C>>.times(
    other: Parser<D>
): Parser<Tuple4<A, B, C, D>> =
    product(other) map { (abc, d) -> Tuple4(abc.first, abc.second, abc.third, d) }

@JvmName("times4")
operator fun <A, B, C, D, E> Parser<Tuple4<A, B, C, D>>.times(
    other: Parser<E>
): Parser<Tuple5<A, B, C, D, E>> =
    product(other) map { (abcd, e) -> Tuple5(abcd.first, abcd.second, abcd.third, abcd.fourth, e) }

val <A> (() -> Parser<A>).ref: Parser<A>
    get() = ParserReference(this)

class ParserReference<out A> internal constructor(parserProvider: () -> Parser<A>) : Parser<A>() {
    val parser: Parser<A> by lazy(parserProvider)

    override fun run(location: Location): ParseResult<A> = parser.run(location)
}

infix fun <A> Parser<A>.or(other: Parser<A>): Parser<A> = Parser { l ->
    run(l).getOrElse { error -> if (error.isCommitted) error else other.run(l) }
}

inline fun <reified E : Enum<E>> parseEnum(noinline literal: E.() -> String = { name }): Parser<E> {
    val entries = enumEntries<E>()
    return entries.tail().fold(entries.first().parser(literal)) { acc, e ->
        acc or e.parser(literal)
    }
}

fun <E : Enum<E>> E.parser(literal: E.() -> String): Parser<E> {
    val name = literal()
    return literalToken(name).map { this@parser }
}

fun regexToken(s: String): Parser<String> = regexToken(Regex(s))

fun regexToken(r: Regex): Parser<String> = Parser.regex(r).token

fun <A> Parser<A>.butNot(vararg parsers: Parser<*>) = Parser { l ->
    val res = this.run(l)
    if (res is ParseResult.Error) res
    else {
        val exclusion =
            parsers.firstNotNullOfOrNull { parser -> parser.run(l) as? ParseResult.Success }
        if (exclusion != null)
            l.toError(
                "Unexpected ${l.input.substring(l.offset, l.offset + exclusion.length)}",
                false,
            )
        else res
    }
}
