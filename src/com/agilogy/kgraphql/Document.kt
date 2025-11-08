package com.agilogy.kgraphql

import arrow.core.NonEmptyList
import kotlin.jvm.JvmInline

// GraphQL Language (Spec October 2021 §2) minimal AST model
// https://spec.graphql.org/October2021/

// 2.2 Document

abstract class Document {
    abstract val definitions: NonEmptyList<Definition>
}

sealed interface Definition

data class ExecutableDocument(override val definitions: NonEmptyList<ExecutableDefinition>) :
    Document() {
    val operations by lazy { definitions.filterIsInstance<OperationDefinition>() }
    val fragments by lazy { definitions.filterIsInstance<FragmentDefinition>() }

    fun operation(name: Name) = operations.find { it.name == name }

    fun fragment(name: Name) = fragments.find { it.name == name }
}

sealed interface ExecutableDefinition : Definition

// 2.3 Operations
data class NameAndVariableDefinitions(
    val name: Name? = null,
    val variableDefinitions: VariableDefinitions = emptyList(),
)

data class OperationDefinition(
    val operationType: OperationType = OperationType.QUERY,
    val selectionSet: SelectionSet,
    val name: Name? = null,
    val variableDefinitions: List<VariableDefinition> = emptyList(),
    val directives: List<Directive> = emptyList(),
) : ExecutableDefinition

@JvmInline value class Name(val value: String)

enum class OperationType(val label: String) {
    QUERY("query"),
    MUTATION("mutation"),
    SUBSCRIPTION("subscription"),
}

// 2.4 Selection Sets
data class SelectionSet(val selections: NonEmptyList<Selection>)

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

data class FragmentSpread(val name: Name, val directives: List<Directive> = emptyList()) : Selection

typealias FragmentName = Name

data class FragmentDefinition(
    val name: FragmentName,
    val typeCondition: NamedType,
    val directives: List<Directive> = emptyList(),
    val selectionSet: SelectionSet,
) : ExecutableDefinition {
    init {
        require(name != Name("on"))
    }
}

data class InlineFragment(
    val typeCondition: NamedType? = null,
    val directives: List<Directive> = emptyList(),
    val selectionSet: SelectionSet,
) : Selection

// 2.9 Input Values - Arguments and Values
sealed interface Value

data class IntValue(val value: Long) : Value

data class FloatValue(val value: Double) : Value

data class StringValue(val value: String) : Value

data class BooleanValue(val value: Boolean) : Value

data object NullValue : Value

data class EnumValue(val name: Name) : Value

data class ListValue(val values: List<Value>) : Value

data class ObjectValue(val fields: LinkedHashMap<Name, Value>) : Value

typealias ObjectField = Pair<Name, Value>

// 2.10. Variables

data class Variable(val name: Name) : Value

typealias VariableDefinitions = List<VariableDefinition>

data class VariableDefinition(
    val variable: Variable,
    val type: Type,
    val defaultValue: Value? = null,
    val directives: List<Directive> = emptyList(),
)

// 2.11 Type References

sealed interface Type {

    // https://spec.graphql.org/October2021/#sec-Input-and-Output-Types
    context(document: TypeSystemDocument)
    val isOutput: Boolean
        get() =
            when (this) {
                is NonNullType -> ofType.isOutput
                is ListType -> ofType.isOutput
                is NamedType -> document.type(name)?.isOutput ?: false
            }

    context(document: TypeSystemDocument)
    val isInput: Boolean
        get() =
            when (this) {
                is NonNullType -> ofType.isOutput
                is ListType -> ofType.isOutput
                is NamedType -> document.type(name)?.isOutput ?: false
            }
}

sealed interface NullableType : Type

data class NamedType(val name: Name) : NullableType

data class ListType(val ofType: Type) : NullableType

data class NonNullType(val ofType: NullableType) : Type

// 2.12 Directives

typealias Directives = List<Directive>

data class Directive(val name: Name, val arguments: Map<Name, Value> = emptyMap())

// 3. Type System

data class TypeSystemDocument(
    override val definitions: NonEmptyList<TypeSystemDefinitionOrExtension>
) : Document() {
    val types: List<TypeDefinition> by lazy { definitions.filterIsInstance<TypeDefinition>() }

    // TODO: Add introspection built-in types
    val allTypes: List<TypeDefinition> by lazy { types + ScalarTypeDefinition.builtInScalars }

    val directives by lazy { definitions.filterIsInstance<DirectiveDefinition>() }

    val schemaDefinition: SchemaDefinition by lazy {
        schemaDefinitions.firstOrNull()
            ?: throw IllegalArgumentException(
                "No schema definition found and no default root operation types"
            )
    }

    fun type(name: Name): TypeDefinition? = allTypes.find { it.name == name }
}

