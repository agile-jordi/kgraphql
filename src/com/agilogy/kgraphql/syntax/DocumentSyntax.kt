package com.agilogy.kgraphql.syntax

import arrow.core.nonEmptyListOf
import arrow.core.toNonEmptyListOrNull
import com.agilogy.kgraphql.Alias
import com.agilogy.kgraphql.Argument
import com.agilogy.kgraphql.BooleanValue
import com.agilogy.kgraphql.Directive
import com.agilogy.kgraphql.ExecutableDefinition
import com.agilogy.kgraphql.ExecutableDocument
import com.agilogy.kgraphql.Field
import com.agilogy.kgraphql.FieldDefinition
import com.agilogy.kgraphql.FloatValue
import com.agilogy.kgraphql.FragmentDefinition
import com.agilogy.kgraphql.FragmentName
import com.agilogy.kgraphql.FragmentSpread
import com.agilogy.kgraphql.InlineFragment
import com.agilogy.kgraphql.InputValueDefinition
import com.agilogy.kgraphql.IntValue
import com.agilogy.kgraphql.ListValue
import com.agilogy.kgraphql.Name
import com.agilogy.kgraphql.NameAndVariableDefinitions
import com.agilogy.kgraphql.NamedType
import com.agilogy.kgraphql.NullValue
import com.agilogy.kgraphql.ObjectTypeDefinition
import com.agilogy.kgraphql.ObjectValue
import com.agilogy.kgraphql.OperationDefinition
import com.agilogy.kgraphql.OperationType
import com.agilogy.kgraphql.Selection
import com.agilogy.kgraphql.SelectionSet
import com.agilogy.kgraphql.StringValue
import com.agilogy.kgraphql.Type
import com.agilogy.kgraphql.TypeSystemDefinitionOrExtension
import com.agilogy.kgraphql.TypeSystemDocument
import com.agilogy.kgraphql.Value
import com.agilogy.kgraphql.Variable
import com.agilogy.kgraphql.VariableDefinition
import kotlin.jvm.JvmName

data class TypedOperationDefinitionBuilder(
    val operationType: OperationType = OperationType.QUERY,
    val name: Name? = null,
    val variableDefinitions: List<VariableDefinition> = emptyList(),
    val directives: List<Directive> = emptyList(),
) {
    fun directives(vararg directives: Directive) = copy(directives = this.directives + directives)

    operator fun invoke(selectionH: Selection, vararg selectionT: Selection) =
        OperationDefinition(
            operationType,
            SelectionSet(nonEmptyListOf(selectionH, *selectionT)),
            name,
            variableDefinitions,
            directives,
        )
}

val query = TypedOperationDefinitionBuilder(OperationType.QUERY)
val mutation = TypedOperationDefinitionBuilder(OperationType.MUTATION)
val subscription = TypedOperationDefinitionBuilder(OperationType.SUBSCRIPTION)

fun query(name: String) = query(NameAndVariableDefinitions(Name(name)))

fun query(vararg variableDefinitions: VariableDefinition) =
    query(NameAndVariableDefinitions(variableDefinitions = variableDefinitions.toList()))

fun query(config: NameAndVariableDefinitions) =
    TypedOperationDefinitionBuilder(OperationType.QUERY, config.name, config.variableDefinitions)

fun mutation(name: String) = mutation(NameAndVariableDefinitions(Name(name)))

fun mutation(vararg variableDefinitions: VariableDefinition) =
    mutation(NameAndVariableDefinitions(variableDefinitions = variableDefinitions.toList()))

fun mutation(config: NameAndVariableDefinitions) =
    TypedOperationDefinitionBuilder(OperationType.MUTATION, config.name, config.variableDefinitions)

fun subscription(name: String) = subscription(NameAndVariableDefinitions(Name(name)))

fun subscription(vararg variableDefinitions: VariableDefinition) =
    subscription(NameAndVariableDefinitions(variableDefinitions = variableDefinitions.toList()))

fun subscription(config: NameAndVariableDefinitions) =
    TypedOperationDefinitionBuilder(
        OperationType.SUBSCRIPTION,
        config.name,
        config.variableDefinitions,
    )

// Field

@JvmName("fieldArguments")
operator fun Field.invoke(vararg arguments: Argument): Field {
    require(this.arguments.isEmpty()) { "Field already has arguments" }
    return this.copy(arguments = arguments.toMap())
}

@JvmName("fieldStringArguments")
operator fun Field.invoke(vararg arguments: Pair<String, Value>): Field {
    return invoke(*arguments.map { (k, v) -> Name(k) to v }.toTypedArray())
}

operator fun Field.invoke(vararg selectionSet: Selection): Field {
    require(this.selectionSet == null) { "Field already has a selection set" }
    return copy(
        selectionSet = selectionSet.asIterable().toNonEmptyListOrNull()?.let { SelectionSet(it) }
    )
}

fun Field.withAlias(alias: String): Field {
    require(this.alias == null) { "Field already has an alias" }
    return this.copy(alias = Alias(alias))
}

operator fun String.invoke(vararg arguments: Pair<String, Value>): Field = field(*arguments)

