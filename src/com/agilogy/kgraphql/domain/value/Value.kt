package com.agilogy.kgraphql.domain.value

import com.agilogy.kgraphql.domain.Name

// 2.9 Input Values - Arguments and Values

sealed interface Value {
    val isConstant: Boolean
        get() =
            when (this) {
                is BooleanValue,
                is EnumValue,
                is FloatValue,
                is IntValue,
                is StringValue -> true
                NullValue -> true
                is ListValue -> values.all { it.isConstant }
                is ObjectValue -> fields.values.all { it.isConstant }
                is Variable -> false
            }
}

data class IntValue(val value: Long) : Value

data class FloatValue(val value: Double) : Value

data class StringValue(val value: String) : Value

data class BooleanValue(val value: Boolean) : Value

data object NullValue : Value

data class EnumValue(val name: Name) : Value

data class ListValue(val values: List<Value>) : Value

data class ObjectValue(val fields: LinkedHashMap<Name, Value>) : Value

typealias ObjectField = Pair<Name, Value>

data class Variable(val name: Name) : Value