internal val TypeSystemDocument.schemaDefinitions: List<SchemaDefinition>
    get() =
        definitions.filterIsInstance<SchemaDefinition>().ifEmpty {
            listOfNotNull(defaultRootOperationTypesSchema())
        }

internal fun TypeSystemDocument.defaultRootOperationTypesSchema(): SchemaDefinition? = run {
    val query =
        types
            .find { it is ObjectTypeDefinition && it.name.value == "Query" }
            ?.let { RootOperationTypeDefinition(OperationType.QUERY, NamedType(it.name)) }
    val mutation =
        types
            .find { it is ObjectTypeDefinition && it.name.value == "Mutation" }
            ?.let { RootOperationTypeDefinition(OperationType.MUTATION, NamedType(it.name)) }
    val subscription =
        types
            .find { it is ObjectTypeDefinition && it.name.value == "Subscription" }
            ?.let { RootOperationTypeDefinition(OperationType.SUBSCRIPTION, NamedType(it.name)) }
    // https://spec.graphql.org/October2021/#sec-Root-Operation-Types
    // The query root operation type must be provided.
    query?.let {
        SchemaDefinition(
            rootOperationTypeDefinitions = listOfNotNull(query, mutation, subscription)
        )
    }
}

sealed interface TypeSystemDefinition : TypeSystemDefinitionOrExtension

// 3.1 Type System Extensions

data class TypeSystemExtensionDocument(
    val typeSystemDefinitionsOrExtensions: List<TypeSystemDefinitionOrExtension>
)

sealed interface TypeSystemDefinitionOrExtension : Definition

sealed interface TypeSystemExtension : TypeSystemDefinitionOrExtension

// 3.2. Descriptions

@JvmInline value class Description(val value: String)

// 3.3. Schema

data class SchemaDefinition(
    val description: String? = null,
    val directives: Directives = emptyList(),
    val rootOperationTypeDefinitions: List<RootOperationTypeDefinition> = emptyList(),
) : TypeSystemDefinition {
    val queryType: NamedType =
        rootOperationTypeDefinitions.find { it.operation == OperationType.QUERY }?.type
            ?: throw IllegalArgumentException("Missing query root operation definition")
    val mutationType: NamedType? =
        rootOperationTypeDefinitions.find { it.operation == OperationType.QUERY }?.type
    val subscriptionType: NamedType? =
        rootOperationTypeDefinitions.find { it.operation == OperationType.QUERY }?.type
}

data class RootOperationTypeDefinition(val operation: OperationType, val type: NamedType)

// 3.3.2 Schema extension

data class SchemaExtension(
    val directives: List<Directive>? = null,
    val rootOperationTypeDefinitions: List<RootOperationTypeDefinition>? = null,
) : TypeSystemExtension

// 3.4. Types

sealed interface TypeDefinition : TypeSystemDefinition {
    val name: Name
    val description: String?
    val directives: List<Directive>

    val isInput: Boolean
        get() =
            when (this) {
                is ScalarTypeDefinition,
                is EnumTypeDefinition,
                is InputObjectTypeDefinition -> true
                is InterfaceTypeDefinition,
                is ObjectTypeDefinition,
                is UnionTypeDefinition -> true
            }

    val isOutput: Boolean
        get() =
            when (this) {
                is InputObjectTypeDefinition -> false
                is EnumTypeDefinition,
                is InterfaceTypeDefinition,
                is ObjectTypeDefinition,
                is ScalarTypeDefinition,
                is UnionTypeDefinition -> true
            }
}

// 3.4.3 Type extensions

sealed interface TypeExtension : TypeSystemExtension

// 3.5. Scalars

sealed interface PrimitiveTypeDefinition : TypeDefinition

data class ScalarTypeDefinition(
    override val description: String? = null,
    override val name: Name,
    override val directives: Directives = emptyList(),
) : PrimitiveTypeDefinition {
    companion object {
        val Int = ScalarTypeDefinition(name = Name("Int"))
        val Float = ScalarTypeDefinition(name = Name("Float"))
        val String = ScalarTypeDefinition(name = Name("String"))
        val Boolean = ScalarTypeDefinition(name = Name("Boolean"))
        val ID = ScalarTypeDefinition(name = Name("ID"))
        val builtInScalars = setOf(Int, Float, String, Boolean, ID)
    }
}

// 3.5.6 Scalar Extensions

data class ScalarTypeExtension(val name: Name, val directives: List<Directive> = emptyList()) :
    TypeExtension

// 3.6 Objects
data class ObjectTypeDefinition(
    override val description: String? = null,
    override val name: Name,
    val implementsInterfaces: List<NamedType> = emptyList(),
    override val directives: List<Directive> = emptyList(),
    val fields: NonEmptyList<FieldDefinition>,
) : TypeDefinition {

    fun field(name: Name): FieldDefinition? = fields.find { it.name == name }
}

data class FieldDefinition(
    val description: String? = null,
    val name: Name,
    val arguments: List<InputValueDefinition> = emptyList(),
    val type: Type,
    val directives: List<Directive> = emptyList(),
)

