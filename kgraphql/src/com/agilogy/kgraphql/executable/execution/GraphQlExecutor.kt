package com.agilogy.kgraphql.executable.execution

import arrow.core.Either
import arrow.core.EitherNel
import arrow.core.getOrElse
import arrow.core.raise.accumulate
import arrow.core.raise.either
import arrow.core.toNonEmptyListOrNull
import arrow.core.toNonEmptyListOrThrow
import com.agilogy.arrow.utils.accumulateError
import com.agilogy.kgraphql.common.ListType
import com.agilogy.kgraphql.common.ListValue
import com.agilogy.kgraphql.common.Name
import com.agilogy.kgraphql.common.NamedType
import com.agilogy.kgraphql.common.NonNullType
import com.agilogy.kgraphql.common.NullValue
import com.agilogy.kgraphql.common.ObjectValue
import com.agilogy.kgraphql.common.OperationType
import com.agilogy.kgraphql.common.Type
import com.agilogy.kgraphql.common.Value
import com.agilogy.kgraphql.common.Variable
import com.agilogy.kgraphql.executable.ExecutableDocument
import com.agilogy.kgraphql.executable.Field
import com.agilogy.kgraphql.executable.FragmentSpread
import com.agilogy.kgraphql.executable.InlineFragment
import com.agilogy.kgraphql.executable.OperationDefinition
import com.agilogy.kgraphql.executable.SelectionSet
import com.agilogy.kgraphql.executable.validation.definition
import com.agilogy.kgraphql.executable.validation.validate
import com.agilogy.kgraphql.schema.EnumTypeDefinition
import com.agilogy.kgraphql.schema.InputObjectTypeDefinition
import com.agilogy.kgraphql.schema.InterfaceTypeDefinition
import com.agilogy.kgraphql.schema.ObjectTypeDefinition
import com.agilogy.kgraphql.schema.PrimitiveTypeDefinition
import com.agilogy.kgraphql.schema.ScalarTypeDefinition
import com.agilogy.kgraphql.schema.SchemaDocument
import com.agilogy.kgraphql.schema.UnionTypeDefinition

object GraphQlExecutor {

    // 6.1 Executing Requests https://spec.graphql.org/October2021/#ExecuteRequest()
    context(schema: SchemaDocument)
    fun executeRequest(
        document: ExecutableDocument,
        operationName: Name? = null,
        variableValues: Map<Name, Value> = emptyMap(),
        initialValue: ObjectValue,
    ): EitherNel<GraphQlExecutionError, ObjectValue> = either {
        accumulate {
            document.validate().toNonEmptyListOrNull()?.let {
                DocumentValidationErrors(it).accumulateError()
            }
            context(document) {
                val operation by getOperation(document, operationName).bindOrAccumulate()
                val coercedVariableValues by
                    coerceVariableValues(operation, variableValues).bindNelOrAccumulate()
                val res by
                    when (operation.operationType) {
                        OperationType.QUERY ->
                            executeQuery(operation, coercedVariableValues, initialValue)
                                .bindOrAccumulate()

                        OperationType.MUTATION -> TODO()
                        OperationType.SUBSCRIPTION -> TODO()
                    }
                res
            }
        }
    }

    // https://spec.graphql.org/October2021/#GetOperation()
    fun getOperation(
        document: ExecutableDocument,
        operationName: Name?,
    ): Either<OperationNotFoundError, OperationDefinition> = either {
        if (operationName == null) {
            document.operations.singleOrNull()
                // Already validated by validate()?
                ?: raise(NotASingleOperationError)
        } else {
            document.operation(operationName)
                // // Already validated by validate()?
                ?: raise(OperationNameNotFoundError(operationName))
        }
    }

