package com.agilogy.kgraphql.schema.validation

import com.agilogy.kgraphql.common.Path

// TODO: Remove SchemaDocumentValidationError
sealed interface SchemaValidationError : SchemaDocumentValidationError {
    val schemaPosition: Path
    // TODO: Remove this property
    override val specificationSections: List<String>
        get() = emptyList()

    private data class Error(
        override val schemaPosition: Path,
        val cause: SchemaValidationErrorCause,
    ) : SchemaValidationError

    companion object {
        operator fun invoke(
            schemaPosition: Path,
            cause: SchemaValidationErrorCause,
        ): SchemaValidationError = Error(schemaPosition, cause)
    }
}

enum class SchemaValidationErrorCause {
    DUPLICATE_DEFINITION,
    ILLEGAL_NAME,
}
