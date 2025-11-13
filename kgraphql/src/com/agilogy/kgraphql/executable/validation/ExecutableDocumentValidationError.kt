package com.agilogy.kgraphql.executable.validation

import arrow.core.NonEmptyList
import com.agilogy.kgraphql.domain.Name
import com.agilogy.kgraphql.executable.OperationDefinition
import com.agilogy.kgraphql.schema.TypeDefinitionWithFields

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

data class ExecutableDefinitionErrors(
    val definition: Name,
    val errors: NonEmptyList<ExecutableDefinitionError>,
) : ExecutableDocumentValidationError {
    override val path = Path.root / definition.value
}

sealed interface ExecutableDefinitionError {
    val path: Path
}

data class FieldDoesNotExist(
    override val path: Path,
    val type: TypeDefinitionWithFields,
    val field: Name,
) : ExecutableDocumentValidationError
