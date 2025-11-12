package com.agilogy.kgraphql.domain.value

import com.agilogy.kgraphql.domain.Name

// Value

interface ValueSyntax {

    val Long.value
        get() = IntValue(this)

    val Int.value
        get() = IntValue(this.toLong())

    operator fun IntValue.unaryMinus() = IntValue(-this.value)

    val Double.value
        get() = FloatValue(this)

    operator fun FloatValue.unaryMinus() = FloatValue(-this.value)

    val String.value
        get() = StringValue(this)

    val Boolean.value
        get() = BooleanValue(this)

    val Nothing?.value
        get() = NullValue

    val List<Value>.value
        get() = ListValue(this)

    fun objectValue(vararg fields: Pair<String, Value>) =
        ObjectValue(linkedMapOf(*fields.map { (n, v) -> Name(n) to v }.toTypedArray()))

    val String.variable
        get() = Variable(Name(this))
}
