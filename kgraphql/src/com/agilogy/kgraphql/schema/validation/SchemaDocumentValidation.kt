package com.agilogy.kgraphql.schema.validation

import arrow.core.toNonEmptyListOrNull
import com.agilogy.kgraphql.schema.SchemaDocument
import com.agilogy.kgraphql.schema.schemaDefinitions

// A GraphQL schema must itself be internally valid. This section describes the rules for this
// validation process where relevant.
// https://spec.graphql.org/October2021/#sel-FAHTJABAB-D7lf
fun SchemaDocument.validate(): List<SchemaDocumentValidationError> =
    listOfNotNull(
            // All types within a GraphQL schema must have unique names.
            allTypes
                .groupBy { it.name }
                .filter { it.value.size > 1 }
                .map { (name, types) -> DuplicateTypeName(name, types) },
            // All directives within a GraphQL schema must have unique names.
            directives
                .groupBy { it.name }
                .filter { it.value.size > 1 }
                .map { (name, directives) -> DuplicateDirectiveName(name, directives) },
            // All types and directives defined within a schema must not have a name which begins
            // with "__"
            directives
                .filter { it.name.value.startsWith("__") }
                .map { IllegalDirectiveName(it.name, it) },
            // continued
            types.filter { it.name.value.startsWith("__") }.map { IllegalTypeName(it.name, it) },
            // ??
            schemaDefinitions.takeIf { it.size > 1 }?.let { listOf(MultipleSchemaDefinitions(it)) },
            // A GraphQL service’s collective type system capabilities are referred to as that
            // service’s “schema”.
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
            directives.mapNotNull { directive ->
                directive.validate().toNonEmptyListOrNull()?.let {
                    DirectiveDefinitionValidationErrors(directive, it)
                }
            },
        )
        .flatten()
