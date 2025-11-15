package com.agilogy.kgraphql.schema.validation

import com.agilogy.kgraphql.schema.DirectiveDefinition

fun DirectiveDefinition.validate() =
    listOf<DirectiveDefinitionValidationError>(
        // TODO: https://spec.graphql.org/October2021/#sec-Type-System.Directives.Validation
    )

sealed interface DirectiveDefinitionValidationError
