package com.agilogy.kgraphql.schema.validation

import com.agilogy.kgraphql.domain.OperationType
import com.agilogy.kgraphql.domain.type.NamedType
import com.agilogy.kgraphql.schema.ObjectTypeDefinition
import com.agilogy.kgraphql.schema.RootOperationTypeDefinition
import com.agilogy.kgraphql.schema.SchemaDefinition
import com.agilogy.kgraphql.schema.SchemaDocument

context(document: SchemaDocument)
fun SchemaDefinition.validate(): List<SchemaDefinitionValidationError> =
    listOfNotNull(
            rootOperationTypeDefinitions
                .filter { it.operation == OperationType.QUERY }
                .takeIf { it.isEmpty() }
                ?.let { listOf(MissingQueryRootType(this)) },
            rootOperationTypeDefinitions
                .groupBy { it.operation }
                .filter { it.value.size > 1 }
                .map { (operation, definitions) ->
                    MultipleRootTypes(operation, definitions.map { it.type })
                },
            rootOperationTypeDefinitions
                .groupBy { it.type }
                .filter { it.value.size > 1 }
                .map { (name, definitions) ->
                    CoincidingTypesInDifferentOperations(name, definitions.map { it.operation })
                },
            rootOperationTypeDefinitions
                .filter { document.type(it.type.name) == null }
                .map { MissingTypeNameInRootOperationTypeDefinition(it) },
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
