package com.agilogy.kgraphql.executable.validation

import com.agilogy.kgraphql.executable.ExecutableDocument

fun ExecutableDocument.validate(): List<ExecutableDocumentValidationError> =
    listOfNotNull(
            // 5.2.1.1 Operation Name Uniqueness
            // https://spec.graphql.org/October2021/#sec-Operation-Name-Uniqueness
            operations
                .mapNotNull { it.takeIf { it.name != null } }
                .groupBy { it.name }
                .filter { it.value.size > 1 }
                .mapNotNull { (name, operations) -> DuplicateOperationName(name!!, operations) }
        )
        .flatten()
