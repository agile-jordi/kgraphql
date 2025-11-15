package com.agilogy.kgraphql.schema.validation

import com.agilogy.kgraphql.common.NamedType
import com.agilogy.kgraphql.common.OperationType
import com.agilogy.kgraphql.schema.ObjectTypeDefinition
import com.agilogy.kgraphql.schema.RootOperationTypeDefinition
import com.agilogy.kgraphql.schema.SchemaDefinition
import com.agilogy.kgraphql.schema.SchemaDocument

context(document: SchemaDocument)
fun SchemaDefinition.validate(): List<SchemaDefinitionValidationError> =
    listOfNotNull(
            // The query root operation type must be provided...
            rootOperationTypeDefinitions
                .filter { it.operation == OperationType.QUERY }
                .takeIf { it.isEmpty() }
                ?.let { listOf(MissingQueryRootType(this)) },
            // A schema defines the initial root operation type for each kind of operation it
            // supports: query, mutation, and subscription
            rootOperationTypeDefinitions
                .groupBy { it.operation }
                .filter { it.value.size > 1 }
                .map { (operation, definitions) ->
                    MultipleRootTypes(operation, definitions.map { it.type })
                },
            // The query, mutation, and subscription root types must all be different types if
            // provided.
            rootOperationTypeDefinitions
                .groupBy { it.type }
                .filter { it.value.size > 1 }
                .map { (name, definitions) ->
                    CoincidingTypesInDifferentOperations(name, definitions.map { it.operation })
                },
            // The query root operation type must be provided and must be an Object type.
            // The mutation root operation type is optional; if it is provided, it must be an Object
            // type. Likewise, the subscription root operation type is optional; if it is provided,
            // it must be an Object type.
            rootOperationTypeDefinitions
                .filter { document.type(it.type.name) == null }
                .map { MissingTypeNameInRootOperationTypeDefinition(it) },
            // continued
            rootOperationTypeDefinitions
                .filter { document.type(it.type.name) !is ObjectTypeDefinition? }
                .map { RootOperationTypeDefinitionMustBeObject(it) },
        )
        .flatten()

sealed interface SchemaDefinitionValidationError : SchemaDocumentValidationError

data class MissingQueryRootType(val schema: SchemaDefinition) :
    DocumentValidationErrorBase("3.3.1"), SchemaDefinitionValidationError

data class MultipleRootTypes(val operation: OperationType, val types: List<NamedType>) :
    DocumentValidationErrorBase("3.3.1"), SchemaDefinitionValidationError

data class CoincidingTypesInDifferentOperations(
    val type: NamedType,
    val operations: List<OperationType>,
) : DocumentValidationErrorBase("3.3.1"), SchemaDefinitionValidationError

data class MissingTypeNameInRootOperationTypeDefinition(
    val definition: RootOperationTypeDefinition
) : DocumentValidationErrorBase("3.3.1"), SchemaDefinitionValidationError

data class RootOperationTypeDefinitionMustBeObject(val definition: RootOperationTypeDefinition) :
    DocumentValidationErrorBase("3.3.1"), SchemaDefinitionValidationError
