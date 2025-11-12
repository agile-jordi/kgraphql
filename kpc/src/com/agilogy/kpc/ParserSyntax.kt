package com.agilogy.kpc

import kotlin.reflect.KProperty

interface ParserSyntax {

    operator fun <A> Parser<A>.getValue(thisRef: Any?, property: KProperty<*>): Parser<A> = this
}
