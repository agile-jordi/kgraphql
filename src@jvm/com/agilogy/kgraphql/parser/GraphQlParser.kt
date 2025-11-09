package com.agilogy.kgraphql.parser

import arrow.core.Either
import com.agilogy.kgraphql.executable.ExecutableDocument
import com.agilogy.kgraphql.schema.SchemaDocument
import me.alllex.parsus.parser.ParseError

fun parseGraphQlExecutableDocument(document: String): Either<ParseError, ExecutableDocument> =
    GraphQlGrammar.parse(document).toEither()

fun parseGraphQlSchemaDocument(document: String): Either<ParseError, SchemaDocument> =
    GraphQlGrammar.parse(GraphQlGrammar.typeSystemDocument, document).toEither()
