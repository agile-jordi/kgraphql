package com.agilogy.kgraphql.executable.validation

import arrow.core.toNonEmptyListOrThrow
import com.agilogy.kgraphql.executable.ExecutableDefinition
import com.agilogy.kgraphql.executable.ExecutableDocument

fun ExecutableDocument.validate(): List<ExecutableDocumentValidationError> =
    listOfNotNull(
            // 5.2 Operations
            // 5.2.1 Named Operation Definitions
            // 5.2.1.1 Operation Name Uniqueness
            // https://spec.graphql.org/October2021/#sec-Operation-Name-Uniqueness
            operations
                .mapNotNull { it.takeIf { it.name != null } }
                .groupBy { it.name }
                .filter { it.value.size > 1 }
                .mapNotNull { (name, operations) ->
                    DuplicateOperationName(name!!, operations.toNonEmptyListOrThrow())
                },
            // 5.2.2 Anonymous Operation Definitions
            // 5.2.2.1 Lone Anonymous Operation
            // https://spec.graphql.org/October2021/#sec-Lone-Anonymous-Operation
            listOf(AnonymousNotSingleOperation).takeIf {
                operations.size > 1 && operations.any { it.name == null }
            },
            // 5.2.3 Subscription Operation Definitions
            // https://spec.graphql.org/October2021/#sec-Subscription-Operation-Definitions
            // TODO

            definitions.toList().flatMap { it.validate() },
        )
        .flatten()

fun ExecutableDefinition.validate() = listOf<ExecutableDocumentValidationError>()
