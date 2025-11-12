package com.agilogy.kpc

import kotlin.reflect.KProperty

interface ParserSyntax {

    operator fun <A> Parser<A>.getValue(thisRef: Any?, property: KProperty<*>): Parser<A> = this
}

class ParserReference<out T> internal constructor(parserProvider: () -> Parser<T>) : Parser<T>() {
    val parser: Parser<T> by lazy(parserProvider)

    override fun run(location: Location): ParseResult<T> = parser.run(location)
}
