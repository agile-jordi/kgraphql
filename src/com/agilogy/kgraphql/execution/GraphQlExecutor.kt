package com.agilogy.kgraphql.execution

import arrow.core.Either
import arrow.core.raise.either
import arrow.core.toNonEmptyListOrThrow
import com.agilogy.kgraphql.ExecutableDocument
import com.agilogy.kgraphql.Field
import com.agilogy.kgraphql.FragmentSpread
import com.agilogy.kgraphql.InlineFragment
import com.agilogy.kgraphql.InputObjectTypeDefinition
import com.agilogy.kgraphql.InterfaceTypeDefinition
import com.agilogy.kgraphql.ListType
import com.agilogy.kgraphql.ListValue
import com.agilogy.kgraphql.Name
import com.agilogy.kgraphql.NamedType
import com.agilogy.kgraphql.NonNullType
import com.agilogy.kgraphql.NullValue
import com.agilogy.kgraphql.ObjectTypeDefinition
import com.agilogy.kgraphql.ObjectValue
import com.agilogy.kgraphql.OperationDefinition
import com.agilogy.kgraphql.OperationType
import com.agilogy.kgraphql.PrimitiveTypeDefinition
import com.agilogy.kgraphql.SelectionSet
import com.agilogy.kgraphql.Type
import com.agilogy.kgraphql.TypeDefinition
import com.agilogy.kgraphql.TypeSystemDocument
import com.agilogy.kgraphql.UnionTypeDefinition
import com.agilogy.kgraphql.Value
import com.agilogy.kgraphql.Variable

object GraphQlExecutor {

    // 6.1 Executing Requests https://spec.graphql.org/October2021/#ExecuteRequest()
    context(schema: TypeSystemDocument)
    fun executeRequest(
        document: ExecutableDocument,
        operationName: Name? = null,
        variableValues: Map<Name, Value> = emptyMap(),
        initialValue: ObjectValue,
    ): Either<GraphQlExecutionError, ObjectValue> = either {
        context(document) {
            val operation = getOperation(operationName).bind()
            val coercedVariableValues = coerceVariableValues(operation, variableValues).bind()
            when (operation.operationType) {
                OperationType.QUERY ->
                    executeQuery(operation, coercedVariableValues, initialValue).bind()
                OperationType.MUTATION -> TODO()
                OperationType.SUBSCRIPTION -> TODO()
            }
        }
    }

    // https://spec.graphql.org/October2021/#GetOperation()
    context(document: ExecutableDocument)
    fun getOperation(operationName: Name?): Either<GraphQlExecutionError, OperationDefinition> =
        either {
            if (operationName == null) {
                document.operations.singleOrNull() ?: raise(NotASingleOperationError)
            } else {
                document.operation(operationName)
                    ?: raise(OperationNameNotFoundError(operationName))
            }
        }

    // 6.1.2 Coercing Variable Values https://spec.graphql.org/October2021/#CoerceVariableValues()
    context(schema: TypeSystemDocument)
    fun coerceVariableValues(
        operation: OperationDefinition,
        variableValues: Map<Name, Value>,
    ): Either<CoerceVariableValuesError, Map<Name, Value>> = either {
        val coercedVariables = mutableMapOf<Name, Value>()
        val variableDefinitions = operation.variableDefinitions
        variableDefinitions.forEach { variableDefinition ->
            val variableName = variableDefinition.variable.name
            val variableType = variableDefinition.type
            require(variableType.isInput) {
                "Expected variable $variableName to be of an input type but it is of type $variableType"
            }
            val defaultValue = variableDefinition.defaultValue
            val valueFromVariables = variableValues[variableName]
            if (valueFromVariables == null && defaultValue != null) {
                coercedVariables[variableName] = defaultValue
            } else if (variableType is NonNullType && valueFromVariables == null) {
                raise(MissingVariableValue(variableName))
            } else if (valueFromVariables != null) {
                if (valueFromVariables == NullValue) {
                    coercedVariables[variableName] = valueFromVariables
                } else {
                    val coercedValue = variableType.coerce(valueFromVariables)
                    coercedVariables[variableName] = coercedValue
                }
            }
        }
        coercedVariables
    }

    // TODO
    fun Type.coerce(value: Value): Value = value

    // 6.2.1 Query https://spec.graphql.org/October2021/#ExecuteQuery()
    context(schema: TypeSystemDocument, document: ExecutableDocument)
    fun executeQuery(
        operation: OperationDefinition,
        variableValues: Map<Name, Value>,
        initialValue: ObjectValue,
    ) = either {
        val queryType: ObjectTypeDefinition =
            (schema.type(schema.schemaDefinition.queryType.name)
                ?: throw IllegalArgumentException("No query type defined in schema"))
                as? ObjectTypeDefinition
                ?: throw IllegalArgumentException("The schema query type is not an object type")
        val selectionSet = operation.selectionSet
        executeSelectionSet(selectionSet, queryType, initialValue, variableValues).bind()
    }

