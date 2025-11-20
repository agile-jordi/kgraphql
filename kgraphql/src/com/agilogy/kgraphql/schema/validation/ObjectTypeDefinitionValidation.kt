package com.agilogy.kgraphql.schema.validation

import arrow.core.EitherNel
import arrow.core.NonEmptyList
import arrow.core.raise.accumulate
import arrow.core.raise.either
import arrow.core.toNonEmptyListOrNull
import arrow.core.toNonEmptyListOrThrow
import com.agilogy.kgraphql.common.ListType
import com.agilogy.kgraphql.common.Name
import com.agilogy.kgraphql.common.NamedType
import com.agilogy.kgraphql.common.NonNullType
import com.agilogy.kgraphql.common.NullableType
import com.agilogy.kgraphql.common.Type
import com.agilogy.kgraphql.schema.DirectiveDefinition
import com.agilogy.kgraphql.schema.FieldDefinition
import com.agilogy.kgraphql.schema.InputValueDefinition
import com.agilogy.kgraphql.schema.InterfaceTypeDefinition
import com.agilogy.kgraphql.schema.ObjectTypeDefinition
import com.agilogy.kgraphql.schema.SchemaDocument
import com.agilogy.kgraphql.schema.TypeDefinition
import com.agilogy.kgraphql.schema.definition

// 3.6 Objects https://spec.graphql.org/October2021/#sec-Objects
// https://spec.graphql.org/September2025/#sec-Objects.Type-Validation
context(document: SchemaDocument)
fun ObjectTypeDefinition.validate(): List<ObjectTypeDefinitionValidationError> =
    listOfNotNull(
            // 1. An Object type must define one or more fields. (type level)
            // 2. For each field of an Object type:
            // 2.1 The field must have a unique name within that Object type
            fields
                .groupBy { it.name }
                .filter { it.value.size > 1 }
                .map { (name, fields) -> RepeatedFieldName(name, fields.toNonEmptyListOrThrow()) },
            fields.mapNotNull { field ->
                field.validate().toNonEmptyListOrNull()?.let { FieldValidationErrors(field, it) }
            },
            // 3. An object type may declare that it implements one or more unique interfaces.
            // 4. An object type must be a super-set of all interfaces it implements
            implementsInterfaces.flatMap { implementedInterface ->
                validateInterfaceImplementation(implementedInterface).fold({ it }, { emptyList() })
            },
        )
        .flatten()

context(document: SchemaDocument)
fun ObjectTypeDefinition.validateInterfaceImplementation(
    implementedInterface: NamedType
): EitherNel<InterfaceImplementationError, Unit> = either {
    accumulate {
        val implementedInterfaceDefinition =
            (implementedInterface.definition ?: raise(InterfaceTypeNotFound(implementedInterface)))
                .let { it as? InterfaceTypeDefinition ?: raise(ExpectedInterfaceType(it)) }
        // 4.1 If implementedType declares it implements any interfaces, type must also declare it
        // implements those interfaces.
        implementedInterfaceDefinition.implementsInterfaces.mapOrAccumulate { interfaceName ->
            validateInterfaceImplementation(interfaceName).bindNelOrAccumulate()
        }
        // 4.2 type must include a field of the same name for every field defined in
        // implementedType.
        implementedInterfaceDefinition.fields.mapOrAccumulate { field ->
            validateInterfaceFieldImplementation(implementedInterfaceDefinition, field)
                .bindNelOrAccumulate()
        }
    }
}

// https://spec.graphql.org/September2025/#IsValidImplementation()
context(document: SchemaDocument)
fun ObjectTypeDefinition.validateInterfaceFieldImplementation(
    interfaceTypeDefinition: InterfaceTypeDefinition,
    interfaceField: FieldDefinition,
): EitherNel<InterfaceImplementationError, Unit> = either {
    accumulate {
        // 4.2.a Let field be that named field on type.
        // 4.2.b Let implementedField be that named field on implementedType.
        field(interfaceField.name)?.let { implementedField ->
            interfaceField.arguments.mapOrAccumulate { interfaceFieldArgument -> TODO() }
        }
            ?: raise(
                MissingInterfaceField(
                    this@validateInterfaceFieldImplementation,
                    interfaceTypeDefinition,
                    interfaceField,
                )
            )
    }
}

sealed interface ObjectTypeDefinitionValidationError : TypeDefinitionValidationError

