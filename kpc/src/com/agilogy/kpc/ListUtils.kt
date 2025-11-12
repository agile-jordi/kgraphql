package com.agilogy.kpc

operator fun <A> A.plus(list: List<A>): List<A> = listOf(this) + list.asIterable()
