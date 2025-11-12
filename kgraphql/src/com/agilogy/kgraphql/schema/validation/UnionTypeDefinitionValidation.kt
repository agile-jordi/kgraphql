package com.agilogy.kgraphql.schema.validation

import com.agilogy.kgraphql.domain.Name
import com.agilogy.kgraphql.domain.type.NamedType
import com.agilogy.kgraphql.schema.ObjectTypeDefinition
import com.agilogy.kgraphql.schema.SchemaDocument
import com.agilogy.kgraphql.schema.TypeDefinition
import com.agilogy.kgraphql.schema.UnionTypeDefinition

context(document: SchemaDocument)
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
