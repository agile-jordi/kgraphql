package com.agilogy.kpc

import arrow.core.NonEmptyList

data class INonEmptyList<out A>(val head: A, val tail: IList<A>) : List<A> {
    override val size: Int = tail.size + 1

    override fun isEmpty(): Boolean = false

    override fun contains(element: @UnsafeVariance A): Boolean =
        head == element || tail.contains(element)

    override fun iterator(): Iterator<A> = toList().iterator()

    override fun containsAll(elements: Collection<@UnsafeVariance A>): Boolean =
        containsAll(elements.toSet())

    fun containsAll(elements: Set<@UnsafeVariance A>): Boolean = tail.containsAll(elements - head)

    override fun get(index: Int): A = if (index == 0) head else tail[index - 1]

    override fun indexOf(element: @UnsafeVariance A): Int =
        if (head == element) 0 else tail.indexOf(element) + 1

    override fun lastIndexOf(element: @UnsafeVariance A): Int {
        val last = lastIndexOf(element)
        return if (last == -1 && head == element) 0 else last
    }

    fun toList(): IList<A> = IList(head, tail)

    fun toNonEmptyList(): NonEmptyList<A> = NonEmptyList(head, tail)

    override fun listIterator(): ListIterator<A> = toList().listIterator()

    override fun listIterator(index: Int): ListIterator<A> = toList().listIterator(index)

    override fun subList(fromIndex: Int, toIndex: Int): List<A> =
        toList().subList(fromIndex, toIndex)
}

fun <A> iNonEmptyListOf(head: A, vararg tail: A): INonEmptyList<A> =
    INonEmptyList(head, iListOf(*tail))
