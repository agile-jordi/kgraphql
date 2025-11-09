package com.agilogy.kgraphql.schema.validation

import arrow.core.NonEmptyList
import arrow.core.toNonEmptyListOrThrow
import com.agilogy.kgraphql.domain.Name
import com.agilogy.kgraphql.schema.EnumTypeDefinition
import com.agilogy.kgraphql.schema.EnumValueDefinition
import com.agilogy.kgraphql.schema.SchemaDocument

context(document: SchemaDocument)
fun EnumTypeDefinition.validate(): List<EnumTypeDefinitionValidationError> =
    listOfNotNull(
            enumValues
                .groupBy { it.name }
                .filter { it.value.size > 1 }
                .map { (name, entries) ->
                    DuplicateEnumEntryName(name, entries.toNonEmptyListOrThrow())
                }
        )
        .flatten()

sealed interface EnumTypeDefinitionValidationError : TypeDefinitionValidationError

data class DuplicateEnumEntryName(val name: Name, val entries: NonEmptyList<EnumValueDefinition>) :
    DocumentValidationErrorBase("3.9"), EnumTypeDefinitionValidationError
