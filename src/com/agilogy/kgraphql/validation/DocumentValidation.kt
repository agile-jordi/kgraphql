package com.agilogy.kgraphql.validation

import arrow.core.toNonEmptyListOrNull
import com.agilogy.kgraphql.schema.SchemaDocument
import com.agilogy.kgraphql.schema.schemaDefinitions
import kotlin.collections.component1
import kotlin.collections.component2

fun SchemaDocument.validate(): List<DocumentValidationError> =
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
            //            types.mapNotNull { type ->
            //                type.validate().toNonEmptyListOrNull()?.let {
            //                    TypeDefinitionValidationErrors(type, it)
            //                }
            //            },
        )
        .flatten()
