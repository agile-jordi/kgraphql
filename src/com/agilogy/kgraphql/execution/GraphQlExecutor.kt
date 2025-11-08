package com.agilogy.kgraphql.execution

import com.agilogy.kgraphql.Document
import com.agilogy.kgraphql.ExecutableDocument
import com.agilogy.kgraphql.Name
import com.agilogy.kgraphql.TypeSystemDocument
import com.agilogy.kgraphql.Value

interface GraphQlExecutor {
    fun executeRequest(
        schema: TypeSystemDocument,
        document: ExecutableDocument,
        operationName: String?,
        variableValues: Map<Name, Value>,
        initialValue: Value,
    ) {
        val operation = getOperation(document, operationName)
        val coercedVariableValues = coerceVariableValues(schema, operation, variableValues)
    }

    fun coerceVariableValues(schema: Document, operation: Any, variableValues: Map<Name, Value>) {
        TODO("Not yet implemented")
    }

    fun getOperation(document: ExecutableDocument, operationName: String?) {
        if (operationName == null) {}
    }
}