    // 6.1.2 Coercing Variable Values https://spec.graphql.org/October2021/#CoerceVariableValues()
    context(schema: SchemaDocument)
    fun coerceVariableValues(
        operation: OperationDefinition,
        variableValues: Map<Name, Value>,
    ): EitherNel<ResolveVariableError, Map<Name, Value>> = either {
        accumulate {
            operation.variableDefinitions
                .mapOrAccumulate { variableDefinition ->
                    val variableName = variableDefinition.variable.name
                    // Already validated by validate()?
                    require(variableDefinition.type.isInput) {
                        "Expected variable $variableName to be of an input type but it is of type ${variableDefinition.type}"
                    }
                    val valueFromVariables = variableValues[variableName]

                    val coercedResult =
                        coerceValue(
                                valueFromVariables,
                                variableDefinition.defaultValue,
                                variableDefinition.type,
                            )
                            .getOrElse { raise(ResolveVariableError(variableName, it)) }
                    variableDefinition.variable.name to coercedResult
                }
                .toMap()
        }
    }

    // Part of https://spec.graphql.org/October2021/#sec-Coercing-Variable-Values
    private fun coerceValue(
        providedValue: Value?,
        defaultValue: Value?,
        type: Type,
    ): Either<CoerceValueError, Value> = either {
        val result = providedValue ?: defaultValue ?: NullValue
        if (type is NonNullType && providedValue == null && defaultValue == null)
            raise(MissingValueError)
        if (type is NonNullType && result == NullValue) raise(UnexpectedNullValueError)
        if (providedValue == null || result == NullValue) result else type.coerce(providedValue)
    }

    // Part of https://spec.graphql.org/October2021/#sec-Coercing-Variable-Values
    // TODO: coerce value according to the input coercion rules of variableType
    fun Type.coerce(value: Value): Value = value

    // 6.2.1 Query https://spec.graphql.org/October2021/#ExecuteQuery()
    context(schema: SchemaDocument, document: ExecutableDocument)
    fun executeQuery(
        operation: OperationDefinition,
        variableValues: Map<Name, Value>,
        initialValue: ObjectValue,
    ): Either<GraphQlExecutionError, ObjectValue> = either {
        val queryType: ObjectTypeDefinition =
            schema.schemaDefinition.queryType.definition as ObjectTypeDefinition
        val selectionSet = operation.selectionSet
        executeSelectionSet(selectionSet, queryType, initialValue, variableValues).bind()
    }

    // 6.3 Executing Selection Sets https://spec.graphql.org/October2021/#ExecuteSelectionSet()
    context(schema: SchemaDocument, document: ExecutableDocument)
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
    context(schema: SchemaDocument, document: ExecutableDocument)
    fun collectFields(
        objectType: ObjectTypeDefinition,
        selectionSet: SelectionSet,
        variableValues: Map<Name, Value>,
        visitedFragments: MutableSet<Name> = mutableSetOf(),
    ): Map<Name, List<Field>> {
        val res =
            selectionSet.selections.asSequence().flatMap { selection ->
                // TODO: Skips
                // TODO: Includes
                when (selection) {
                    is Field ->
                        sequenceOf(MapEntry((selection.alias ?: selection.name), listOf(selection)))

                    is FragmentSpread ->
                        selection.name
                            .takeIf { it !in visitedFragments }
                            ?.let {
                                visitedFragments.add(it)
                                document.fragment(it)
                            }
                            ?.takeIf { doesFragmentTypeApply(objectType, it.typeCondition) }
                            ?.let { fragment ->
                                collectFields(
                                        objectType,
                                        fragment.selectionSet,
                                        variableValues,
                                        visitedFragments,
                                    )
                                    .asSequence()
                            } ?: emptySequence()

                    is InlineFragment ->
                        selection
                            .takeIf { doesFragmentTypeApply(objectType, it.typeCondition) }
                            ?.let {
                                collectFields(
                                        objectType,
                                        it.selectionSet,
                                        variableValues,
                                        visitedFragments,
                                    )
                                    .asSequence()
                            } ?: emptySequence()
                }
            }

        val groupedFields: LinkedHashMap<Name, MutableList<Field>> = LinkedHashMap()
        res.forEach { (responseKey, fields) ->
            groupedFields.getOrPut(responseKey) { mutableListOf() }.addAll(fields)
        }
        return groupedFields
    }

