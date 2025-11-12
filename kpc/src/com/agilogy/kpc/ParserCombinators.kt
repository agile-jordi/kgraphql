package com.agilogy.kpc

import kotlin.jvm.JvmName

fun <A> Parser<A>.times(n: Int): Parser<List<A>> =
    if (n <= 0) Parser.success(emptyList()) else (this@times * times(n - 1)) map { (h, t) -> h + t }

val <A> Parser<A>.slice: Parser<String>
    get() = TODO()

@JvmName("times")
operator fun <A, B> Parser<A>.times(other: Parser<B>): Parser<Pair<A, B>> = product(other)

@JvmName("timesUnitParser")
operator fun <A> Parser<A>.times(other: Parser<Unit>): Parser<A> =
    product(other) map { (a, _) -> a }

@JvmName("unitParserTimes")
operator fun <A> Parser<Unit>.times(other: Parser<A>): Parser<A> =
    product(other) map { (_, t) -> t }

infix fun <A> Parser<A>.or(other: Parser<A>): Parser<A> = Parser { l ->
    run(l).getOrElse { error -> if (error.isCommitted) error else other.run(l) }
}