    // 6.3 Executing Selection Sets https://spec.graphql.org/October2021/#ExecuteSelectionSet()
    context(schema: TypeSystemDocument, document: ExecutableDocument)
    fun executeSelectionSet(
        selectionSet: SelectionSet,
        objectType: ObjectTypeDefinition,
        objectValue: ObjectValue,
        variableValues: Map<Name, Value>,
    ): Either<GraphQlExecutionError, ObjectValue> = either {
        val groupedFieldSet = collectFields(objectType, selectionSet, variableValues)
        val resultMap = LinkedHashMap<Name, Value>()
        groupedFieldSet.forEach { (responseKey, fields) ->
            val fieldName = fields.first().name
            val fieldType =
                objectType.field(fieldName)
                    ?: throw IllegalArgumentException(
                        "Field $fieldName not found in ${objectType.name}"
                    )
            val responseValue =
                executeField(objectType, objectValue, fieldType.type, fields, variableValues).bind()
            resultMap[responseKey] = responseValue
        }
        ObjectValue(resultMap)
    }

    // 6.3.2 Field Collection https://spec.graphql.org/October2021/#CollectFields()

    context(schema: TypeSystemDocument, document: ExecutableDocument)
    fun collectFields(
        objectType: ObjectTypeDefinition,
        selectionSet: SelectionSet,
        variableValues: Map<Name, Value>,
        previouslyVisitedFragments: Set<Name> = emptySet(),
    ): Map<Name, List<Field>> {
        val visitedFragments: MutableSet<Name> =
            mutableSetOf(*previouslyVisitedFragments.toTypedArray())
        val groupedFields = LinkedHashMap<Name, MutableList<Field>>()
        selectionSet.selections.forEach { selection ->
            // TODO: Skips
            // TODO: Includes
            when (selection) {
                is Field -> {
                    val responseKey = selection.alias ?: selection.name
                    groupedFields.getOrPut(responseKey) { mutableListOf() }.add(selection)
                }
                is FragmentSpread -> {
                    val fragmentSpreadName = selection.name
                    if (fragmentSpreadName !in visitedFragments) {
                        visitedFragments.add(fragmentSpreadName)
                        val fragment = document.fragment(fragmentSpreadName)
                        if (fragment != null) {
                            val fragmentType =
                                schema.type(fragment.typeCondition.name)
                                    ?: throw IllegalArgumentException(
                                        "Fragment type condition ${fragment.typeCondition.name} does not exist"
                                    )
                            if (doesFragmentTypeApply(objectType, fragmentType)) {
                                val fragmentSelectionSet = fragment.selectionSet
                                val fragmentGroupedFieldSet =
                                    collectFields(
                                        objectType,
                                        fragmentSelectionSet,
                                        variableValues,
                                        visitedFragments,
                                    )
                                fragmentGroupedFieldSet.forEach { (responseKey, fields) ->
                                    groupedFields
                                        .getOrPut(responseKey) { mutableListOf() }
                                        .addAll(fields)
                                }
                            }
                        }
                    }
                }
                is InlineFragment -> {
                    val fragmentType =
                        selection.typeCondition?.let { fragmentTypeCondition ->
                            schema.type(fragmentTypeCondition.name)
                                ?: throw IllegalArgumentException(
                                    "Fragment type condition ${fragmentTypeCondition.name} does not exist"
                                )
                        }
                    if (fragmentType == null || doesFragmentTypeApply(objectType, fragmentType)) {
                        val fragmentSelectionSet = selection.selectionSet
                        val fragmentGroupedFieldSet =
                            collectFields(
                                objectType,
                                fragmentSelectionSet,
                                variableValues,
                                visitedFragments,
                            )
                        fragmentGroupedFieldSet.forEach { (responseKey, fields) ->
                            groupedFields.getOrPut(responseKey) { mutableListOf() }.addAll(fields)
                        }
                    }
                }
            }
        }
        return groupedFields
    }

    fun doesFragmentTypeApply(
        objectType: ObjectTypeDefinition,
        fragmentType: TypeDefinition,
    ): Boolean = TODO()

    // 6.4 Execute Fields https://spec.graphql.org/October2021/#ExecuteField()

    context(schema: TypeSystemDocument, document: ExecutableDocument)
    fun executeField(
        objectType: ObjectTypeDefinition,
        objectValue: ObjectValue,
        fieldType: Type,
        fields: List<Field>,
        variableValues: Map<Name, Value>,
    ): Either<GraphQlExecutionError, Value> = either {
        val field = fields.first()
        val fieldName = field.name
        val argumentValues = coerceArgumentValues(objectType, field, variableValues).bind()
        val resolvedValue = resolveFieldValue(objectType, objectValue, fieldName, argumentValues)
        completeValue(fieldType, fields, resolvedValue, variableValues).bind()
    }

