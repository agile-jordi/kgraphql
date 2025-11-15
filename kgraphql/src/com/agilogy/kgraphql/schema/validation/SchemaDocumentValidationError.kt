package com.agilogy.kgraphql.schema.validation

import arrow.core.NonEmptyList
import com.agilogy.kgraphql.common.Name
import com.agilogy.kgraphql.schema.DirectiveDefinition
import com.agilogy.kgraphql.schema.SchemaDefinition
import com.agilogy.kgraphql.schema.TypeDefinition

sealed interface SchemaDocumentValidationError {
    val specificationSections: List<String>
}

abstract class DocumentValidationErrorBase(override val specificationSections: List<String>) :
    SchemaDocumentValidationError {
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

data class DirectiveDefinitionValidationErrors(
    val directiveDefinition: DirectiveDefinition,
    val errors: NonEmptyList<DirectiveDefinitionValidationError>,
) : DocumentValidationErrorBase()
