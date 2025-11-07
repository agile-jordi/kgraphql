package com.agilogy.kgraphql.parser

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import arrow.core.toNonEmptyListOrThrow
import kotlin.reflect.KProperty0
import me.alllex.parsus.parser.NoMatchingToken
import me.alllex.parsus.parser.ParseError
import me.alllex.parsus.parser.ParseResult
import me.alllex.parsus.parser.ParsedValue
import me.alllex.parsus.parser.Parser
import me.alllex.parsus.parser.ParsingScope
import me.alllex.parsus.parser.map
import me.alllex.parsus.parser.oneOrMore
import me.alllex.parsus.parser.optional
import me.alllex.parsus.parser.or
import me.alllex.parsus.parser.ref
import me.alllex.parsus.parser.separated
import me.alllex.parsus.parser.zeroOrMore
import me.alllex.parsus.token.Token
import me.alllex.parsus.token.TokenMatch

fun <A> ParseResult<A>.toEither(): Either<ParseError, A> =
    when (this) {
        is ParseError -> this.left()
        is ParsedValue<*> -> @Suppress("UNCHECKED_CAST") (this.value as A).right()
    }

val <T> KProperty0<Parser<T>>.ref: Parser<T>
    get() = ref(this)

infix fun <R> Parser<R>.or(p: KProperty0<Parser<R>>): Parser<R> = or(p.ref)

infix fun <R> KProperty0<Parser<R>>.or(p: KProperty0<Parser<R>>): Parser<R> = this.ref or p.ref

infix fun <R> KProperty0<Parser<R>>.or(p: Parser<R>): Parser<R> = this.ref or p

inline infix fun <T, R> KProperty0<Parser<T>>.map(crossinline f: ParsingScope.(T) -> R): Parser<R> =
    this.ref.map(f)

val <T : Any> Parser<T>.opt: Parser<T?>
    get() = optional(this)

val <T : Any> KProperty0<Parser<T>>.opt: Parser<T?>
    get() = optional(this.ref)

val <T : Any> Parser<T>.oneOrMore
    get() = oneOrMore(this) map { it.toNonEmptyListOrThrow() }

val <T : Any> KProperty0<Parser<T>>.oneOrMore
    get() = ref.oneOrMore

val <T : Any> Parser<T>.zeroOrMore
    get() = zeroOrMore(this)

val <T : Any> KProperty0<Parser<T>>.zeroOrMore
    get() = zeroOrMore(this.ref)

fun <T : Any, S : Any> Parser<T>.separatedBy(
    separator: Parser<S>,
    allowEmpty: Boolean = true,
    trailingSeparator: Boolean = false,
): Parser<List<T>> = separated(this, separator, allowEmpty, trailingSeparator)

fun <T : Any, S : Any> KProperty0<Parser<T>>.separatedBy(
    separator: Parser<S>,
    allowEmpty: Boolean = true,
    trailingSeparator: Boolean = false,
): Parser<List<T>> = ref.separatedBy(separator, allowEmpty, trailingSeparator)

fun Token.butNot(vararg tokens: Token) =
    object : Parser<TokenMatch> {
        @Suppress("DEPRECATION")
        override suspend fun ParsingScope.parse(): TokenMatch {
            val currentToken = currentToken?.token
            if (currentToken in tokens) fail(NoMatchingToken(currentOffset))
            return with(this@butNot) { parse() }
        }
    }
