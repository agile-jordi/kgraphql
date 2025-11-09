package com.agilogy.kgraphql.executable.execution

import com.agilogy.kgraphql.domain.Name
import com.agilogy.kgraphql.domain.type.Type
import com.agilogy.kgraphql.domain.value.Value

sealed interface GraphQlExecutionError

sealed interface OperationNotFoundError : GraphQlExecutionError

data class OperationNameNotFoundError(val name: Name) : OperationNotFoundError

data object NotASingleOperationError : OperationNotFoundError

data class UnexpectedNullError(val type: Type) : GraphQlExecutionError

data class UnexpectedSingleValue(val value: Value) : GraphQlExecutionError

data class ResolveArgumentError(val name: Name, val error: GraphQlExecutor.CoerceValueError) :
    GraphQlExecutionError

data class ResolveVariableError(val name: Name, val error: GraphQlExecutor.CoerceValueError) :
    GraphQlExecutionError
