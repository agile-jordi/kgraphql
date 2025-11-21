package com.agilogy.arrow.utils

class IdentityMap<A, B>() : MutableMap<A, B> {
    private val internalMap: MutableMap<ObjectKey<A>, B> = mutableMapOf()
    override val keys: MutableSet<A>
        get() = internalMap.keys.bimap({ it.value }, { ObjectKey(it) })

    override val values: MutableCollection<B>
        get() = internalMap.values

    override val entries: MutableSet<MutableMap.MutableEntry<A, B>>
        get() =
            internalMap.entries.bimap({ it.mapKey { it.value } }, { it.mapKey { ObjectKey(it) } })

    override fun put(key: A, value: B): B? = internalMap.put(ObjectKey(key), value)

    override fun remove(key: A): B? = internalMap.remove(ObjectKey(key))

    override fun putAll(from: Map<out A, B>) =
        internalMap.putAll(from.mapKeys { ObjectKey(it.key) })

    override fun clear() = internalMap.clear()

    override val size: Int
        get() = internalMap.size

    override fun isEmpty(): Boolean = internalMap.isEmpty()

    override fun containsKey(key: A): Boolean = internalMap.containsKey(ObjectKey(key))

    override fun containsValue(value: B): Boolean = internalMap.containsValue(value)

    override fun get(key: A): B? = internalMap[ObjectKey(key)]
}

internal class ObjectKey<A>(val value: A) {
    override fun equals(other: Any?): Boolean = other is ObjectKey<A> && value === other.value

    override fun hashCode(): Int = value.hashCode()
}

fun <A, B> MutableSet<A>.bimap(f: (A) -> B, xf: (B) -> A) =
    object : MutableSet<B> {
        val internalSet = this@bimap

        override fun iterator(): MutableIterator<B> = internalSet.iterator().map(f)

        override fun add(element: B): Boolean = internalSet.add(xf(element))

        override fun remove(element: B): Boolean = internalSet.remove(xf(element))

        override fun addAll(elements: Collection<B>): Boolean = internalSet.addAll(elements.map(xf))

        override fun removeAll(elements: Collection<B>): Boolean =
            internalSet.removeAll(elements.map(xf).toSet())

        override fun retainAll(elements: Collection<B>): Boolean =
            internalSet.retainAll(elements.map(xf).toSet())

        override fun clear() = internalSet.clear()

        override val size: Int
            get() = internalSet.size

        override fun isEmpty(): Boolean = internalSet.isEmpty()

        override fun contains(element: B): Boolean = internalSet.contains(xf(element))

        override fun containsAll(elements: Collection<B>): Boolean =
            internalSet.containsAll(elements.map(xf))
    }

fun <A, B> MutableIterator<A>.map(f: (A) -> B): MutableIterator<B> =
    object : MutableIterator<B> {
        override fun next(): B = f(this@map.next())

        override fun hasNext(): Boolean = this@map.hasNext()

        override fun remove() = this@map.remove()
    }

fun <K, V, K2> MutableMap.MutableEntry<K, V>.mapKey(f: (K) -> K2) =
    object : MutableMap.MutableEntry<K2, V> {
        override fun setValue(newValue: V): V = this@mapKey.setValue(newValue)

        override val key: K2
            get() = f(this@mapKey.key)

        override val value: V
            get() = this@mapKey.value
    }
