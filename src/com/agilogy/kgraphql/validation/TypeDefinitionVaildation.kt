package com.agilogy.kgraphql.validation

import com.agilogy.kgraphql.EnumTypeDefinition
import com.agilogy.kgraphql.InputObjectTypeDefinition
import com.agilogy.kgraphql.InterfaceTypeDefinition
import com.agilogy.kgraphql.ObjectTypeDefinition
import com.agilogy.kgraphql.ScalarTypeDefinition
import com.agilogy.kgraphql.TypeDefinition
import com.agilogy.kgraphql.TypeSystemDocument
import com.agilogy.kgraphql.UnionTypeDefinition

context(document: TypeSystemDocument)
fun TypeDefinition.validate(): List<TypeDefinitionValidationError> =
    when (this) {
        is EnumTypeDefinition -> validate()
        is InputObjectTypeDefinition -> TODO()
        is InterfaceTypeDefinition -> validate()
        is ObjectTypeDefinition -> validate()
        is ScalarTypeDefinition -> TODO()
        is UnionTypeDefinition -> validate()
    }

sealed interface TypeDefinitionValidationError
