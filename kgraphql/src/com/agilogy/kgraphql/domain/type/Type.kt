package com.agilogy.kgraphql.domain.type

import com.agilogy.kgraphql.domain.Name

// 2.11 Type References

sealed interface Type {}

sealed interface NullableType : Type

data class NamedType(val name: Name) : NullableType

data class ListType(val ofType: Type) : NullableType

data class NonNullType(val ofType: NullableType) : Type
