package com.agilogy.kgraphql.parser

import arrow.core.Either
import com.agilogy.kgraphql.ExecutableDocument
import com.agilogy.kgraphql.TypeSystemDocument
import me.alllex.parsus.parser.ParseError

fun parseGraphQlExecutableDocument(document: String): Either<ParseError, ExecutableDocument> =
    GraphQlGrammar.parse(document).toEither()

fun parseGraphQlSchemaDocument(document: String): Either<ParseError, TypeSystemDocument> =
    GraphQlGrammar.parse(GraphQlGrammar.typeSystemDocument, document).toEither()
