package com.agilogy.kgraphql.executable.validation

import com.agilogy.kgraphql.domain.Name
import com.agilogy.kgraphql.executable.OperationDefinition

sealed interface ExecutableDocumentValidationError

data class DuplicateOperationName(val name: Name, val operations: List<OperationDefinition>) :
    ExecutableDocumentValidationError