data class InputValueDefinition(
    val description: String? = null,
    val name: Name,
    val type: Type,
    val defaultValue: Value? = null,
    val directives: List<Directive> = emptyList(),
)

// 3.6.3 Object Extensions

data class ObjectTypeExtension(
    val name: Name,
    val implementsInterfaces: List<NamedType>? = null,
    val directives: List<Directive>? = null,
    val fields: List<FieldDefinition>? = null,
) : TypeExtension

// 3.7. Interfaces

data class InterfaceTypeDefinition(
    override val description: String? = null,
    override val name: Name,
    val implementsInterfaces: List<NamedType> = emptyList(),
    override val directives: List<Directive> = emptyList(),
    val fields: NonEmptyList<FieldDefinition>,
) : TypeDefinition

// 3.7.1 Interface Extensions

data class InterfaceTypeExtension(
    val name: Name,
    val implementsInterfaces: List<NamedType>? = null,
    val directives: List<Directive>? = null,
    val fields: List<FieldDefinition>? = null,
) : TypeExtension

// 3.8 Unions

data class UnionTypeDefinition(
    override val description: String? = null,
    override val name: Name,
    override val directives: List<Directive> = emptyList(),
    val memberTypes: NonEmptyList<NamedType>,
) : TypeDefinition

// 3.8.1 Union Extensions

data class UnionTypeExtension(
    val name: Name,
    val directives: List<Directive>? = null,
    val memberTypes: List<NamedType>? = null,
) : TypeExtension

// 3.9 Enums

data class EnumTypeDefinition(
    override val description: String? = null,
    override val name: Name,
    override val directives: List<Directive> = emptyList(),
    val enumValues: List<EnumValueDefinition>,
) : PrimitiveTypeDefinition

data class EnumValueDefinition(
    val description: String? = null,
    val name: Name,
    val directives: List<Directive> = emptyList(),
)

// 3.9.1 Enum Extensions

data class EnumTypeExtension(
    val name: Name,
    val directives: List<Directive>? = null,
    val enumValues: List<EnumValueDefinition>? = null,
) : TypeExtension

// 3.10 Input Objects

data class InputObjectTypeDefinition(
    override val description: String? = null,
    override val name: Name,
    override val directives: List<Directive> = emptyList(),
    val inputFields: List<InputValueDefinition> = emptyList(),
) : TypeDefinition

// 3.10.1 Input Object Extensions

data class InputObjectTypeExtension(
    val name: Name,
    val directives: List<Directive>? = null,
    val inputFields: List<InputValueDefinition>? = null,
) : TypeExtension

// 3.11 List
// -

// 3.12
// -

// 3.13 Directives
data class DirectiveDefinition(
    val description: String? = null,
    val name: Name,
    val arguments: List<InputValueDefinition> = emptyList(),
    val repeatable: Boolean = false,
    val locations: List<DirectiveLocation>,
) : TypeSystemDefinition {
    companion object {
        val skip =
            DirectiveDefinition(
                name = Name("skip"),
                locations =
                    listOf(
                        ExecutableDirectiveLocation.FIELD,
                        ExecutableDirectiveLocation.FRAGMENT_SPREAD,
                        ExecutableDirectiveLocation.INLINE_FRAGMENT,
                    ),
            )
        val include =
            DirectiveDefinition(
                name = Name("include"),
                locations =
                    listOf(
                        ExecutableDirectiveLocation.FIELD,
                        ExecutableDirectiveLocation.FRAGMENT_SPREAD,
                        ExecutableDirectiveLocation.INLINE_FRAGMENT,
                    ),
            )
        val deprecated =
            DirectiveDefinition(
                name = Name("deprecated"),
                locations =
                    listOf(
                        TypeSystemDirectiveLocation.FIELD_DEFINITION,
                        TypeSystemDirectiveLocation.ENUM_VALUE,
                    ),
            )
        val specifiedBy =
            DirectiveDefinition(
                name = Name("specifiedBy"),
                locations = listOf(TypeSystemDirectiveLocation.SCALAR),
            )
    }
}

sealed interface DirectiveLocation

enum class ExecutableDirectiveLocation : DirectiveLocation {
    // Executable directive locations
    QUERY,
    MUTATION,
    SUBSCRIPTION,
    FIELD,
    FRAGMENT_DEFINITION,
    FRAGMENT_SPREAD,
    INLINE_FRAGMENT,
    VARIABLE_DEFINITION,
}

enum class TypeSystemDirectiveLocation : DirectiveLocation {
    SCHEMA,
    SCALAR,
    OBJECT,
    FIELD_DEFINITION,
    ARGUMENT_DEFINITION,
    INTERFACE,
    UNION,
    ENUM,
    ENUM_VALUE,
    INPUT_OBJECT,
    INPUT_FIELD_DEFINITION,
}
