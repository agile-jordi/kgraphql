package com.agilogy.kgraphql.schema.validation

import com.agilogy.kgraphql.schema.InterfaceTypeDefinition
import com.agilogy.kgraphql.schema.SchemaDocument

context(document: SchemaDocument)
fun InterfaceTypeDefinition.validate(): List<ObjectTypeDefinitionValidationError> =
    listOfNotNull(
            fields.validate()
            // TODO: https://spec.graphql.org/October2021/#sec-Interfaces.Type-Validation
        )
        .flatten()
