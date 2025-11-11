package com.agilogy.kgraphql.schema

import arrow.core.Either
import arrow.core.getOrElse
import com.agilogy.kgraphql.domain.Name
import com.agilogy.kgraphql.domain.OperationType
import com.agilogy.kgraphql.parser.ParseError
import com.agilogy.kgraphql.parser.parseGraphQlSchemaDocument
import com.agilogy.kgraphql.schema.SchemaDocumentSyntax.Companion.graphQl
import kotlin.test.Test
import kotlin.test.fail
import org.junit.jupiter.api.Assertions

class ParseGraphQlSchemaDocumentTest {

    @Test
    // 2.12 Directives https://spec.graphql.org/October2021/#example-2a4f9
    fun example34() {
        val doc =
            """
            type Person @addExternalFields(source: "profiles") @excludeField(name: "photo") { name: String } 
            """
                .trimIndent()
        val res = parseGraphQlSchemaDocument(doc).getOrFail()
        Assertions.assertEquals(
            graphQl {
                schemaDocumentOf(
                    "Person"
                        .type
                        .directives(
                            "addExternalFields".directive("source" to "profiles".value),
                            "excludeField".directive("name" to "photo".value),
                        )("name".fieldDefinition("String".type))
                )
            },
            res,
        )
    }

    private val tripleQuote = "\"\"\""

    @Test
    // 3.2 Descriptions
    fun example36() {
        val doc =
            """
            $tripleQuote
            A simple GraphQL schema which is well described.
            $tripleQuote
            schema {
              query: Query
            }

            $tripleQuote
            Root type for all your query operations.
            $tripleQuote
            type Query {
              $tripleQuote
              Translates a string from a given language into a different language.
              $tripleQuote
              translate(
                "The original language that `text` is provided in."
                fromLanguage: Language

                "The translated language to be returned."
                toLanguage: Language

                "The text to be translated."
                text: String
              ): String
            }

            $tripleQuote
            The set of languages supported by `translate`.
            $tripleQuote
            enum Language { "English" EN "French" FR "Chinese" CH }
        """
                .trimIndent()
        val res = parseGraphQlSchemaDocument(doc).getOrFail()
        val expected = graphQl {
            schemaDocumentOf(
                SchemaDefinition(
                    listOf(RootOperationTypeDefinition(OperationType.QUERY, "Query".type)),
                    description = "A simple GraphQL schema which is well described.",
                ),
                "Query".type("Root type for all your query operations.")(
                    "translate"
                        .fieldDefinition(
                            "String".type,
                            "Translates a string from a given language into a different language.",
                        )(
                        "fromLanguage"
                            .argument(
                                "Language".type,
                                description = "The original language that `text` is provided in.",
                            ),
                        "toLanguage"
                            .argument(
                                "Language".type,
                                description = "The translated language to be returned.",
                            ),
                        "text".argument("String".type, description = "The text to be translated."),
                    )
                ),
                EnumTypeDefinition(
                    Name("Language"),
                    enumValues =
                        listOf(
                            EnumValueDefinition(Name("EN"), description = "English"),
                            EnumValueDefinition(Name("FR"), description = "French"),
                            EnumValueDefinition(Name("CH"), description = "Chinese"),
                        ),
                    description = "The set of languages supported by `translate`.",
                ),
            )
        }
        Assertions.assertEquals(expected, res)
    }

    @Test
    // 3.3.1 Root Operation Types
    fun example40() {
        val doc =
            """
            schema { query: MyQueryRootType mutation: MyMutationRootType }
            type MyQueryRootType { someField: String }
            type MyMutationRootType { setSomeField(to: String): String }
            """
                .trimIndent()
        val res = parseGraphQlSchemaDocument(doc).getOrFail()
        val expected = graphQl {
            schemaDocumentOf(
                SchemaDefinition(
                    listOf(
                        RootOperationTypeDefinition(OperationType.QUERY, "MyQueryRootType".type),
                        RootOperationTypeDefinition(
                            OperationType.MUTATION,
                            "MyMutationRootType".type,
                        ),
                    )
                ),
                "MyQueryRootType".type(null).invoke("someField".fieldDefinition("String".type)),
                "MyMutationRootType".type(null)(
                    "setSomeField".fieldDefinition("String".type)("to".argument("String".type))
                ),
            )
        }
        Assertions.assertEquals(expected, res)
    }

    private fun <A> Either<ParseError, A>.getOrFail() = getOrElse {
        fail("Failed to parse document: ${it.describe()}")
    }
}
