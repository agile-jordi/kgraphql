package com.agilogy.kgraphql.common

// 2.9 Input Values - Arguments and Values

sealed interface Value {
    val isConstant: Boolean
        get() =
            when (this) {
                is ConstValue -> true
                is ListValue -> values.all { it.isConstant }
                is ObjectValue -> fields.values.all { it.isConstant }
                is Variable -> false
            }
}

sealed interface ConstValue : Value

data class IntValue(val value: Long) : ConstValue

data class FloatValue(val value: Double) : ConstValue

data class StringValue(val value: String) : ConstValue

data class BooleanValue(val value: Boolean) : ConstValue

data object NullValue : ConstValue

data class EnumValue(val name: Name) : ConstValue

sealed interface ListValue : Value {
    val values: List<Value>

    private class NonConst(override val values: List<Value>) : ListValue

    companion object {
        operator fun invoke(values: List<Value>): ListValue =
            if (values.all { it.isConstant }) ConstListValue(values.map { it as ConstValue })
            else NonConst(values)
    }
}

data class ConstListValue(override val values: List<ConstValue>) : ListValue, ConstValue

sealed interface ObjectValue : Value {
    val fields: LinkedHashMap<Name, Value>

    private class NonConst(override val fields: LinkedHashMap<Name, Value>) : ObjectValue

    companion object {
        operator fun invoke(fields: LinkedHashMap<Name, Value>) =
            if (fields.all { it.value.isConstant })
                ConstObjectValue(
                    fields.mapValues { (_, value) -> value as ConstValue }
                        as LinkedHashMap<Name, ConstValue>
                )
            else NonConst(fields)
    }
}

data class ConstObjectValue(val fields: LinkedHashMap<Name, ConstValue>) : ConstValue {
    operator fun get(field: Name): ConstValue? = fields[field]
}

data class Variable(val name: Name) : Value