operator fun String.invoke(vararg selectionSet: Selection) = field(*selectionSet)

val String.field
    get() = Field(Name(this))

operator fun String.invoke(
    variableDefinitionsH: VariableDefinition,
    vararg variableDefinitions: VariableDefinition,
) = NameAndVariableDefinitions(Name(this), listOf(variableDefinitionsH, *variableDefinitions))

val String.fragmentSpread
    get() = FragmentSpread(Name(this))

data class FragmentDefinitionBuilder(
    val name: FragmentName,
    val typeCondition: NamedType,
    val directives: List<Directive>,
) {

    operator fun invoke(
        selectionHead: Selection,
        vararg selectionTail: Selection,
    ): FragmentDefinition =
        FragmentDefinition(
            name,
            typeCondition,
            SelectionSet(nonEmptyListOf(selectionHead, *selectionTail)),
            directives,
        )
}

fun String.on(on: String, vararg directives: Directive) =
    FragmentDefinitionBuilder(Name(this), NamedType(Name(on)), directives.toList())

@Suppress("ClassName")
object spread {
    fun on(on: String, vararg directives: Directive) =
        InlineFragmentBuilder(NamedType(Name(on)), directives.toList())

    operator fun invoke(vararg directives: Directive) =
        InlineFragmentBuilder(null, directives.toList())
}

class InlineFragmentBuilder(val typeCondition: NamedType?, val directives: List<Directive>) {
    operator fun invoke(selectionHead: Selection, vararg selectionTail: Selection): InlineFragment =
        InlineFragment(
            typeCondition,
            selectionSet = SelectionSet(nonEmptyListOf(selectionHead, *selectionTail)),
            directives,
        )
}

// Value

val Long.value
    get() = IntValue(this)

val Int.value
    get() = IntValue(this.toLong())

operator fun IntValue.unaryMinus() = IntValue(-this.value)

val Double.value
    get() = FloatValue(this)

operator fun FloatValue.unaryMinus() = FloatValue(-this.value)

val String.value
    get() = StringValue(this)

val Boolean.value
    get() = BooleanValue(this)

@Suppress("UnusedReceiverParameter")
val Nothing?.value
    get() = NullValue

val List<Value>.value
    @JvmName("valueListValue") get() = ListValue(this)

val List<String>.value
    @JvmName("stringListValue") get() = ListValue(this.map { it.value })

fun objectValue(vararg fields: Pair<String, Value>) =
    ObjectValue(linkedMapOf(*fields.map { (n, v) -> Name(n) to v }.toTypedArray()))

val String.variable
    get() = Variable(Name(this))

fun String.variable(t: Type, defaultValue: Value? = null) =
    VariableDefinition(Variable(Name(this)), t, defaultValue)

val String.type
    get() = NamedType(Name(this))

val String.directive
    get() = Directive(Name(this))

fun String.directive(vararg arguments: Pair<String, Value>) =
    Directive(Name(this), arguments.associate { (k, v) -> Name(k) to v })

fun String.fieldDefinition(type: Type, description: String? = null): FieldDefinition =
    FieldDefinition(Name(this), type, description = description)

operator fun FieldDefinition.invoke(
    vararg inputValueDefinition: InputValueDefinition
): FieldDefinition {
    require(arguments.isEmpty()) { "Field already has arguments" }
    return copy(arguments = inputValueDefinition.toList())
}

fun FieldDefinition.directives(vararg directives: Directive): FieldDefinition {
    require(this.directives.isEmpty()) { "Field already has directives" }
    return copy(directives = directives.toList())
}

fun String.argument(type: Type, default: Value? = null, description: String? = null) =
    InputValueDefinition(Name(this), type, default, description = description)

infix fun InputValueDefinition.default(value: Value): InputValueDefinition {
    require(this.defaultValue == null) { "Input value already has a default value" }
    return copy(defaultValue = value)
}

data class TypeBuilder(
    val namedType: NamedType,
    val description: String? = null,
    val directves: List<Directive> = emptyList(),
    val implements: List<NamedType> = emptyList(),
) {
    fun implements(vararg interfaces: NamedType): TypeBuilder {
        require(implements.isEmpty()) { "Type already implements interfaces" }
        return copy(implements = interfaces.toList())
    }
}

fun String.type(description: String?) = TypeBuilder(NamedType(Name(this)), description)

fun NamedType.directives(vararg directives: Directive) =
    TypeBuilder(this, directves = directives.toList())

operator fun TypeBuilder.invoke(fieldsH: FieldDefinition, vararg fieldsT: FieldDefinition) =
    ObjectTypeDefinition(
        namedType.name,
        implements,
        nonEmptyListOf(fieldsH, *fieldsT),
        directves,
        description,
    )

fun executableDocumentOf(
    operationsH: ExecutableDefinition,
    vararg operationsT: ExecutableDefinition,
) = ExecutableDocument(nonEmptyListOf(operationsH, *operationsT))

fun typeSystemDocumentOf(
    operationsH: TypeSystemDefinitionOrExtension,
    vararg operationsT: TypeSystemDefinitionOrExtension,
) = TypeSystemDocument(nonEmptyListOf(operationsH, *operationsT))
