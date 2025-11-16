package com.agilogy.kgraphql.schema

import arrow.core.NonEmptyList
import arrow.core.nonEmptyListOf
import com.agilogy.kgraphql.common.ConstValue
import com.agilogy.kgraphql.common.Directive
import com.agilogy.kgraphql.common.Directives
import com.agilogy.kgraphql.common.Name
import com.agilogy.kgraphql.common.NamedType
import com.agilogy.kgraphql.common.OperationType
import com.agilogy.kgraphql.common.Type
import com.agilogy.kgraphql.common.name
import com.agilogy.kgraphql.schema.SchemaDocumentSyntax.Companion.graphQl

// GraphQL Language (Spec October 2021 §2) minimal AST model

// 3. Type System

// https://spec.graphql.org/October2021/#TypeSystemExtensionDocument
data class SchemaDocument(val definitions: NonEmptyList<TypeSystemDefinitionOrExtension>) {
    val types: List<TypeDefinition> by lazy { definitions.filterIsInstance<TypeDefinition>() }

    // TODO: Add introspection built-in types
    val allTypes: List<TypeDefinition> by lazy { types + ScalarTypeDefinition.builtInScalars }

    val directives by lazy { definitions.filterIsInstance<DirectiveDefinition>() }

    val schemaDefinition: SchemaDefinition by lazy {
        schemaDefinitions.firstOrNull()
            ?: types
                .mapNotNull { typeDefinition ->
                    OperationType.entries
                        .find { it.defaultOperatonTypeName == typeDefinition.name.value }
                        ?.let {
                            RootOperationTypeDefinition(
                                it,
                                NamedType(Name(it.defaultOperatonTypeName)),
                            )
                        }
                }
                .ifEmpty { null }
                ?.let { SchemaDefinition(it) }
            ?: throw IllegalArgumentException(
                "No schema definition found and no default root operation types"
            )
    }

    fun type(name: Name): TypeDefinition? = allTypes.find { it.name == name }
}

internal val SchemaDocument.schemaDefinitions: List<SchemaDefinition>
    get() =
        definitions.filterIsInstance<SchemaDefinition>().ifEmpty {
            listOfNotNull(defaultRootOperationTypesSchema())
        }

internal fun SchemaDocument.defaultRootOperationTypesSchema(): SchemaDefinition? = run {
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
    query?.let { SchemaDefinition(listOfNotNull(query, mutation, subscription)) }
}

// https://spec.graphql.org/October2021/#TypeSystemDefinitionOrExtension

sealed interface TypeSystemDefinition : TypeSystemDefinitionOrExtension {
    val description: String?

    fun withDescription(description: String?): TypeSystemDefinition
}

// 3.1 Type System Extensions

sealed interface TypeSystemDefinitionOrExtension

sealed interface TypeSystemExtension : TypeSystemDefinitionOrExtension

// 3.2. Descriptions

// 3.3. Schema

data class SchemaDefinition(
    val rootOperationTypeDefinitions: List<RootOperationTypeDefinition> = emptyList(),
    val directives: Directives = emptyList(),
    override val description: String? = null,
) : TypeSystemDefinition {
    val queryType: NamedType =
        operationTypeName(OperationType.QUERY)
            ?: throw IllegalArgumentException("Missing query root operation definition")
    val mutationType: NamedType? = operationTypeName(OperationType.MUTATION)
    val subscriptionType: NamedType? = operationTypeName(OperationType.SUBSCRIPTION)

    fun operationTypeName(operation: OperationType) =
        rootOperationTypeDefinitions.find { it.operation == operation }?.type

    override fun withDescription(description: String?): SchemaDefinition =
        copy(description = description)
}

data class RootOperationTypeDefinition(val operation: OperationType, val type: NamedType)

// 3.3.2 Schema extension

data class SchemaExtension(
    val rootOperationTypeDefinitions: List<RootOperationTypeDefinition>? = null,
    val directives: List<Directive>? = null,
) : TypeSystemExtension

