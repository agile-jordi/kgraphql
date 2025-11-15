package com.agilogy.kgraphql.schema.validation

import com.agilogy.kgraphql.schema.EnumTypeDefinition
import com.agilogy.kgraphql.schema.InputObjectTypeDefinition
import com.agilogy.kgraphql.schema.InterfaceTypeDefinition
import com.agilogy.kgraphql.schema.ObjectTypeDefinition
import com.agilogy.kgraphql.schema.ScalarTypeDefinition
import com.agilogy.kgraphql.schema.SchemaDocument
import com.agilogy.kgraphql.schema.TypeDefinition
import com.agilogy.kgraphql.schema.UnionTypeDefinition

context(document: SchemaDocument)
fun TypeDefinition.validate(): List<TypeDefinitionValidationError> =
    when (this) {
        is EnumTypeDefinition -> validate()
        is InputObjectTypeDefinition -> validate()
        is InterfaceTypeDefinition -> validate()
        is ObjectTypeDefinition -> validate()
        is ScalarTypeDefinition -> emptyList()
        is UnionTypeDefinition -> validate()
    }

sealed interface TypeDefinitionValidationError
