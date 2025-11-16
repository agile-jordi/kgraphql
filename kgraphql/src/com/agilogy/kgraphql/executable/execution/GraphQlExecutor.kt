package com.agilogy.kgraphql.executable.execution

import arrow.core.Either
import arrow.core.EitherNel
import arrow.core.NonEmptyList
import arrow.core.getOrElse
import arrow.core.raise.accumulate
import arrow.core.raise.either
import arrow.core.raise.ensure
import arrow.core.tail
import arrow.core.toNonEmptyListOrNull
import arrow.core.toNonEmptyListOrThrow
import com.agilogy.arrow.utils.accumulateError
import com.agilogy.arrow.utils.toLinkedMap
import com.agilogy.kgraphql.common.ConstListValue
import com.agilogy.kgraphql.common.ConstObjectValue
import com.agilogy.kgraphql.common.ConstValue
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
import com.agilogy.kgraphql.executable.validation.validate
import com.agilogy.kgraphql.schema.EnumTypeDefinition
import com.agilogy.kgraphql.schema.InputObjectTypeDefinition
import com.agilogy.kgraphql.schema.InterfaceTypeDefinition
import com.agilogy.kgraphql.schema.ObjectTypeDefinition
import com.agilogy.kgraphql.schema.PrimitiveTypeDefinition
import com.agilogy.kgraphql.schema.ResolvedType
import com.agilogy.kgraphql.schema.ScalarTypeDefinition
import com.agilogy.kgraphql.schema.SchemaDocument
import com.agilogy.kgraphql.schema.UnionTypeDefinition
import com.agilogy.kgraphql.schema.definition
import com.agilogy.kgraphql.schema.resolved

object GraphQlExecutor {

