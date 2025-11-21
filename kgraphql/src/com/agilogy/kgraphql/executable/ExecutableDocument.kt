package com.agilogy.kgraphql.executable

import arrow.core.NonEmptyList
import com.agilogy.kgraphql.common.ConstValue
import com.agilogy.kgraphql.common.Directive
import com.agilogy.kgraphql.common.Name
import com.agilogy.kgraphql.common.NamedType
import com.agilogy.kgraphql.common.OperationType
import com.agilogy.kgraphql.common.Type
import com.agilogy.kgraphql.common.Value
import com.agilogy.kgraphql.common.Variable
import com.agilogy.kgraphql.schema.SchemaDocument
import kotlin.getValue

// GraphQL Language (Spec October 2021 §2) minimal AST model
// https://spec.graphql.org/October2021/#ExecutableDocument

data class ExecutableDocument(
    val schemaDocument: SchemaDocument,
    val definitions: NonEmptyList<ExecutableDefinition>,
) {
    val operations
        get() = definitions.filterIsInstance<OperationDefinition>()

    val fragments
        get() = definitions.filterIsInstance<FragmentDefinition>()

    private val operationsByName by lazy { operations.associateBy { it.name } }
    private val fragmentsByName by lazy { fragments.associateBy { it.name } }

    fun operation(name: Name) = operationsByName[name]

    fun fragment(name: Name) = fragmentsByName[name]

    fun <A> use(
        f:
            context(ExecutableDocumentContext)
            () -> A
    ): A = context(ExecutableDocumentContext(this, schemaDocument)) { f() }
}

// https://spec.graphql.org/October2021/#ExecutableDefinition
sealed interface HasSelectionSet {
    val selectionSet: SelectionSet?
}

sealed interface HasDirectives {
    val directives: List<Directive>
}

sealed interface ExecutableDefinition : HasSelectionSet {
    val nameOrId: Name
    override val selectionSet: SelectionSet
}

// 2.3 Operations

data class OperationDefinition(
    val operationType: OperationType = OperationType.QUERY,
    override val selectionSet: SelectionSet,
    val name: Name? = null,
    val variableDefinitions: List<VariableDefinition> = emptyList(),
    override val directives: List<Directive> = emptyList(),
) : ExecutableDefinition, HasDirectives {
    override val nameOrId: Name = name ?: operationType.defaultOperationTypeName
}

// 2.4 Selection Sets
data class SelectionSet(val selections: NonEmptyList<Selection>) {
    val fields: List<Field>
        get() = selections.filterIsInstance<Field>()
}

sealed interface Selection : HasDirectives

// 2.5 Fields
data class Field(
    val name: Name,
    val arguments: Map<Name, Value> = emptyMap(),
    override val selectionSet: SelectionSet? = null,
    val alias: Alias? = null,
    override val directives: List<Directive> = emptyList(),
) : Selection, HasSelectionSet

// 2.6 Arguments
typealias Arguments = List<Argument>

typealias Argument = Pair<Name, Value>

// 2.7. Field Alias
typealias Alias = Name

// 2.8 Fragments
// https://spec.graphql.org/October2021/#sec-Language.Fragments
data class FragmentSpread(val name: Name, override val directives: List<Directive> = emptyList()) :
    Selection

data class FragmentDefinition(
    val name: Name,
    val typeCondition: NamedType,
    override val selectionSet: SelectionSet,
    override val directives: List<Directive> = emptyList(),
) : ExecutableDefinition, HasDirectives {
    init {
        require(name != Name("on"))
    }

    override val nameOrId = name
}

data class InlineFragment(
    val typeCondition: NamedType? = null,
    override val selectionSet: SelectionSet,
    override val directives: List<Directive> = emptyList(),
) : Selection, HasSelectionSet

// 2.10. Variables

typealias VariableDefinitions = List<VariableDefinition>

data class VariableDefinition(
    val variable: Variable,
    val type: Type,
    val defaultValue: ConstValue? = null,
    override val directives: List<Directive> = emptyList(),
) : HasDirectives
