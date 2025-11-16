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
import kotlin.getValue

// GraphQL Language (Spec October 2021 §2) minimal AST model
// https://spec.graphql.org/October2021/#ExecutableDocument

data class ExecutableDocument(val definitions: NonEmptyList<ExecutableDefinition>) {
    val operations by lazy { definitions.filterIsInstance<OperationDefinition>() }
    val fragments by lazy { definitions.filterIsInstance<FragmentDefinition>() }

    fun operation(name: Name) = operations.find { it.name == name }

    fun fragment(name: Name) = fragments.find { it.name == name }
}

// https://spec.graphql.org/October2021/#ExecutableDefinition

sealed interface ExecutableDefinition {
    val nameOrId: Name
    val selectionSet: SelectionSet
}

// 2.3 Operations

data class OperationDefinition(
    val operationType: OperationType = OperationType.QUERY,
    override val selectionSet: SelectionSet,
    val name: Name? = null,
    val variableDefinitions: List<VariableDefinition> = emptyList(),
    val directives: List<Directive> = emptyList(),
) : ExecutableDefinition {
    override val nameOrId: Name = name ?: Name(operationType.defaultOperatonTypeName)
}

// 2.4 Selection Sets
data class SelectionSet(val selections: NonEmptyList<Selection>) {
    val fields: List<Field>
        get() = selections.filterIsInstance<Field>()
}

sealed interface Selection

// 2.5 Fields
data class Field(
    val name: Name,
    val arguments: Map<Name, Value> = emptyMap(),
    val selectionSet: SelectionSet? = null,
    val alias: Alias? = null,
    val directives: List<Directive> = emptyList(),
) : Selection

// 2.6 Arguments
typealias Arguments = List<Argument>

typealias Argument = Pair<Name, Value>

// 2.7. Field Alias
typealias Alias = Name

// 2.8 Fragments
// https://spec.graphql.org/October2021/#sec-Language.Fragments
data class FragmentSpread(val name: Name, val directives: List<Directive> = emptyList()) : Selection

data class FragmentDefinition(
    val name: Name,
    val typeCondition: NamedType,
    override val selectionSet: SelectionSet,
    val directives: List<Directive> = emptyList(),
) : ExecutableDefinition {
    init {
        require(name != Name("on"))
    }

    override val nameOrId = name
}

data class InlineFragment(
    val typeCondition: NamedType? = null,
    val selectionSet: SelectionSet,
    val directives: List<Directive> = emptyList(),
) : Selection

// 2.10. Variables

typealias VariableDefinitions = List<VariableDefinition>

data class VariableDefinition(
    val variable: Variable,
    val type: Type,
    val defaultValue: ConstValue? = null,
    val directives: List<Directive> = emptyList(),
)