    private data class MapEntry<K, V>(override val key: K, override val value: V) : Map.Entry<K, V>

    context(schema: SchemaDocument)
    fun doesFragmentTypeApply(
        objectType: ObjectTypeDefinition,
        fragmentTypeCondition: NamedType?,
    ): Boolean {
        val fragmentType =
            fragmentTypeCondition?.let {
                schema.type(it.name)
                    ?: throw IllegalArgumentException(
                        "Fragment type condition ${fragmentTypeCondition.name} does not exist"
                    )
            }
        return when (fragmentType) {
            null -> true
            is ObjectTypeDefinition -> objectType.name == fragmentType.name
            is InterfaceTypeDefinition ->
                objectType.implementsInterfaces.contains(NamedType(fragmentType.name))

            is UnionTypeDefinition -> fragmentType.memberTypes.any { it.name == objectType.name }
            is InputObjectTypeDefinition,
            is EnumTypeDefinition,
            is ScalarTypeDefinition ->
                throw IllegalArgumentException("Fragment cannot be of type $fragmentType")
        }
    }

    // 6.4 Execute Fields https://spec.graphql.org/October2021/#ExecuteField()
    context(schema: SchemaDocument, document: ExecutableDocument)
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
    ): Either<ResolveArgumentError, Map<Name, Value>> = either {
        // TODO raise or throw instead of emptyList()?
        val argumentDefinitions = objectType.field(field.name)?.arguments ?: emptyList()
        argumentDefinitions.associate { argumentDefinition ->
            val argumentName = argumentDefinition.name
            val value =
                when (val av = field.arguments[argumentName]) {
                    is Value -> av
                    is Variable -> variableValues[av.name]
                    null -> null
                }
            val coercedResult =
                coerceValue(value, argumentDefinition.defaultValue, argumentDefinition.type)
                    .getOrElse { raise(ResolveArgumentError(argumentName, it)) }
            argumentName to coercedResult
        }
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
    context(schema: SchemaDocument, document: ExecutableDocument)
    fun completeValue(
        fieldType: Type,
        fields: List<Field>,
        result: Value,
        variableValues: Map<Name, Value>,
    ): Either<GraphQlExecutionError, Value> = either {
        if (fieldType is NonNullType) {
            val completedResult =
                completeValue(fieldType.ofType, fields, result, variableValues).bind()
            if (completedResult == NullValue) raise(UnexpectedNullError(fieldType))
            completedResult
        } else if (result == NullValue) {
            NullValue
        } else
            when (fieldType) {
                is NonNullType -> throw IllegalStateException("Unreachable")
                is ListType -> {
                    if (result !is ListValue) raise(UnexpectedSingleValue(result))
                    ListValue(
                        result.values.map { value ->
                            completeValue(fieldType.ofType, fields, value, variableValues).bind()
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

    // https://spec.graphql.org/October2021/#MergeSelectionSets()
    fun mergeSelectionSet(fields: List<Field>): SelectionSet =
        SelectionSet(
            fields
                .asIterable()
                .flatMap { it.selectionSet?.selections ?: emptyList() }
                .toNonEmptyListOrThrow()
        )

    // https://spec.graphql.org/October2021/#CoerceResult()
    fun coerceResult(fieldType: NamedType, result: Value): Value = result
}

// https://spec.graphql.org/October2021/#sec-Input-and-Output-Types
context(document: SchemaDocument)
val Type.isOutput: Boolean
    get() =
        when (this) {
            is NonNullType -> ofType.isOutput
            is ListType -> ofType.isOutput
            is NamedType -> document.type(name)?.isOutput ?: false
        }

context(document: SchemaDocument)
val Type.isInput: Boolean
    get() =
        when (this) {
            is NonNullType -> ofType.isOutput
            is ListType -> ofType.isOutput
            is NamedType -> document.type(name)?.isOutput ?: false
        }