// 3.4. Types

sealed interface TypeDefinition : TypeSystemDefinition, ResolvedType.Nullable {
    val name: Name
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
    override val name: Name,
    override val directives: Directives = emptyList(),
    override val description: String? = null,
) : PrimitiveTypeDefinition {
    companion object {

        /**
         * The Int scalar type represents a signed 32-bit numeric non-fractional value.
         *
         * See also [GraphQL Int](https://spec.graphql.org/October2021/#sec-Int)
         */
        val Int = ScalarTypeDefinition(Name("Int"))

        /**
         * The Float scalar type represents signed double-precision finite values as specified by
         * [IEEE 754](https://en.wikipedia.org/wiki/IEEE_floating_point).
         *
         * See also [GraphQL Float](https://spec.graphql.org/October2021/#sec-Float).
         */
        val Float = ScalarTypeDefinition(Name("Float"))

        /**
         * The String scalar type represents textual data, represented as a sequence of Unicode code
         * points. How the String is encoded internally (for example UTF-8) is left to the service
         * implementation.
         *
         * See also [GraphQL String](https://spec.graphql.org/October2021/#sec-String).
         */
        val String = ScalarTypeDefinition(Name("String"))

        /**
         * The Boolean scalar type represents true or false.
         *
         * See also [GraphQL Boolean](https://spec.graphql.org/October2021/#sec-Boolean).
         */
        val Boolean = ScalarTypeDefinition(Name("Boolean"))

        /**
         * The ID scalar type represents a unique identifier, often used to refetch an object or as
         * the key for a cache. The ID type is serialized in the same way as a String; however, it
         * is not intended to be human-readable.
         *
         * See also [GraphQL ID](https://spec.graphql.org/October2021/#sec-ID).
         */
        val ID = ScalarTypeDefinition(Name("ID"))

        val builtInScalars = setOf(Int, Float, String, Boolean, ID)
    }

    override fun withDescription(description: String?): ScalarTypeDefinition =
        copy(description = description)
}

// 3.5.6 Scalar Extensions

data class ScalarTypeExtension(val name: Name, val directives: List<Directive> = emptyList()) :
    TypeExtension

// 3.6 Objects
sealed interface TypeDefinitionWithFields : TypeDefinition {
    val fields: List<FieldDefinition>

    fun field(name: Name): FieldDefinition? = fields.find { it.name == name }
}

/**
 * GraphQL Objects represent a list of named fields, each of which yield a value of a specific type.
 */
data class ObjectTypeDefinition(
    override val name: Name,
    override val fields: NonEmptyList<FieldDefinition>,
    val implementsInterfaces: List<NamedType> = emptyList(),
    override val directives: List<Directive> = emptyList(),
    override val description: String? = null,
) : TypeDefinitionWithFields {

    override fun withDescription(description: String?): ObjectTypeDefinition =
        copy(description = description)
}

data class FieldDefinition(
    val name: Name,
    val type: Type,
    val arguments: List<InputValueDefinition> = emptyList(),
    val directives: List<Directive> = emptyList(),
    val description: String? = null,
)

data class InputValueDefinition(
    val name: Name,
    val type: Type,
    val defaultValue: ConstValue? = null,
    val directives: List<Directive> = emptyList(),
    val description: String? = null,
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
    override val name: Name,
    override val fields: List<FieldDefinition>,
    val implementsInterfaces: List<NamedType> = emptyList(),
    override val directives: List<Directive> = emptyList(),
    override val description: String? = null,
) : TypeDefinitionWithFields {
    override fun withDescription(description: String?): InterfaceTypeDefinition =
        copy(description = description)
}

// 3.7.1 Interface Extensions

data class InterfaceTypeExtension(
    val name: Name,
    val implementsInterfaces: List<NamedType>? = null,
    val directives: List<Directive>? = null,
    val fields: List<FieldDefinition>? = null,
) : TypeExtension

// 3.8 Unions

