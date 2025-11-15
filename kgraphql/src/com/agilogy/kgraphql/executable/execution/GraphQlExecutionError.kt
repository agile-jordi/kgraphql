package com.agilogy.kgraphql.executable.execution

import arrow.core.NonEmptyList
import com.agilogy.kgraphql.common.Name
import com.agilogy.kgraphql.common.Type
import com.agilogy.kgraphql.common.Value
import com.agilogy.kgraphql.executable.validation.ExecutableDocumentValidationError

sealed interface GraphQlExecutionError

sealed interface OperationNotFoundError : GraphQlExecutionError

data class OperationNameNotFoundError(val name: Name) : OperationNotFoundError

data object NotASingleOperationError : OperationNotFoundError

data class UnexpectedNullError(val type: Type) : GraphQlExecutionError

data class UnexpectedSingleValue(val value: Value) : GraphQlExecutionError

data class ResolveArgumentError(val name: Name, val error: CoerceValueError) : GraphQlExecutionError

data class ResolveVariableError(val name: Name, val error: CoerceValueError) : GraphQlExecutionError

sealed interface CoerceValueError

data object MissingValueError : CoerceValueError

data object UnexpectedNullValueError : CoerceValueError

data class DocumentValidationErrors(val errors: NonEmptyList<ExecutableDocumentValidationError>) :
    GraphQlExecutionError
