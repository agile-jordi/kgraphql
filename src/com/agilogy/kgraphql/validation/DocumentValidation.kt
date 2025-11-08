package com.agilogy.kgraphql.validation

import arrow.core.NonEmptyList
import arrow.core.toNonEmptyListOrNull
import com.agilogy.kgraphql.DirectiveDefinition
import com.agilogy.kgraphql.Name
import com.agilogy.kgraphql.SchemaDefinition
import com.agilogy.kgraphql.TypeDefinition
import com.agilogy.kgraphql.TypeSystemDocument
import com.agilogy.kgraphql.schemaDefinitions
import kotlin.collections.component1
import kotlin.collections.component2

fun TypeSystemDocument.validate(): List<DocumentValidationError> =
    listOfNotNull(
            allTypes
                .groupBy { it.name }
                .filter { it.value.size > 1 }
                .map { (name, types) -> DuplicateTypeName(name, types) },
            directives
                .groupBy { it.name }
                .filter { it.value.size > 1 }
                .map { (name, directives) -> DuplicateDirectiveName(name, directives) },
            directives
                .filter { it.name.value.startsWith("__") }
                .map { IllegalDirectiveName(it.name, it) },
            types.filter { it.name.value.startsWith("__") }.map { IllegalTypeName(it.name, it) },
            schemaDefinitions.takeIf { it.size > 1 }?.let { listOf(MultipleSchemaDefinitions(it)) },
            schemaDefinitions.takeIf { it.isEmpty() }?.let { listOf(MissingSchemaDefinition) },
            schemaDefinitions.mapNotNull { schema ->
                schema.validate().toNonEmptyListOrNull()?.let {
                    SchemaDefinitionValidationErrors(schema, it)
                }
            },
            types.mapNotNull { type ->
                type.validate().toNonEmptyListOrNull()?.let {
                    TypeDefinitionValidationErrors(type, it)
                }
            },
        )
        .flatten()

sealed interface DocumentValidationError {
    val specificationSections: List<String>
}

abstract class DocumentValidationErrorBase(override val specificationSections: List<String>) :
    DocumentValidationError {
    constructor(vararg specificationSections: String) : this(specificationSections.toList())
}

data class DuplicateTypeName(val name: Name, val types: List<TypeDefinition>) :
    DocumentValidationErrorBase("3.3")

data class DuplicateDirectiveName(val name: Name, val types: List<DirectiveDefinition>) :
    DocumentValidationErrorBase("3.3")

data class IllegalTypeName(val name: Name, val type: TypeDefinition) :
    DocumentValidationErrorBase("3.3")

data class MultipleSchemaDefinitions(val definitions: List<SchemaDefinition>) :
    DocumentValidationErrorBase("3.3")

data class IllegalDirectiveName(val name: Name, val directive: DirectiveDefinition) :
    DocumentValidationErrorBase("3.3")

data object MissingSchemaDefinition : DocumentValidationErrorBase("3.3.1")

data class SchemaDefinitionValidationErrors(
    val schemaDefinition: SchemaDefinition,
    val errors: NonEmptyList<SchemaDefinitionValidationError>,
) : DocumentValidationErrorBase()

data class TypeDefinitionValidationErrors(
    val typeDefinition: TypeDefinition,
    val errors: NonEmptyList<TypeDefinitionValidationError>,
) : DocumentValidationErrorBase()
