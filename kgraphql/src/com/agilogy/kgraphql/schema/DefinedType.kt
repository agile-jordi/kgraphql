package com.agilogy.kgraphql.schema

import com.agilogy.kgraphql.common.ListType
import com.agilogy.kgraphql.common.NamedType
import com.agilogy.kgraphql.common.NonNullType
import com.agilogy.kgraphql.common.NullableType
import com.agilogy.kgraphql.common.Type

sealed interface DefinedType {
    sealed interface Nullable : DefinedType

    data class List(val ofType: DefinedType) : Nullable

    data class NonNull(val ofType: Nullable) : DefinedType
}

context(ctx: SchemaContext)
val NullableType.defined: DefinedType.Nullable
    get() =
        when (this) {
            is ListType -> DefinedType.List(ofType.defined)
            is NamedType -> definition
        }

context(ctx: SchemaContext)
val Type.defined: DefinedType
    get() =
        when (this) {
            is NonNullType -> DefinedType.NonNull(ofType.defined)
            is ListType,
            is NamedType -> defined
        }

context(ctx: SchemaContext)
val NamedType.definition: TypeDefinition
    get() = ctx.schemaDocument.type(this.name)!! // TODO: Handle errors
