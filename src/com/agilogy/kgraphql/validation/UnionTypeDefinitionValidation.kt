package com.agilogy.kgraphql.validation

import com.agilogy.kgraphql.Name
import com.agilogy.kgraphql.NamedType
import com.agilogy.kgraphql.ObjectTypeDefinition
import com.agilogy.kgraphql.TypeDefinition
import com.agilogy.kgraphql.TypeSystemDocument
import com.agilogy.kgraphql.UnionTypeDefinition

context(document: TypeSystemDocument)
fun UnionTypeDefinition.validate(): List<UnionTypeDefinitionValidationError> {
    val memberTypeDefinitions: Map<NamedType, TypeDefinition?> =
        memberTypes.associateWith { typeRef -> document.type(typeRef.name) }
    return listOfNotNull(
            // 0.Types must be defined
            memberTypeDefinitions
                .filter { it.value == null }
                .map { (type, _) -> UnionMemberTypeNotFound(type.name) },
            // 1. A Union type must include one or more unique member types. (type level)
            // 2. The member types of a Union type must all be Object base types
            memberTypeDefinitions
                .mapNotNull { it.value }
                .filter { it !is ObjectTypeDefinition }
                .map { IllegalUnionMemberNotObjectType(it) },
        )
        .flatten()
}

sealed interface UnionTypeDefinitionValidationError : TypeDefinitionValidationError

data class UnionMemberTypeNotFound(val name: Name) : UnionTypeDefinitionValidationError

data class IllegalUnionMemberNotObjectType(val type: TypeDefinition) :
    UnionTypeDefinitionValidationError
