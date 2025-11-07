package com.agilogy.kgraphql.parser

import arrow.core.Either
import com.agilogy.kgraphql.Document
import com.agilogy.kgraphql.ExecutableDocument
import me.alllex.parsus.parser.ParseError

fun parseGraphQlExecutableDocument(document: String): Either<ParseError, ExecutableDocument> =
    GraphQlGrammar.parse(document).toEither()

fun parseGraphQlDocument(document: String): Either<ParseError, Document> =
    GraphQlGrammar.parse(GraphQlGrammar.document, document).toEither()
