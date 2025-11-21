package com.agilogy.kgraphql.executable

import arrow.core.nonEmptyListOf
import arrow.core.toNonEmptyListOrNull
import com.agilogy.kgraphql.common.ConstValue
import com.agilogy.kgraphql.common.Directive
import com.agilogy.kgraphql.common.DirectiveSyntax
import com.agilogy.kgraphql.common.Name
import com.agilogy.kgraphql.common.NamedType
import com.agilogy.kgraphql.common.OperationType
import com.agilogy.kgraphql.common.Type
import com.agilogy.kgraphql.common.TypeSyntax
import com.agilogy.kgraphql.common.Value
import com.agilogy.kgraphql.common.ValueSyntax
import com.agilogy.kgraphql.common.Variable
import com.agilogy.kgraphql.schema.SchemaDocument
import kotlin.jvm.JvmName

class ExecutableDocumentSyntax private constructor() : DirectiveSyntax, ValueSyntax, TypeSyntax {

    data class TypedOperationDefinitionBuilder(
        val operationType: OperationType = OperationType.QUERY,
        val name: Name? = null,
        val variableDefinitions: List<VariableDefinition> = emptyList(),
        val directives: List<Directive> = emptyList(),
    ) {
        fun directives(vararg directives: Directive): TypedOperationDefinitionBuilder =
            copy(directives = this.directives + directives)

        operator fun invoke(
            selectionH: Selection,
            vararg selectionT: Selection,
        ): OperationDefinition =
            OperationDefinition(
                operationType,
                SelectionSet(nonEmptyListOf(selectionH, *selectionT)),
                name,
                variableDefinitions,
                directives,
            )
    }

    data class NameAndVariableDefinitions(
        val name: Name? = null,
        val variableDefinitions: VariableDefinitions = emptyList(),
    )

    val query = TypedOperationDefinitionBuilder(OperationType.QUERY)
    val mutation = TypedOperationDefinitionBuilder(OperationType.MUTATION)
    val subscription = TypedOperationDefinitionBuilder(OperationType.SUBSCRIPTION)

    fun query(name: String): TypedOperationDefinitionBuilder =
        query(NameAndVariableDefinitions(Name(name)))

    fun query(vararg variableDefinitions: VariableDefinition): TypedOperationDefinitionBuilder =
        query(NameAndVariableDefinitions(variableDefinitions = variableDefinitions.toList()))

    fun query(config: NameAndVariableDefinitions): TypedOperationDefinitionBuilder =
        TypedOperationDefinitionBuilder(
            OperationType.QUERY,
            config.name,
            config.variableDefinitions,
        )

    fun mutation(name: String): TypedOperationDefinitionBuilder =
        mutation(NameAndVariableDefinitions(Name(name)))

    fun mutation(vararg variableDefinitions: VariableDefinition): TypedOperationDefinitionBuilder =
        mutation(NameAndVariableDefinitions(variableDefinitions = variableDefinitions.toList()))

    fun mutation(config: NameAndVariableDefinitions): TypedOperationDefinitionBuilder =
        TypedOperationDefinitionBuilder(
            OperationType.MUTATION,
            config.name,
            config.variableDefinitions,
        )

    fun subscription(name: String): TypedOperationDefinitionBuilder =
        subscription(NameAndVariableDefinitions(Name(name)))

    fun subscription(
        vararg variableDefinitions: VariableDefinition
    ): TypedOperationDefinitionBuilder =
        subscription(NameAndVariableDefinitions(variableDefinitions = variableDefinitions.toList()))

    fun subscription(config: NameAndVariableDefinitions): TypedOperationDefinitionBuilder =
        TypedOperationDefinitionBuilder(
            OperationType.SUBSCRIPTION,
            config.name,
            config.variableDefinitions,
        )

    // Field

    @JvmName("fieldWithArguments")
    operator fun Field.invoke(vararg arguments: Argument): Field {
        require(this.arguments.isEmpty()) { "Field already has arguments" }
        return this.copy(arguments = arguments.toMap())
    }

    @JvmName("fieldWithPairs")
    operator fun Field.invoke(vararg arguments: Pair<String, Value>): Field {
        return invoke(*arguments.map { (k, v) -> Name(k) to v }.toTypedArray())
    }

    operator fun Field.invoke(vararg selectionSet: Selection): Field {
        require(this.selectionSet == null) { "Field already has a selection set" }
        return copy(
            selectionSet =
                selectionSet.asIterable().toNonEmptyListOrNull()?.let { SelectionSet(it) }
        )
    }

    fun Field.withAlias(alias: String): Field {
        require(this.alias == null) { "Field already has an alias" }
        return this.copy(alias = Alias(alias))
    }

    operator fun String.invoke(vararg arguments: Pair<String, Value>): Field = field(*arguments)

    operator fun String.invoke(vararg selectionSet: Selection): Field = field(*selectionSet)

    val String.field: Field
        get() = Field(Name(this))

    operator fun String.invoke(
        variableDefinitionsH: VariableDefinition,
        vararg variableDefinitions: VariableDefinition,
    ): NameAndVariableDefinitions =
        NameAndVariableDefinitions(Name(this), listOf(variableDefinitionsH, *variableDefinitions))

    val String.fragmentSpread
        get() = FragmentSpread(Name(this))

    data class FragmentDefinitionBuilder(
        val name: Name,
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

    fun String.on(on: String, vararg directives: Directive): FragmentDefinitionBuilder =
        FragmentDefinitionBuilder(Name(this), NamedType(Name(on)), directives.toList())

    @Suppress("ClassName")
    object Spread {
        fun on(on: String, vararg directives: Directive): InlineFragmentBuilder =
            InlineFragmentBuilder(NamedType(Name(on)), directives.toList())

        operator fun invoke(vararg directives: Directive): InlineFragmentBuilder =
            InlineFragmentBuilder(null, directives.toList())
    }

    val spread = Spread

    class InlineFragmentBuilder(val typeCondition: NamedType?, val directives: List<Directive>) {
        operator fun invoke(
            selectionHead: Selection,
            vararg selectionTail: Selection,
        ): InlineFragment =
            InlineFragment(
                typeCondition,
                selectionSet = SelectionSet(nonEmptyListOf(selectionHead, *selectionTail)),
                directives,
            )
    }

    fun String.variable(type: Type, defaultValue: ConstValue? = null) =
        VariableDefinition(Variable(Name(this)), type, defaultValue)

    fun executableDocumentOf(
        schemaDocument: SchemaDocument,
        head: ExecutableDefinition,
        vararg tail: ExecutableDefinition,
    ) = ExecutableDocument(schemaDocument, nonEmptyListOf(head, *tail))

    companion object {

        fun <A> graphQl(block: ExecutableDocumentSyntax.() -> A): A =
            with(ExecutableDocumentSyntax()) { block() }
    }
}