data class UnionTypeDefinition(
    override val name: Name,
    val memberTypes: NonEmptyList<NamedType>,
    override val directives: List<Directive> = emptyList(),
    override val description: String? = null,
) : TypeDefinition {
    override fun withDescription(description: String?): UnionTypeDefinition =
        copy(description = description)
}

// 3.8.1 Union Extensions

data class UnionTypeExtension(
    val name: Name,
    val memberTypes: List<NamedType>? = null,
    val directives: List<Directive>? = null,
) : TypeExtension

// 3.9 Enums

data class EnumTypeDefinition(
    override val name: Name,
    val enumValues: List<EnumValueDefinition>,
    override val directives: List<Directive> = emptyList(),
    override val description: String? = null,
) : PrimitiveTypeDefinition {
    override fun withDescription(description: String?): EnumTypeDefinition =
        copy(description = description)
}

data class EnumValueDefinition(
    val name: Name,
    val directives: List<Directive> = emptyList(),
    val description: String? = null,
)

// 3.9.1 Enum Extensions

data class EnumTypeExtension(
    val name: Name,
    val enumValues: List<EnumValueDefinition>? = null,
    val directives: List<Directive>? = null,
) : TypeExtension

// 3.10 Input Objects

data class InputObjectTypeDefinition(
    override val name: Name,
    val inputFields: NonEmptyList<InputValueDefinition>,
    override val directives: List<Directive> = emptyList(),
    override val description: String? = null,
) : TypeDefinition {
    override fun withDescription(description: String?): InputObjectTypeDefinition =
        copy(description = description)
}

// 3.10.1 Input Object Extensions

data class InputObjectTypeExtension(
    val name: Name,
    val inputFields: List<InputValueDefinition>? = null,
    val directives: List<Directive>? = null,
) : TypeExtension

// 3.11 List
// -

// 3.12
// -

// 3.13 Directives
data class DirectiveDefinition(
    val name: Name,
    val locations: NonEmptyList<DirectiveLocation>,
    val arguments: List<InputValueDefinition> = emptyList(),
    val repeatable: Boolean = false,
    override val description: String? = null,
) : TypeSystemDefinition {

    override fun withDescription(description: String?): DirectiveDefinition =
        copy(description = description)

    companion object {
        private val ifInputValue = graphQl {
            InputValueDefinition("if".name, "Boolean".type.nonNull)
        }
        val skip = graphQl {
            DirectiveDefinition(
                Name("skip"),
                nonEmptyListOf(
                    ExecutableDirectiveLocation.FIELD,
                    ExecutableDirectiveLocation.FRAGMENT_SPREAD,
                    ExecutableDirectiveLocation.INLINE_FRAGMENT,
                ),
                listOf(ifInputValue),
            )
        }
        val include =
            DirectiveDefinition(
                Name("include"),
                nonEmptyListOf(
                    ExecutableDirectiveLocation.FIELD,
                    ExecutableDirectiveLocation.FRAGMENT_SPREAD,
                    ExecutableDirectiveLocation.INLINE_FRAGMENT,
                ),
                listOf(ifInputValue),
            )
        val deprecated = graphQl {
            DirectiveDefinition(
                Name("deprecated"),
                nonEmptyListOf(
                    TypeSystemDirectiveLocation.FIELD_DEFINITION,
                    TypeSystemDirectiveLocation.ENUM_VALUE,
                ),
                listOf(
                    InputValueDefinition(
                        "reason".name,
                        "String".type,
                        defaultValue = "No longer supported".value,
                    )
                ),
            )
        }
        val specifiedBy = graphQl {
            DirectiveDefinition(
                Name("specifiedBy"),
                nonEmptyListOf(TypeSystemDirectiveLocation.SCALAR),
                listOf(InputValueDefinition("url".name, "String".type.nonNull)),
            )
        }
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
    ENUM_VALUE,
    ENUM,
    INPUT_OBJECT,
    INPUT_FIELD_DEFINITION,
}
