package com.agilogy.kgraphql.executable.execution

import arrow.core.NonEmptyList
import com.agilogy.kgraphql.common.Name
import com.agilogy.kgraphql.common.OperationType
import com.agilogy.kgraphql.common.Value
import com.agilogy.kgraphql.executable.VariableDefinition
import com.agilogy.kgraphql.executable.validation.ExecutableDocumentValidationError
import com.agilogy.kgraphql.schema.DefinedType
import com.agilogy.kgraphql.schema.InputValueDefinition

sealed interface GraphQlExecutionError

sealed interface GetOperationError : GraphQlExecutionError {

    /** An operation name was provided that does not match any operation defined in the document. */
    data class OperationNameNotFound(val name: Name) : GetOperationError

    /**
     * No operation name was provided, and the document contains multiple operations.
     *
     * To execute a request, the executor must have a selected operation name to run if the document
     * defines multiple operations, otherwise the document is expected to only contain a single
     * operation.
     */
    data object NotASingleOperation : GetOperationError
}

data class UnsupportedOperation(val operationType: OperationType) : GraphQlExecutionError

data class UnexpectedNullError(val type: DefinedType) : GraphQlExecutionError

data class UnexpectedSingleValue(val value: Value) : GraphQlExecutionError

/** Error coercing the value of the variable defined as [argumentDefinition]. */
data class CoerceArgumentError(
    val argumentDefinition: InputValueDefinition,
    val providedValue: Value?,
    val error: CoerceValueError,
) : GraphQlExecutionError

/** Error coercing the value of the variable defined as [variableDefinition]. */
data class CoerceVariableError(
    val variableDefinition: VariableDefinition,
    val providedValue: Value?,
    val error: CoerceValueError,
) : GraphQlExecutionError

sealed interface CoerceValueError

/** A non-nullable argument or variable value is missing and it does not have a default value. */
data object MissingValueError : CoerceValueError

/** A non-nullable argument or variable provided value is null. */
data object UnexpectedNullValueError : CoerceValueError

data class DocumentValidationErrors(val errors: NonEmptyList<ExecutableDocumentValidationError>) :
    GraphQlExecutionError

// data class InvalidSchemaError(val error: SchemaDocumentValidationError) : GraphQlExecutionError
