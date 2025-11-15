package com.agilogy.kgraphql.schema

import arrow.core.Either
import arrow.core.getOrElse
import arrow.core.nonEmptyListOf
import com.agilogy.kgraphql.common.OperationType
import com.agilogy.kgraphql.common.name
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
                    "Language".name,
                    enumValues =
                        listOf(
                            EnumValueDefinition("EN".name, description = "English"),
                            EnumValueDefinition("FR".name, description = "French"),
                            EnumValueDefinition("CH".name, description = "Chinese"),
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
                    "UUID".name,
                    listOf(
                        "specifiedBy"
                            .directive("url" to "https://tools.ietf.org/html/rfc4122".value)
                    ),
                ),
                ScalarTypeDefinition(
                    "URL".name,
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
                    "Person".name,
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
                    "Person".name,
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
                    "Person".name,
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
                    "ExampleType".name,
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
                InterfaceTypeDefinition("NamedEntity".name, listOf(nameField)),
                InterfaceTypeDefinition("ValuedEntity".name, listOf(valueField)),
                ObjectTypeDefinition(
                    "Person".name,
                    nonEmptyListOf(nameField, "age".fieldDefinition("Int".type)),
                    listOf("NamedEntity".type),
                ),
                ObjectTypeDefinition(
                    "Business".name,
                    nonEmptyListOf(
                        nameField,
                        valueField,
                        "employeeCount".fieldDefinition("Int".type),
                    ),
                    listOf("NamedEntity".type, "ValuedEntity".type),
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
                InterfaceTypeDefinition("Node".name, listOf(idField)),
                InterfaceTypeDefinition(
                    "Resource".name,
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
                InterfaceTypeDefinition("Node".name, listOf(idField)),
                InterfaceTypeDefinition(
                    "Resource".name,
                    listOf(idField, urlField),
                    listOf("Node".type),
                ),
                InterfaceTypeDefinition(
                    "Image".name,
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

    @Test
    fun example74() = graphQl {
        val doc =
            """
            union SearchResult = Photo | Person
            type Person { name: String age: Int }
            type Photo { height: Int width: Int }
            type SearchQuery { firstSearchResult: SearchResult }
            """
                .trimIndent()
        val res = parseGraphQlSchemaDocument(doc).getOrFail()
        assertEquals(
            schemaDocumentOf(
                UnionTypeDefinition(
                    "SearchResult".name,
                    nonEmptyListOf("Photo".type, "Person".type),
                ),
                ObjectTypeDefinition(
                    "Person".name,
                    nonEmptyListOf(
                        "name".fieldDefinition("String".type),
                        "age".fieldDefinition("Int".type),
                    ),
                ),
                ObjectTypeDefinition(
                    "Photo".name,
                    nonEmptyListOf(
                        "height".fieldDefinition("Int".type),
                        "width".fieldDefinition("Int".type),
                    ),
                ),
                ObjectTypeDefinition(
                    "SearchQuery".name,
                    nonEmptyListOf("firstSearchResult".fieldDefinition("SearchResult".type)),
                ),
            ),
            res,
        )
    }

    fun example77() = graphQl {
        val doc =
            """
            union SearchResult =
              | Photo
              | Person
            """
                .trimIndent()
        val res = parseGraphQlSchemaDocument(doc).getOrFail()
        assertEquals(
            schemaDocumentOf(
                UnionTypeDefinition(
                    "SearchResult".name,
                    nonEmptyListOf("Photo".type, "Person".type),
                )
            ),
            res,
        )
    }

    // 3.8.1 Union Extensions
    // https://spec.graphql.org/October2021/#sec-Union-Extensions

    // TODO

    // 3.9 Enums
    // https://spec.graphql.org/October2021/#sec-Enums

    @Test
    fun example78(): Unit = graphQl {
        val doc = """ enum Direction { NORTH EAST SOUTH WEST } """
        val res = parseGraphQlSchemaDocument(doc).getOrFail()
        assertEquals(
            schemaDocumentOf(
                EnumTypeDefinition(
                    "Direction".name,
                    listOf(
                        EnumValueDefinition("NORTH".name),
                        EnumValueDefinition("EAST".name),
                        EnumValueDefinition("SOUTH".name),
                        EnumValueDefinition("WEST".name),
                    ),
                )
            ),
            res,
        )
    }

    // 3.9.1 Enum Extensions
    // https://spec.graphql.org/October2021/#sec-Enum-Extensions

    // TODO

    // 3.10 Input Objects
    // https://spec.graphql.org/October2021/#sec-Input-Objects

    @Test
    fun example79() = graphQl {
        val doc = """ input Point2D { x: Float y: Float } """.trimIndent()
        val res = parseGraphQlSchemaDocument(doc).getOrFail()
        assertEquals(
            schemaDocumentOf(
                InputObjectTypeDefinition(
                    "Point2D".name,
                    nonEmptyListOf("x".argument("Float".type), "y".argument("Float".type)),
                )
            ),
            res,
        )
    }

    @Test
    fun example80() = graphQl {
        val doc = """ input Example { self: Example value: String } """.trimIndent()
        val res = parseGraphQlSchemaDocument(doc).getOrFail()
        assertEquals(
            schemaDocumentOf(
                InputObjectTypeDefinition(
                    "Example".name,
                    nonEmptyListOf("self".argument("Example".type), "value".argument("String".type)),
                )
            ),
            res,
        )
    }

    @Test
    fun example81() = graphQl {
        val doc = """ input Example { self: [Example!]! value: String } """.trimIndent()
        val res = parseGraphQlSchemaDocument(doc).getOrFail()
        assertEquals(
            schemaDocumentOf(
                InputObjectTypeDefinition(
                    "Example".name,
                    nonEmptyListOf(
                        "self".argument("Example".type.nonNull.list.nonNull),
                        "value".argument("String".type),
                    ),
                )
            ),
            res,
        )
    }

    // 3.10.1 Input Object Extensions
    // https://spec.graphql.org/October2021/#sec-Input-Object-Extensions

    // TODO

    // 3.11 List
    // https://spec.graphql.org/October2021/#sec-List

    // 3.12 Non-Null
    // https://spec.graphql.org/October2021/#sec-Non-Null

    // 3.13 Directives
    // https://spec.graphql.org/October2021/#sec-Type-System.Directives

    @Test
    fun example90() = graphQl {
        val doc =
            """
            directive @example on FIELD_DEFINITION | ARGUMENT_DEFINITION
            type SomeType { field(arg: Int @example): String @example }
            """
                .trimIndent()
        val res = parseGraphQlSchemaDocument(doc).getOrFail()
        assertEquals(
            schemaDocumentOf(
                DirectiveDefinition(
                    "example".name,
                    nonEmptyListOf(
                        TypeSystemDirectiveLocation.FIELD_DEFINITION,
                        TypeSystemDirectiveLocation.ARGUMENT_DEFINITION,
                    ),
                ),
                ObjectTypeDefinition(
                    "SomeType".name,
                    nonEmptyListOf(
                        "field".fieldDefinition("String".type)(
                                InputValueDefinition(
                                    "arg".name,
                                    "Int".type,
                                    directives = listOf("example".directive),
                                )
                            )
                            .directives("example".directive)
                    ),
                ),
            ),
            res,
        )
    }

    @Test
    fun example91Partial() = graphQl {
        val doc =
            """
            directive @delegateField(name: String!) repeatable on OBJECT | INTERFACE
            type Book @delegateField(name: "pageCount") @delegateField(name: "author") { id: ID! }
            """
                .trimIndent()
        // extend type Book @delegateField(name: "index")
        val res = parseGraphQlSchemaDocument(doc).getOrFail()
        assertEquals(
            schemaDocumentOf(
                DirectiveDefinition(
                    "delegateField".name,
                    nonEmptyListOf(
                        TypeSystemDirectiveLocation.OBJECT,
                        TypeSystemDirectiveLocation.INTERFACE,
                    ),
                    arguments = listOf("name".argument("String".type.nonNull)),
                    repeatable = true,
                ),
                ObjectTypeDefinition(
                    "Book".name,
                    nonEmptyListOf("id".fieldDefinition("ID".type.nonNull)),
                    directives =
                        listOf(
                            "delegateField".directive("name" to "pageCount".value),
                            "delegateField".directive("name" to "author".value),
                        ),
                ),
            ),
            res,
        )
    }

    // 3.13.1 @skip
    // https://spec.graphql.org/October2021/#sec--skip

    @Test
    fun testSkip() {
        val doc = """directive @skip(if: Boolean!) on FIELD | FRAGMENT_SPREAD | INLINE_FRAGMENT"""
        val res = parseGraphQlSchemaDocument(doc).getOrFail()
        assertEquals(DirectiveDefinition.skip, res.directives.first())
    }

    // 3.13.2 @include
    // https://spec.graphql.org/October2021/#sec--include

    @Test
    fun testInclude() {
        val doc =
            """directive @include(if: Boolean!) on FIELD | FRAGMENT_SPREAD | INLINE_FRAGMENT"""
        val res = parseGraphQlSchemaDocument(doc).getOrFail()
        assertEquals(DirectiveDefinition.include, res.directives.first())
    }

    // 3.13.3 @deprecated
    // https://spec.graphql.org/October2021/#sec--deprecated

    @Test
    fun testDeprecated() {
        val doc =
            """
            directive @deprecated( reason: String = "No longer supported" ) on FIELD_DEFINITION | ENUM_VALUE
            """
                .trimIndent()
        val res = parseGraphQlSchemaDocument(doc).getOrFail()
        assertEquals(DirectiveDefinition.deprecated, res.directives.first())
    }

    // 3.13.4 @specifiedBy
    // https://spec.graphql.org/October2021/#sec--specifiedBy

    @Test
    fun testspecifiedBy() {
        val doc = """directive @specifiedBy(url: String!) on SCALAR"""
        val res = parseGraphQlSchemaDocument(doc).getOrFail()
        assertEquals(DirectiveDefinition.specifiedBy, res.directives.first())
    }

    // TODO from here on

    //    @Test
    //    fun exampleNn() = graphQl{
    //        val doc = """
    //
    //        """.trimIndent()
    //        val res = parseGraphQlSchemaDocument(doc).getOrFail()
    //        assertEquals(schemaDocumentOf(), res)
    //    }
    //
}
