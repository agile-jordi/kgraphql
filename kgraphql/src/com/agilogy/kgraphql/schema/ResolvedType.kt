package com.agilogy.kgraphql.schema

import com.agilogy.kgraphql.common.ListType
import com.agilogy.kgraphql.common.NamedType
import com.agilogy.kgraphql.common.NonNullType
import com.agilogy.kgraphql.common.NullableType
import com.agilogy.kgraphql.common.Type

sealed interface ResolvedType {
    sealed interface Nullable : ResolvedType

    data class List(val ofType: ResolvedType) : Nullable

    data class NonNull(val ofType: Nullable) : ResolvedType
}

context(schema: SchemaDocument)
val NamedType.definition: TypeDefinition?
    get() = schema.type(name)

context(schema: SchemaDocument)
val NullableType.resolved: ResolvedType.Nullable
    get() =
        when (this) {
            is ListType -> ResolvedType.List(ofType.resolved)
            is NamedType -> definition!!
        }

context(schema: SchemaDocument)
val Type.resolved: ResolvedType
    get() =
        when (this) {
            is NonNullType -> ResolvedType.NonNull(ofType.resolved)
            is ListType,
            is NamedType -> resolved
        }
