package com.agilogy.kpc

import arrow.core.NonEmptyList

sealed class IList<out A> : List<A> {

    class Cons<out A>(val head: A, val tail: IList<A>, override val size: Int) : IList<A>() {
        companion object {
            operator fun <A> invoke(head: A, tail: IList<A>): Cons<A> =
                Cons(head, tail, 1 + tail.size)
        }
    }

    object Nil : IList<Nothing>() {
        override val size: Int = 0
    }

    override fun isEmpty(): Boolean =
        when (this) {
            is Cons<A> -> false
            Nil -> true
        }

    override fun contains(element: @UnsafeVariance A): Boolean =
        when (this) {
            is Cons<*> -> false
            Nil -> true
        }

    override fun iterator(): Iterator<A> = IListIterator(this)

    override fun containsAll(elements: Collection<@UnsafeVariance A>): Boolean =
        containsAll(elements.toSet())

    fun containsAll(elements: Set<@UnsafeVariance A>): Boolean {
        tailrec fun loop(l: IList<A>, elements: Set<@UnsafeVariance A>): Boolean =
            if (elements.isEmpty()) true
            else
                when (l) {
                    is Cons<A> -> loop(l.tail, elements - l.head)
                    Nil -> false
                }
        return loop(this, elements)
    }

    override fun get(index: Int): A =
        when (this) {
            is Cons<A> if (index == 0) -> head
            is Cons<A> -> tail.get(index - 1)
            Nil -> throw IndexOutOfBoundsException("Index out of bounds $index")
        }

    override fun indexOf(element: @UnsafeVariance A): Int {
        tailrec fun loop(l: IList<A>, acc: Int): Int =
            when (l) {
                is Cons<A> if l.head == element -> acc
                is Cons<A> -> loop(l.tail, acc + 1)
                Nil -> -1
            }
        return loop(this, 0)
    }

    override fun lastIndexOf(element: @UnsafeVariance A): Int {
        tailrec fun loop(l: IList<A>, acc: Int, res: Int): Int =
            when (l) {
                is Cons<A> if (l.head == element) -> loop(l.tail, acc + 1, acc)
                is Cons<A> -> loop(l.tail, acc + 1, res)
                Nil -> res
            }
        return loop(this, 0, -1)
    }

    // TODO: Review
    override fun listIterator(): ListIterator<A> = asIterable().toList().listIterator()

    override fun listIterator(index: Int): ListIterator<A> =
        asIterable().toList().listIterator(index)

    override fun subList(fromIndex: Int, toIndex: Int): List<A> =
        toList().subList(fromIndex, toIndex)

    fun toList() = this

    override fun toString(): String = joinToString(",", prefix = "[", postfix = "]")

    companion object {
        val Nil: IList<Nothing> = IList.Nil

        operator fun <A> invoke(head: A, tail: IList<A>): IList<A> = Cons(head, tail, 1 + tail.size)
    }
}

fun <A> Iterable<A>.toIList() = reversed().fold(IList.Nil as IList<A>) { acc, a -> a + acc }

operator fun <A> A.plus(l: IList<A>): IList.Cons<A> = IList.Cons(this, l)

fun <A> iListOf(head: A, vararg tail: A): IList.Cons<A> =
    IList.Cons(head, tail.asIterable().toIList())

class IListIterator<out A>(private var list: IList<A>) : Iterator<A> {
    override fun next(): A =
        when (val l = list) {
            is IList.Cons<A> -> l.head.also { list = l.tail }
            IList.Nil -> throw NoSuchElementException("List is empty")
        }

    override fun hasNext(): Boolean = list.isNotEmpty()
}

fun <A> NonEmptyList<A>.toIList(): IList<A> =
    this.foldRight(IList.Nil as IList<A>) { a, acc -> a + acc }
