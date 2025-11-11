package com.agilogy.kgraphql.parser

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import arrow.core.toNonEmptyListOrThrow
import com.github.h0tk3y.betterParse.combinators.map
import com.github.h0tk3y.betterParse.combinators.oneOrMore
import com.github.h0tk3y.betterParse.combinators.optional
import com.github.h0tk3y.betterParse.combinators.or
import com.github.h0tk3y.betterParse.combinators.separated
import com.github.h0tk3y.betterParse.combinators.zeroOrMore
import com.github.h0tk3y.betterParse.grammar.parser
import com.github.h0tk3y.betterParse.lexer.Token
import com.github.h0tk3y.betterParse.lexer.TokenMatch
import com.github.h0tk3y.betterParse.lexer.TokenMatchesSequence
import com.github.h0tk3y.betterParse.parser.ErrorResult
import com.github.h0tk3y.betterParse.parser.NoMatchingToken
import com.github.h0tk3y.betterParse.parser.ParseResult
import com.github.h0tk3y.betterParse.parser.Parsed
import com.github.h0tk3y.betterParse.parser.Parser
import kotlin.reflect.KProperty0

fun <A> ParseResult<A>.toEither(): Either<ErrorResult, A> =
    when (this) {
        is ErrorResult -> this.left()
        is Parsed<*> -> @Suppress("UNCHECKED_CAST") (this.value as A).right()
    }

val <T> KProperty0<Parser<T>>.ref: Parser<T>
    get() = parser(this)

infix fun <R> Parser<R>.or(p: KProperty0<Parser<R>>): Parser<R> = or(p.ref)

infix fun <R> KProperty0<Parser<R>>.or(p: KProperty0<Parser<R>>): Parser<R> = this.ref or p.ref

infix fun <R> KProperty0<Parser<R>>.or(p: Parser<R>): Parser<R> = this.ref or p

infix fun <T, R> KProperty0<Parser<T>>.map(f: (T) -> R): Parser<R> = this.ref.map(f)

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

inline fun <reified T : Any, reified S : Any> Parser<T>.separatedBy(
    separator: Parser<S>,
    allowEmpty: Boolean = true,
): Parser<List<T>> = separated(this, separator, allowEmpty).map { it.terms }

inline fun <reified T : Any, reified S : Any> KProperty0<Parser<T>>.separatedBy(
    separator: Parser<S>,
    allowEmpty: Boolean = true,
): Parser<List<T>> = ref.separatedBy(separator, allowEmpty)

fun Token.butNot(vararg excludedTokens: Token) =
    object : Parser<TokenMatch> {

        override fun tryParse(
            tokens: TokenMatchesSequence,
            fromPosition: Int,
        ): ParseResult<TokenMatch> =
            when (val m = this@butNot.tryParse(tokens, fromPosition)) {
                is ErrorResult -> m
                is Parsed<TokenMatch> if (m.value.type in excludedTokens) ->
                    NoMatchingToken(m.value)
                is Parsed<TokenMatch> -> m
            }
    }
