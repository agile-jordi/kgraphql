package com.agilogy.kgraphql.validation

import com.agilogy.kgraphql.InterfaceTypeDefinition
import com.agilogy.kgraphql.TypeSystemDocument

context(document: TypeSystemDocument)
fun InterfaceTypeDefinition.validate(): List<ObjectTypeDefinitionValidationError> =
    listOfNotNull(
            fields.validate()
            // TODO: https://spec.graphql.org/October2021/#sec-Interfaces.Type-Validation
        )
        .flatten()
