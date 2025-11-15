package com.agilogy.kgraphql.schema.validation

import arrow.core.NonEmptyList
import arrow.core.toNonEmptyListOrNull
import arrow.core.toNonEmptyListOrThrow
import com.agilogy.kgraphql.common.ListType
import com.agilogy.kgraphql.common.Name
import com.agilogy.kgraphql.common.NamedType
import com.agilogy.kgraphql.common.NonNullType
import com.agilogy.kgraphql.common.Type
import com.agilogy.kgraphql.schema.FieldDefinition
import com.agilogy.kgraphql.schema.InputValueDefinition
import com.agilogy.kgraphql.schema.ObjectTypeDefinition
import com.agilogy.kgraphql.schema.SchemaDocument
import com.agilogy.kgraphql.schema.TypeDefinition

// 3.6 Objects https://spec.graphql.org/October2021/#sec-Objects
// https://spec.graphql.org/October2021/#sec-Objects.Type-Validation
context(document: SchemaDocument)
fun ObjectTypeDefinition.validate(): List<ObjectTypeDefinitionValidationError> = fields.validate()

context(document: SchemaDocument)
fun List<FieldDefinition>.validate() =
    listOfNotNull(
            // 1. The field must have a unique name within that Object type; no two fields may share
            // the same name.
            groupBy { it.name }
                .filter { it.value.size > 1 }
                .map { (name, fields) -> RepeatedFieldName(name, fields.toNonEmptyListOrThrow()) },
            // 2. For each field of an Object type:
            mapNotNull { field ->
                field.validate().toNonEmptyListOrNull()?.let { FieldValidationErrors(field, it) }
            },
            // 4. An object type must be a super-set of all interfaces it implements
            // TODO: https://spec.graphql.org/October2021/#sec-Objects.Type-Validation
        )
        .flatten()

sealed interface ObjectTypeDefinitionValidationError : TypeDefinitionValidationError

data class FieldValidationErrors(
    val field: FieldDefinition,
    val errors: NonEmptyList<FieldValidationError>,
) : ObjectTypeDefinitionValidationError

data class RepeatedFieldName(val name: Name, val fields: NonEmptyList<FieldDefinition>) :
    ObjectTypeDefinitionValidationError

context(document: SchemaDocument)
fun FieldDefinition.validate(): List<FieldValidationError> {
    val typeDefinition = document.type(type.namedType.name)
    return listOfNotNull(
            // 2. The field must not have a name which begins with the characters "__"
            if (name.value.startsWith("__")) listOf(IllegalFieldNameError(name)) else null,
            // Type must exist
            typeDefinition.takeIf { it == null }?.let { listOf(FieldTypeNotFound(name)) },
            // 3. The field must return a type where IsOutputType(fieldType) returns true.
            typeDefinition?.takeIf { !it.isOutput }?.let { listOf(IllegalInputTypeField(it)) },
            // 4. For each argument of the field:
            arguments.mapNotNull {
                it.validate().toNonEmptyListOrNull()?.let { ArgumentValidationErrors(it) }
            },
            // Missing in spec, argument names must be unique within an field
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

context(document: SchemaDocument)
fun InputValueDefinition.validate(): List<ArgumentValidationError> {
    val typeDefinition = document.type(type.namedType.name)
    return listOfNotNull(
            // 1. The argument must not have a name which begins with the characters "__"
            if (name.value.startsWith("__")) listOf(IllegalArgumentNameError(name)) else null,
            // Type must exist
            typeDefinition.takeIf { it == null }?.let { listOf(ArgumentTypeNotFound(name)) },
            // 2. The argument must accept a type where IsInputType(argumentType) returns true.
            typeDefinition?.takeIf { !it.isInput }?.let { listOf(IllegalOutputTypeArgument(it)) },
        )
        .flatten()
}

sealed interface ArgumentValidationError : InputObjectTypeDefinitionValidationError

data class IllegalArgumentNameError(val name: Name) : ArgumentValidationError

data class ArgumentTypeNotFound(val name: Name) : ArgumentValidationError

data class IllegalOutputTypeArgument(val type: TypeDefinition) : ArgumentValidationError
