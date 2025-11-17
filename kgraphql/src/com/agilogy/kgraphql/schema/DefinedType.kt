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

context(schema: SchemaDocument)
val NamedType.definition: TypeDefinition?
    get() = schema.type(name)

context(schema: SchemaDocument)
val NullableType.defined: DefinedType.Nullable
    get() =
        when (this) {
            is ListType -> DefinedType.List(ofType.defined)
            is NamedType -> definition!!
        }

context(schema: SchemaDocument)
val Type.defined: DefinedType
    get() =
        when (this) {
            is NonNullType -> DefinedType.NonNull(ofType.defined)
            is ListType,
            is NamedType -> defined
        }