    // 6.1 Executing Requests https://spec.graphql.org/October2021/#ExecuteRequest()
    context(schema: SchemaDocument)
    fun executeRequest(
        document: ExecutableDocument,
        operationName: Name? = null,
        variableValues: ConstObjectValue = ConstObjectValue(LinkedHashMap()),
        initialValue: ConstObjectValue,
    ): EitherNel<GraphQlExecutionError, ConstObjectValue> = either {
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

    /**
     * Get the operation to execute given the executable document and operation name.
     *
     * To execute a request, the executor must have a parsed Document and a selected operation name
     * to run if the document defines multiple operations, otherwise the document is expected to
     * only contain a single operation.
     *
     * See [6.1 Executing Requests](https://spec.graphql.org/October2021/#sec-Executing-Requests)
     */
    private fun getOperation(
        document: ExecutableDocument,
        operationName: Name?,
    ): Either<GetOperationError, OperationDefinition> = either {
        if (operationName == null) {
            document.operations.singleOrNull() ?: raise(GetOperationError.NotASingleOperation)
        } else {
            document.operation(operationName)
                ?: raise(GetOperationError.OperationNameNotFound(operationName))
        }
    }

    /**
     * Coerce the value of any variables defined by the operation to execute
     *
     * See
     * [6.1.2 Coercing Variable Values](https://spec.graphql.org/October2021/#CoerceVariableValues())
     */
    context(schema: SchemaDocument)
    fun coerceVariableValues(
        operation: OperationDefinition,
        variableValues: ConstObjectValue,
    ): EitherNel<CoerceVariableError, VariableValues> = either {
        accumulate {
            val res =
                operation.variableDefinitions
                    .mapOrAccumulate { variableDefinition ->
                        val variableName = variableDefinition.variable.name
                        // Already validated by validate()?
                        require(variableDefinition.type.isInput) {
                            "Expected variable $variableName to be of an input type but it is of type ${variableDefinition.type}"
                        }

                        val providedValue = variableValues[variableName]
                        variableDefinition.variable.name to
                            coerceValue(
                                    providedValue,
                                    variableDefinition.defaultValue,
                                    variableDefinition.type,
                                )
                                .getOrElse {
                                    raise(
                                        CoerceVariableError(variableDefinition, providedValue, it)
                                    )
                                }
                    }
                    .toLinkedMap()
            VariableValues(res)
        }
    }

    /**
     * Coerce the value of a variable given its provided and default values.
     *
     * See
     * [6.1.2 Coercing Variable Values](https://spec.graphql.org/October2021/#CoerceVariableValues())
     */
    private fun coerceValue(
        providedValue: ConstValue?,
        defaultValue: ConstValue?,
        type: Type,
    ): Either<CoerceValueError, ConstValue> = either {
        val result = providedValue ?: defaultValue ?: NullValue
        // If the variable is non-nullable, it has no default value and no value was provided, raise
        // an error
        if (type is NonNullType && providedValue == null && defaultValue == null)
            raise(MissingValueError)
        // If the variable is non-nullable and null was provided, raise an error
        if (type is NonNullType && result == NullValue) raise(UnexpectedNullValueError)
        if (providedValue == null || result == NullValue) result else type.coerce(providedValue)
    }

    // Part of https://spec.graphql.org/October2021/#sec-Coercing-Variable-Values
    // TODO: coerce value according to the input coercion rules of variableType
    fun Type.coerce(value: ConstValue): ConstValue = value

    // 6.2.1 Query https://spec.graphql.org/October2021/#ExecuteQuery()
    context(schema: SchemaDocument, document: ExecutableDocument)
    fun executeQuery(
        operation: OperationDefinition,
        variableValues: VariableValues,
        initialValue: ConstObjectValue,
    ): Either<GraphQlExecutionError, ConstObjectValue> = either {
        val queryType: ObjectTypeDefinition =
            schema.schemaDefinition.queryType.definition as ObjectTypeDefinition
        TypedObjectValue(queryType, initialValue)
            .executeSelectionSet(operation.selectionSet, variableValues)
            .bind()
    }

    // 6.3 Executing Selection Sets https://spec.graphql.org/October2021/#ExecuteSelectionSet()
    context(schema: SchemaDocument, document: ExecutableDocument)
    fun TypedObjectValue.executeSelectionSet(
        selectionSet: SelectionSet,
        variableValues: VariableValues,
    ): Either<GraphQlExecutionError, ConstObjectValue> = either {
        val groupedFieldSet = collectFields(definition, selectionSet, variableValues)
        val resultMap = LinkedHashMap<Name, ConstValue>()
        groupedFieldSet.forEach { (responseKey, fields) ->
            val field = fields.first()
            val typedField = TypedField(definition.field(field.name)!!, field)
            val responseValue = executeField(typedField, fields.tail(), variableValues).bind()
            resultMap[responseKey] = responseValue
        }
        ConstObjectValue(resultMap)
    }

    // 6.3.2 Field Collection https://spec.graphql.org/October2021/#CollectFields()
    context(schema: SchemaDocument, document: ExecutableDocument)
    fun collectFields(
        objectType: ObjectTypeDefinition,
        selectionSet: SelectionSet,
        variableValues: VariableValues,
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
                it.definition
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
    fun TypedObjectValue.executeField(
        field: TypedField,
        otherFields: List<Field>,
        variableValues: VariableValues,
    ): Either<GraphQlExecutionError, ConstValue> = either {
        val argumentValues = coerceArgumentValues(field.value, variableValues).bind()
        val resolvedValue = resolveFieldValue(field.name, argumentValues)
        resolvedValue
            .completeValue(
                field.definition.type.resolved,
                NonEmptyList(field.value, otherFields),
                variableValues,
            )
            .bind()
    }

    // 6.4.1 Coercing Field Arguments https://spec.graphql.org/October2021/#CoerceArgumentValues()
    fun TypedObjectValue.coerceArgumentValues(
        field: Field,
        variableValues: VariableValues,
    ): Either<CoerceArgumentError, Map<Name, Value>> = either {
        // TODO raise or throw instead of emptyList()?
        val argumentDefinitions = definition.field(field.name)?.arguments ?: emptyList()
        argumentDefinitions.associate { argumentDefinition ->
            val argumentName = argumentDefinition.name
            val providedValue = field.arguments[argumentName]?.coerce(variableValues)
            argumentName to
                coerceValue(providedValue, argumentDefinition.defaultValue, argumentDefinition.type)
                    .getOrElse { raise(CoerceArgumentError(argumentDefinition, providedValue, it)) }
        }
    }

    fun Value.coerce(variableValues: VariableValues): ConstValue =
        when (this) {
            is ConstValue -> this
            is ListValue -> ConstListValue(values.map { it.coerce(variableValues) })
            is ObjectValue ->
                ConstObjectValue(
                    fields.mapValues { (_, v) -> v.coerce(variableValues) } as LinkedHashMap
                )
            is Variable -> variableValues[name]!!
        }

    // 6.4.2 Value Resolution https://spec.graphql.org/October2021/#ResolveFieldValue()
    fun TypedObjectValue.resolveFieldValue(
        fieldName: Name,
        argumentValues: Map<Name, Value>,
    ): ConstValue {
        // TODO: Get the resolver, use arguments
        val result = value.fields[fieldName]
        return result ?: NullValue
    }

    // 6.4.3 Value Completion https://spec.graphql.org/October2021/#CompleteValue()
    context(schema: SchemaDocument, document: ExecutableDocument)
    fun ConstValue.completeValue(
        fieldType: ResolvedType,
        fields: List<Field>,
        variableValues: VariableValues,
    ): Either<GraphQlExecutionError, ConstValue> = either {
        if (fieldType !is ResolvedType.NonNull && this@completeValue == NullValue) NullValue
        else
            when (fieldType) {
                is ResolvedType.NonNull -> {
                    val completedResult =
                        completeValue(fieldType.ofType, fields, variableValues).bind()
                    if (completedResult == NullValue) raise(UnexpectedNullError(fieldType))
                    completedResult
                }
                is ResolvedType.List -> {
                    ensure(this@completeValue is ConstListValue) {
                        UnexpectedSingleValue(this@completeValue)
                    }
                    ConstListValue(
                        values.map { value ->
                            value.completeValue(fieldType.ofType, fields, variableValues).bind()
                        }
                    )
                }
                is PrimitiveTypeDefinition -> coerceResult(fieldType)
                is ObjectTypeDefinition ->
                    TypedObjectValue(fieldType, this@completeValue as ConstObjectValue)
                        .executeSelectionSet(fields.mergeSelectionSet(), variableValues)
                        .bind()
                is InterfaceTypeDefinition -> TODO()
                is UnionTypeDefinition -> TODO()
                is InputObjectTypeDefinition -> TODO()
            }
    }

    // https://spec.graphql.org/October2021/#MergeSelectionSets()
    fun List<Field>.mergeSelectionSet(): SelectionSet =
        SelectionSet(
            asIterable()
                .flatMap { it.selectionSet?.selections ?: emptyList() }
                .toNonEmptyListOrThrow()
        )

    // https://spec.graphql.org/October2021/#CoerceResult()
    fun ConstValue.coerceResult(fieldType: ResolvedType): ConstValue = this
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
