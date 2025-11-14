package com.agilogy.kgraphql.schema

import arrow.core.Either
import arrow.core.getOrElse
import arrow.core.nonEmptyListOf
import com.agilogy.kgraphql.common.Name
import com.agilogy.kgraphql.common.OperationType
import com.agilogy.kgraphql.schema.SchemaDocumentSyntax.Companion.graphQl
import com.agilogy.kpc.ParseResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.fail

// 3. Type System
// https://spec.graphql.org/October2021/#sec-Type-System

class ParseGraphQlSchemaDocumentTest {

    private val tripleQuote = "\"\"\""

    // 3.2 Descriptions
    // https://spec.graphql.org/October2021/#example-916f4
    @Test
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
        assertEquals(expected, res)
    }

    // 3.3 Schema
    // https://spec.graphql.org/October2021/#sec-Schema

    // 3.3.1 Root Operation Types
    // https://spec.graphql.org/October2021/#example-e2969
    @Test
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
        assertEquals(expected, res)
    }

    // 3.3.1 Root Operation Types
    // https://spec.graphql.org/October2021/#example-9d70f
    @Test
    fun example41() = graphQl {
        val doc = """ type Query { someField: String } """.trimIndent()
        val res = parseGraphQlSchemaDocument(doc).getOrFail()
        val queryType = "Query".type(null)("someField".fieldDefinition("String".type))
        val expected = schemaDocumentOf(queryType)
        assertEquals(expected, res)
        assertEquals(queryType.name, res.schemaDefinition.queryType.name)
    }

    private fun <A> Either<ParseResult.Error, A>.getOrFail() = getOrElse {
        fail("Failed to parse document:\n${it.show()}")
    }

    // 3.4 Types
    // https://spec.graphql.org/October2021/#sec-Types

    // 3.5 Scalars
    // https://spec.graphql.org/October2021/#sec-Scalars

    @Test
    fun example42() = graphQl {
        val doc =
            """
            scalar UUID @specifiedBy(url: "https://tools.ietf.org/html/rfc4122")
            scalar URL @specifiedBy(url: "https://tools.ietf.org/html/rfc3986")
            """
                .trimIndent()
        val res = parseGraphQlSchemaDocument(doc).getOrFail()
        assertEquals(
            schemaDocumentOf(
                ScalarTypeDefinition(
                    Name("UUID"),
                    listOf(
                        "specifiedBy"
                            .directive("url" to "https://tools.ietf.org/html/rfc4122".value)
                    ),
                ),
                ScalarTypeDefinition(
                    Name("URL"),
                    listOf(
                        "specifiedBy"
                            .directive("url" to "https://tools.ietf.org/html/rfc3986".value)
                    ),
                ),
            ),
            res,
        )
    }

    // 3.6 Objects
    // https://spec.graphql.org/October2021/#sec-Objects

    // https://spec.graphql.org/October2021/#example-ccb01
    @Test
    fun example43() = graphQl {
        val doc = """ type Person { name: String age: Int picture: Url } """
        val res = parseGraphQlSchemaDocument(doc).getOrFail()
        assertEquals(
            schemaDocumentOf(
                ObjectTypeDefinition(
                    Name("Person"),
                    emptyList(),
                    nonEmptyListOf(
                        "name".fieldDefinition("String".type),
                        "age".fieldDefinition("Int".type),
                        "picture".fieldDefinition("Url".type),
                    ),
                )
            ),
            res,
        )
    }

    // https://spec.graphql.org/October2021/#example-49198
    @Test
    fun example48() = graphQl {
        val doc = """ type Person { name: String age: Int picture: Url relationship: Person } """
        val res = parseGraphQlSchemaDocument(doc).getOrFail()
        assertEquals(
            schemaDocumentOf(
                ObjectTypeDefinition(
                    Name("Person"),
                    emptyList(),
                    nonEmptyListOf(
                        "name".fieldDefinition("String".type),
                        "age".fieldDefinition("Int".type),
                        "picture".fieldDefinition("Url".type),
                        "relationship".fieldDefinition("Person".type),
                    ),
                )
            ),
            res,
        )
    }

    // 3.6.1 Field Arguments
    // https://spec.graphql.org/October2021/#sec-Field-Arguments

    // https://spec.graphql.org/October2021/#example-fb0d5
    @Test
    fun example58() = graphQl {
        val doc = """ type Person { name: String picture(size: Int): Url } """
        val res = parseGraphQlSchemaDocument(doc).getOrFail()
        assertEquals(
            schemaDocumentOf(
                ObjectTypeDefinition(
                    Name("Person"),
                    emptyList(),
                    nonEmptyListOf(
                        "name".fieldDefinition("String".type),
                        "picture".fieldDefinition("Url".type)("size".argument("Int".type)),
                    ),
                )
            ),
            res,
        )
    }

    // 3.6.2 Field Deprecation
    // https://spec.graphql.org/October2021/#sec-Field-Deprecation

    @Test
    fun example61() = graphQl {
        val doc = """type ExampleType { oldField: String @deprecated }"""
        val res = parseGraphQlSchemaDocument(doc).getOrFail()
        assertEquals(
            schemaDocumentOf(
                ObjectTypeDefinition(
                    Name("ExampleType"),
                    emptyList(),
                    nonEmptyListOf(
                        "oldField".fieldDefinition("String".type).directives("deprecated".directive)
                    ),
                )
            ),
            res,
        )
    }

    // 3.6.3 Object Extensions
    // https://spec.graphql.org/October2021/#sec-Object-Extensions

    // TODO

    // 3.7 Interfaces
    // https://spec.graphql.org/October2021/#sec-Interfaces

    @Test
    fun example64() = graphQl {
        val doc =
            """
            interface NamedEntity { name: String }
            interface ValuedEntity { value: Int }
            type Person implements NamedEntity { name: String age: Int }
            type Business implements NamedEntity & ValuedEntity {
              name: String
              value: Int
              employeeCount: Int
            }
            """
                .trimIndent()
        val res = parseGraphQlSchemaDocument(doc).getOrFail()
        val nameField = "name".fieldDefinition("String".type)
        val valueField = "value".fieldDefinition("Int".type)
        assertEquals(
            schemaDocumentOf(
                InterfaceTypeDefinition(Name("NamedEntity"), listOf(nameField)),
                InterfaceTypeDefinition(Name("ValuedEntity"), listOf(valueField)),
                ObjectTypeDefinition(
                    Name("Person"),
                    listOf("NamedEntity".type),
                    nonEmptyListOf(nameField, "age".fieldDefinition("Int".type)),
                ),
                ObjectTypeDefinition(
                    Name("Business"),
                    listOf("NamedEntity".type, "ValuedEntity".type),
                    nonEmptyListOf(
                        nameField,
                        valueField,
                        "employeeCount".fieldDefinition("Int".type),
                    ),
                ),
            ),
            res,
        )
    }

    // Interfaces Implementing Interfaces
    // https://spec.graphql.org/October2021/#sec-Interfaces.Interfaces-Implementing-Interfaces

    @Test
    fun example69() = graphQl {
        val doc =
            """
            interface Node { id: ID! }
            interface Resource implements Node { id: ID! url: String }
            """
                .trimIndent()
        val res = parseGraphQlSchemaDocument(doc).getOrFail()
        val idField = "id".fieldDefinition("ID".type.nonNull)
        assertEquals(
            schemaDocumentOf(
                InterfaceTypeDefinition(Name("Node"), listOf(idField)),
                InterfaceTypeDefinition(
                    Name("Resource"),
                    listOf(idField, "url".fieldDefinition("String".type)),
                    listOf("Node".type),
                ),
            ),
            res,
        )
    }

    @Test
    fun example70() = graphQl {
        val doc =
            """
            interface Node { id: ID! }
            interface Resource implements Node { id: ID! url: String }
            interface Image implements Resource & Node { id: ID! url: String thumbnail: String }
            """
                .trimIndent()
        val res = parseGraphQlSchemaDocument(doc).getOrFail()
        val idField = "id".fieldDefinition("ID".type.nonNull)
        val urlField = "url".fieldDefinition("String".type)
        assertEquals(
            schemaDocumentOf(
                InterfaceTypeDefinition(Name("Node"), listOf(idField)),
                InterfaceTypeDefinition(
                    Name("Resource"),
                    listOf(idField, urlField),
                    listOf("Node".type),
                ),
                InterfaceTypeDefinition(
                    Name("Image"),
                    listOf(idField, urlField, "thumbnail".fieldDefinition("String".type)),
                    listOf("Resource".type, "Node".type),
                ),
            ),
            res,
        )
    }

    // 3.7.1 Interface Extensions
    // https://spec.graphql.org/October2021/#sec-Interface-Extensions

    // TODO

    // 3.8 Unions
    // https://spec.graphql.org/October2021/#sec-Unions

    // TODO from here on
}