data class FieldValidationErrors(
    val field: FieldDefinition,
    val errors: NonEmptyList<FieldValidationError>,
) : ObjectTypeDefinitionValidationError

data class RepeatedFieldName(val name: Name, val fields: NonEmptyList<FieldDefinition>) :
    ObjectTypeDefinitionValidationError

interface InterfaceImplementationError : ObjectTypeDefinitionValidationError

data class InterfaceTypeNotFound(val interfaceName: NamedType) : InterfaceImplementationError

data class ExpectedInterfaceType(val type: TypeDefinition) : InterfaceImplementationError

data class MissingInterfaceField(
    val objectType: ObjectTypeDefinition,
    val interfaceType: InterfaceTypeDefinition,
    val field: FieldDefinition,
) : InterfaceImplementationError

// https://spec.graphql.org/September2025/#sec-Objects.Type-Validation
context(document: SchemaDocument)
fun FieldDefinition.validate(): List<FieldValidationError> {
    val typeDefinition = document.type(type.namedType.name)
    return listOfNotNull(
            // 2.2. The field must not have a name which begins with the characters "__"
            if (name.value.startsWith("__")) listOf(IllegalFieldNameError(name)) else null,
            // Type must exist
            typeDefinition.takeIf { it == null }?.let { listOf(FieldTypeNotFound(name)) },
            // 2.3. The field must return a type where IsOutputType(fieldType) returns true.
            typeDefinition?.takeIf { !it.isOutput }?.let { listOf(IllegalInputTypeField(it)) },
            // 2.4. For each argument of the field:
            arguments.mapNotNull {
                it.validate().toNonEmptyListOrNull()?.let { ArgumentValidationErrors(it) }
            },
            // 2.4.2 The argument must have a unique name within that field
            arguments
                .groupBy { it.name }
                .filter { it.value.size > 1 }
                .map { (name, args) -> DuplicateArgumentName(name, args.toNonEmptyListOrThrow()) },
        )
        .flatten()
}

private val Type.namedType: NamedType
    get() =
        when (this) {
            is NonNullType -> ofType.namedType
            is ListType -> ofType.namedType
            is NamedType -> this
        }

sealed interface FieldValidationError

data class IllegalFieldNameError(val name: Name) : FieldValidationError

data class FieldTypeNotFound(val name: Name) : FieldValidationError

data class IllegalInputTypeField(val type: TypeDefinition) : FieldValidationError

data class ArgumentValidationErrors(val errors: NonEmptyList<ArgumentValidationError>) :
    FieldValidationError

data class DuplicateArgumentName(
    val name: Name,
    val arguments: NonEmptyList<InputValueDefinition>,
) : FieldValidationError

// https://spec.graphql.org/September2025/#sec-Objects.Type-Validation
context(document: SchemaDocument)
fun InputValueDefinition.validate(): List<ArgumentValidationError> {
    val typeDefinition = document.type(type.namedType.name)
    return listOfNotNull(
            // 4.1. The argument must not have a name which begins with the characters "__"
            if (name.value.startsWith("__")) listOf(IllegalArgumentNameError(name)) else null,
            // Type must exist
            typeDefinition.takeIf { it == null }?.let { listOf(ArgumentTypeNotFound(name)) },
            // 4.3 The argument must accept a type where IsInputType(argumentType) returns true.
            typeDefinition?.takeIf { !it.isInput }?.let { listOf(IllegalOutputTypeArgument(it)) },
            // 4.4 If argument type is Non-Null and a default value is not defined the @deprecated
            // directive must not be applied to this argument.
            if (
                directives.any { it.name == DirectiveDefinition.deprecated.name } &&
                    type !is NullableType &&
                    defaultValue == null
            )
                listOf(DeprecatedArgumentWithoutADefaultValue(name))
            else null,
            // 4.5 If the argument has a default value it must be compatible with argumentType as
            // per the coercion rules for that type.
            // TODO
        )
        .flatten()
}

sealed interface ArgumentValidationError : InputObjectTypeDefinitionValidationError

data class IllegalArgumentNameError(val name: Name) : ArgumentValidationError

data class ArgumentTypeNotFound(val name: Name) : ArgumentValidationError

data class IllegalOutputTypeArgument(val type: TypeDefinition) : ArgumentValidationError

data class DeprecatedArgumentWithoutADefaultValue(val name: Name) : ArgumentValidationError
