package com.agilogy.kgraphql.schema

interface SchemaContext {
    val schemaDocument: SchemaDocument

    companion object {
        operator fun invoke(schemaDocument: SchemaDocument) =
            object : SchemaContext {
                override val schemaDocument: SchemaDocument = schemaDocument
            }
    }
}
