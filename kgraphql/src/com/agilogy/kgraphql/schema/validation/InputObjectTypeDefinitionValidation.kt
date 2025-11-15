package com.agilogy.kgraphql.schema.validation

import arrow.core.NonEmptyList
import arrow.core.toNonEmptyListOrThrow
import com.agilogy.kgraphql.common.Name
import com.agilogy.kgraphql.schema.InputObjectTypeDefinition
import com.agilogy.kgraphql.schema.InputValueDefinition
import com.agilogy.kgraphql.schema.SchemaDocument
import kotlin.collections.component1

context(document: SchemaDocument)
fun InputObjectTypeDefinition.validate(): List<InputObjectTypeDefinitionValidationError> =
    listOfNotNull(
            // 1. An Input Object type must define one or more input fields. (type level)
            // 2. For each input field of an Input Object type:
            // 2.1 The input field must have a unique name within that Input Object type
            inputFields
                .groupBy { it.name }
                .filter { it.value.size > 1 }
                .asIterable()
                .map { (name, fields) ->
                    RepeatedInputFieldName(name, fields.toNonEmptyListOrThrow())
                },
            // 2.2 and 2.3
            inputFields.map { it.validate() }.flatten(),
            // TODO: https://spec.graphql.org/October2021/#sec-Input-Objects.Type-Validation
        )
        .flatten()

sealed interface InputObjectTypeDefinitionValidationError : TypeDefinitionValidationError

data class RepeatedInputFieldName(val name: Name, val fields: NonEmptyList<InputValueDefinition>) :
    InputObjectTypeDefinitionValidationError
