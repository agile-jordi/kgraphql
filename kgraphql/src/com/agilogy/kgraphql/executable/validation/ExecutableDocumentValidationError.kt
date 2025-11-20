package com.agilogy.kgraphql.executable.validation

import arrow.core.NonEmptyList
import com.agilogy.kgraphql.common.Name
import com.agilogy.kgraphql.common.OperationType
import com.agilogy.kgraphql.common.Path
import com.agilogy.kgraphql.executable.OperationDefinition
import com.agilogy.kgraphql.schema.OutputTypeDefinitionWithFields
import com.agilogy.kgraphql.schema.TypeDefinition

sealed interface ExecutableDocumentValidationError {
    val path: Path
}

data class DuplicateOperationName(
    val name: Name,
    val operations: NonEmptyList<OperationDefinition>,
) : ExecutableDocumentValidationError {
    override val path = Path.root / name.value
}

data object AnonymousNotSingleOperation : ExecutableDocumentValidationError {
    override val path = Path.root
}

data class UnsupportedOperation(val operationType: OperationType) :
    ExecutableDocumentValidationError {
    override val path = Path.root / operationType.name
}

sealed interface ExecutableDefinitionValidationError : ExecutableDocumentValidationError

data class FieldDoesNotExist(override val path: Path, val type: OutputTypeDefinitionWithFields) :
    ExecutableDefinitionValidationError

data class TypeDoesNotAdmitSelection(override val path: Path, val type: TypeDefinition) :
    ExecutableDefinitionValidationError
