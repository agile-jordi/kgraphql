package com.agilogy.kgraphql.schema.validation

import arrow.core.toNonEmptyListOrNull
import arrow.core.toNonEmptyListOrThrow
import com.agilogy.kgraphql.schema.InterfaceTypeDefinition
import com.agilogy.kgraphql.schema.SchemaDocument

context(document: SchemaDocument)
fun InterfaceTypeDefinition.validate(): List<ObjectTypeDefinitionValidationError> =
    listOfNotNull(
            listOfNotNull(
                    // 1. The field must have a unique name within that Object type
                    fields
                        .groupBy { it.name }
                        .filter { it.value.size > 1 }
                        .map { (name, fields) ->
                            RepeatedFieldName(name, fields.toNonEmptyListOrThrow())
                        },
                    // 2. For each field of an Object type:
                    fields.mapNotNull { field ->
                        field.validate().toNonEmptyListOrNull()?.let {
                            FieldValidationErrors(field, it)
                        }
                    },
                    // 4. An object type must be a super-set of all interfaces it implements
                    // TODO: https://spec.graphql.org/September2025/#sec-Objects.Type-Validation
                )
                .flatten()
            // TODO: https://spec.graphql.org/October2021/#sec-Interfaces.Type-Validation
        )
        .flatten()
