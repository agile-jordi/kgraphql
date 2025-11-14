package com.agilogy.kgraphql.common

// 2.11 Type References

sealed interface Type {
    val innerType: NamedType
        get() =
            when (this) {
                is NonNullType -> ofType.innerType
                is ListType -> ofType.innerType
                is NamedType -> this
            }
}

sealed interface NullableType : Type

data class NamedType(val name: Name) : NullableType

data class ListType(val ofType: Type) : NullableType

data class NonNullType(val ofType: NullableType) : Type