    // 6.4.1 Coercing Field Arguments https://spec.graphql.org/October2021/#CoerceArgumentValues()

    fun coerceArgumentValues(
        objectType: ObjectTypeDefinition,
        field: Field,
        variableValues: Map<Name, Value>,
    ): Either<GraphQlExecutionError, Map<Name, Value>> = either {
        val coercedValues = mutableMapOf<Name, Value>()
        val argumentValues = field.arguments
        val fieldName = field.name
        val argumentDefinitions = objectType.field(fieldName)?.arguments ?: emptyList()
        argumentDefinitions.forEach { argumentDefinition ->
            val argumentName = argumentDefinition.name
            val argumentType = argumentDefinition.type
            val defaultValue = argumentDefinition.defaultValue
            val hasValue = argumentValues.containsKey(argumentName)
            val argumentValue = argumentValues[argumentName]
            val value =
                if (argumentValue is Variable) {
                    val variableName = argumentValue.name
                    variableValues[variableName]
                } else argumentValue
            if (value == null && defaultValue != null) {
                coercedValues[argumentName] = defaultValue
            } else if (argumentType is NonNullType && !hasValue) {
                raise(MissingArgumentValue(objectType.name, fieldName, argumentName))
            } else if (value != null) {
                if (value == NullValue) {
                    coercedValues[argumentName] = value
                } else if (argumentValue is Variable) {
                    coercedValues[argumentName] = argumentType.coerce(value)
                } else {
                    // TODO: Coerce value
                    // https://spec.graphql.org/October2021/#CoerceArgumentValues() (5.j.iii)
                    coercedValues[argumentName] = argumentType.coerce(value)
                }
            }
        }
        coercedValues
    }

    // 6.4.2 Value Resolution https://spec.graphql.org/October2021/#ResolveFieldValue()

    fun resolveFieldValue(
        objectType: ObjectTypeDefinition,
        objectValue: ObjectValue,
        fieldName: Name,
        argumentValues: Map<Name, Value>,
    ): Value {
        // TODO: Get the resolver, use arguments
        val result = objectValue.fields[fieldName]
        return result ?: NullValue
    }

    // 6.4.3 Value Completion https://spec.graphql.org/October2021/#CompleteValue()
    context(schema: TypeSystemDocument, document: ExecutableDocument)
    fun completeValue(
        fieldType: Type,
        fields: List<Field>,
        result: Value,
        variableValues: Map<Name, Value>,
    ): Either<GraphQlExecutionError, Value> = either {
        if (fieldType is NonNullType) {
            val innerType = fieldType.ofType
            val completedResult = completeValue(innerType, fields, result, variableValues).bind()
            if (completedResult == NullValue) raise(UnexpectedNullError(fieldType))
            completedResult
        } else if (result == NullValue) {
            NullValue
        } else
            when (fieldType) {
                is NonNullType -> throw IllegalStateException("Unreachable")
                is ListType -> {
                    if (result !is ListValue) raise(UnexpectedSingleValue(result))
                    val innerType = fieldType.ofType
                    ListValue(
                        result.values.map { value ->
                            completeValue(innerType, fields, value, variableValues).bind()
                        }
                    )
                }
                is NamedType ->
                    when (val t = schema.type(fieldType.name)) {
                        is PrimitiveTypeDefinition -> coerceResult(fieldType, result)
                        is ObjectTypeDefinition ->
                            executeSelectionSet(
                                    mergeSelectionSet(fields),
                                    t,
                                    result as? ObjectValue
                                        ?: throw IllegalArgumentException(
                                            "Expected ObjectValue for $t but got $result"
                                        ),
                                    variableValues,
                                )
                                .bind()
                        is InterfaceTypeDefinition -> TODO()
                        is UnionTypeDefinition -> TODO()
                        is InputObjectTypeDefinition -> TODO()
                        null -> TODO()
                    }
            }
    }

    fun mergeSelectionSet(fields: List<Field>): SelectionSet =
        SelectionSet(
            fields
                .asIterable()
                .flatMap { it.selectionSet?.selections ?: emptyList() }
                .toNonEmptyListOrThrow()
        )

    // TODO
    fun coerceResult(fieldType: NamedType, result: Value): Value = result
}

sealed interface GraphQlExecutionError

sealed interface OperationNotFoundError : GraphQlExecutionError

data class OperationNameNotFoundError(val name: Name) : GraphQlExecutionError

data object NotASingleOperationError : GraphQlExecutionError

sealed interface ExecuteSelectionSetError : GraphQlExecutionError

data class UnexpectedNullError(val type: Type) : GraphQlExecutionError

data class UnexpectedSingleValue(val value: Value) : GraphQlExecutionError

sealed interface CoerceVariableValuesError : GraphQlExecutionError

data class MissingVariableValue(val name: Name) : CoerceVariableValuesError

data class MissingArgumentValue(val objectName: Name, val fieldName: Name, val argumentName: Name) :
    CoerceVariableValuesError
