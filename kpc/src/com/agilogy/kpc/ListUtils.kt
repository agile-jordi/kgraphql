package com.agilogy.kpc

operator fun <A> A.plus(list: List<A>): List<A> = listOf(this) + list.asIterable()

class IListIterator<out A>(private var list: IList<A>) : Iterator<A> {
    override fun next(): A {
        TODO("Not yet implemented")
    }

    override fun hasNext(): Boolean = list.isNotEmpty()
}
