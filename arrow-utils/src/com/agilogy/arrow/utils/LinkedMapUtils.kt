package com.agilogy.arrow.utils

fun <K, V> Iterable<Pair<K, V>>.toLinkedMap() =
    LinkedHashMap<K, V>().apply { putAll(this@toLinkedMap) }
