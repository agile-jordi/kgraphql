package com.agilogy.kgraphql

import arrow.core.Either
import arrow.core.getOrElse
import com.agilogy.kgraphql.executable.ExecutableDocumentSyntax
import com.agilogy.kgraphql.parser.parseGraphQlExecutableDocument
import com.agilogy.kgraphql.parser.parseGraphQlSchemaDocument
import com.agilogy.kgraphql.schema.EnumTypeDefinition
import com.agilogy.kgraphql.schema.EnumValueDefinition
import com.agilogy.kgraphql.schema.RootOperationTypeDefinition
import com.agilogy.kgraphql.schema.SchemaDefinition
import com.agilogy.kgraphql.schema.SchemaDocumentSyntax.Companion.graphQl
import kotlin.test.Test
import kotlin.test.fail
import me.alllex.parsus.parser.ParseError
import org.junit.jupiter.api.Assertions.assertEquals

class ParseGraphQlExecutableDocumentTest {

    @Test
    // 2.3 Operations
    fun example5() {
        val doc = """mutation { likeStory(storyID: 12345) { story { likeCount } } } """.trimIndent()
        val res = parseGraphQlExecutableDocument(doc).getOrFail()
        assertEquals(
            ExecutableDocumentSyntax.graphQl {
                executableDocumentOf(
                    mutation("likeStory"("storyID" to 12345.value)("story"("likeCount".field)))
                )
            },
            res,
        )
    }

    @Test
    // 2.3 Operations - Query shorthand
    fun example6() {
        val doc = """ { field } """.trimIndent()
        val res = parseGraphQlExecutableDocument(doc).getOrFail()
        assertEquals(
            ExecutableDocumentSyntax.graphQl { executableDocumentOf(query("field".field)) },
            res,
        )
    }

    @Test
    // 2.4 Selection Sets
    fun example7() {
        val doc = """ { id firstName lastName } """.trimIndent()
        val res = parseGraphQlExecutableDocument(doc).getOrFail()
        assertEquals(
            ExecutableDocumentSyntax.graphQl {
                executableDocumentOf(query("id".field, "firstName".field, "lastName".field))
            },
            res,
        )
    }

    @Test
    // 2.5 Fields
    fun example8() {
        val doc =
            """ { me { id firstName birthday { month day } friends { name } } } """.trimIndent()
        val res = parseGraphQlExecutableDocument(doc).getOrFail()
        assertEquals(
            ExecutableDocumentSyntax.graphQl {
                executableDocumentOf(
                    query(
                        "me"(
                            "id".field,
                            "firstName".field,
                            "birthday"("month".field, "day".field),
                            "friends"("name".field),
                        )
                    )
                )
            },
            res,
        )
    }

    @Test
    // 2.5 Fields
    fun example9() {
        val doc = """ { user(id: 4) { name } } """.trimIndent()
        val res = parseGraphQlExecutableDocument(doc).getOrFail()
        assertEquals(
            ExecutableDocumentSyntax.graphQl {
                executableDocumentOf(query("user"("id" to 4.value)("name".field)))
            },
            res,
        )
    }

    @Test
    // 2.6 Arguments
    fun example10() {
        val doc = """ { user(id: 4) { id name profilePic(size: 100) } } """.trimIndent()
        val res = parseGraphQlExecutableDocument(doc).getOrFail()
        assertEquals(
            ExecutableDocumentSyntax.graphQl {
                executableDocumentOf(
                    query(
                        "user"("id" to 4.value)(
                            "id".field,
                            "name".field,
                            "profilePic"("size" to 100.value),
                        )
                    )
                )
            },
            res,
        )
    }

    @Test
    // 2.6 Arguments
    fun example11() {
        val doc = """ { user(id: 4) { id name profilePic(size: 100, height: 50) } } """.trimIndent()
        val res = parseGraphQlExecutableDocument(doc).getOrFail()
        assertEquals(
            ExecutableDocumentSyntax.graphQl {
                executableDocumentOf(
                    query(
                        "user"("id" to 4.value)(
                            "id".field,
                            "name".field,
                            "profilePic"("size" to 100.value, "height" to 50.value),
                        )
                    )
                )
            },
            res,
        )
    }

    @Test
    // 2.7 Field Alias
    fun example15() {
        val doc =
            """
            { user(id: 4) { id name smallPic: profilePic(size: 64) bigPic: profilePic(size: 1024) } }
            """
                .trimIndent()
        val res = parseGraphQlExecutableDocument(doc).getOrFail()
        assertEquals(
            ExecutableDocumentSyntax.graphQl {
                executableDocumentOf(
                    query(
                        "user"("id" to 4.value)(
                            "id".field,
                            "name".field,
                            "profilePic".invoke("size" to 64.value).withAlias("smallPic"),
                            "profilePic"("size" to 1024.value).withAlias("bigPic"),
                        )
                    )
                )
            },
            res,
        )
    }

    @Test
    // 2.7 Field Alias
    fun example16() {
        val doc = """{ john: user(id: 4) { id name } }"""
        val res = parseGraphQlExecutableDocument(doc).getOrFail()
        assertEquals(
            ExecutableDocumentSyntax.graphQl {
                executableDocumentOf(
                    query("user"("id" to 4.value).withAlias("john")("id".field, "name".field))
                )
            },
            res,
        )
    }

    @Test
    // 2.8 Fragments
    fun example19() {
        val doc =
            """
            query withFragments {
              user(id: 4) { friends(first: 10) { ...friendFields } mutualFriends(first: 10) { ...friendFields } }
            }

            fragment friendFields on User { id name profilePic(size: 50) }
            """
                .trimIndent()

        val res = parseGraphQlExecutableDocument(doc).getOrFail()
        assertEquals(
            ExecutableDocumentSyntax.graphQl {
                executableDocumentOf(
                    query("withFragments")(
                        "user"("id" to 4.value)(
                            "friends"("first" to 10.value)("friendFields".fragmentSpread),
                            "mutualFriends"("first" to 10.value)("friendFields".fragmentSpread),
                        )
                    ),
                    "friendFields".on("User")(
                        "id".field,
                        "name".field,
                        "profilePic"("size" to 50.value),
                    ),
                )
            },
            res,
        )
    }

    @Test
    // 2.8 Fragments
    fun example20() {
        val doc =
            """
            query withNestedFragments {
              user(id: 4) { friends(first: 10) { ...friendFields } mutualFriends(first: 10) { ...friendFields } }
            }

            fragment friendFields on User { id name ...standardProfilePic }

            fragment standardProfilePic on User { profilePic(size: 50) }
            """
                .trimIndent()
        val res = parseGraphQlExecutableDocument(doc).getOrFail()
        assertEquals(
            ExecutableDocumentSyntax.graphQl {
                executableDocumentOf(
                    query("withNestedFragments")(
                        "user"("id" to 4.value)(
                            "friends"("first" to 10.value)("friendFields".fragmentSpread),
                            "mutualFriends"("first" to 10.value)("friendFields".fragmentSpread),
                        )
                    ),
                    "friendFields".on("User")(
                        "id".field,
                        "name".field,
                        "standardProfilePic".fragmentSpread,
                    ),
                    "standardProfilePic".on("User")("profilePic"("size" to 50.value)),
                )
            },
            res,
        )
    }

    @Test
    // 2.8.1 Fragments https://spec.graphql.org/October2021/#example-80138
    fun example21() {
        val doc =
            """
            query FragmentTyping {
              profiles(handles: ["john", "coca-cola"]) { handle ...userFragment ...pageFragment }
            }

            fragment userFragment on User { friends { count } }

            fragment pageFragment on Page { likers { count } }
            """
                .trimIndent()
        val res = parseGraphQlExecutableDocument(doc).getOrFail()
        assertEquals(
            ExecutableDocumentSyntax.graphQl {
                executableDocumentOf(
                    query("FragmentTyping")(
                        "profiles"("handles" to listOf("john".value, "coca-cola".value).value)(
                            "handle".field,
                            "userFragment".fragmentSpread,
                            "pageFragment".fragmentSpread,
                        )
                    ),
                    "userFragment".on("User")("friends"("count".field)),
                    "pageFragment".on("Page")("likers"("count".field)),
                )
            },
            res,
        )
    }

    @Test
    // 2.8.2 Inline Fragments https://spec.graphql.org/October2021/#example-10b94
    fun example23() {
        val doc =
            """
            query inlineFragmentTyping {
              profiles(handles: ["john", "coca-cola"]) {
                handle
                ... on User { friends { count } }
                ... on Page { likers { count } }
              }
            }
            """
                .trimIndent()
        val res = parseGraphQlExecutableDocument(doc).getOrFail()
        assertEquals(
            ExecutableDocumentSyntax.graphQl {
                executableDocumentOf(
                    query("inlineFragmentTyping")(
                        "profiles"("handles" to listOf("john".value, "coca-cola".value).value)(
                            "handle".field,
                            spread.on("User")("friends"("count".field)),
                            spread.on("Page")("likers"("count".field)),
                        )
                    )
                )
            },
            res,
        )
    }

    @Test
    // 2.8.2 Inline Fragments https://spec.graphql.org/October2021/#example-77377
    fun example24() {
        val doc =
            $$"""
            query inlineFragmentNoType($expandedInfo: Boolean) {
              user(handle: "john") {
                id
                name
                ... @include(if: $expandedInfo) { firstName lastName birthday }
              }
            }
            """
                .trimIndent()
        val res = parseGraphQlExecutableDocument(doc).getOrFail()
        assertEquals(
            ExecutableDocumentSyntax.graphQl {
                executableDocumentOf(
                    query("inlineFragmentNoType"("expandedInfo".variable("Boolean".type)))(
                        "user"("handle" to "john".value)(
                            "id".field,
                            "name".field,
                            spread("include".directive("if" to "expandedInfo".variable))(
                                "firstName".field,
                                "lastName".field,
                                "birthday".field,
                            ),
                        )
                    )
                )
            },
            res,
        )
    }

    @Test
    // 2.9.4 String Value https://spec.graphql.org/October2021/#example-fe73f
    fun example25() {
        val doc1 =
            """
            mutation {
              sendEmail(message: ""${'"'}
                Hello,
                  World!

                Yours,
                  GraphQL.
              ""${'"'})
            }
            """
                .trimIndent()
        val doc2 = """mutation { sendEmail(message: "Hello,\n  World!\n\nYours,\n  GraphQL.") }"""
        val res1 = parseGraphQlExecutableDocument(doc1).getOrFail()
        val res2 = parseGraphQlExecutableDocument(doc2).getOrFail()
        assertEquals(res2, res1)
    }

    @Test
    // 2.9.5 Null Value https://spec.graphql.org/October2021/#example-1c7eb
    fun example29() {
        val doc = """{ field(arg: null) field }"""
        val res = parseGraphQlExecutableDocument(doc).getOrFail()
        assertEquals(
            ExecutableDocumentSyntax.graphQl {
                executableDocumentOf(query("field"("arg" to null.value), "field".field))
            },
            res,
        )
    }

    @Test
    // 2.9.8 Input Object Values https://spec.graphql.org/October2021/#sec-Input-Object-Values
    fun example30() {
        val expected =
            ExecutableDocumentSyntax.graphQl {
                executableDocumentOf(
                    query(
                        "nearestThing"(
                            "location" to objectValue("lon" to 12.43.value, "lat" to -53.211.value)
                        )
                    )
                )
            }
        assertEquals(
            expected,
            parseGraphQlExecutableDocument(
                    """ { nearestThing(location: { lon: 12.43, lat: -53.211 }) } """.trimIndent()
                )
                .getOrFail(),
        )
        assertEquals(
            expected,
            parseGraphQlExecutableDocument(
                    """ { nearestThing(location: { lat: -53.211 lon: 12.43 }) } """.trimIndent()
                )
                .getOrFail(),
        )
    }

    @Test
    // 2.10 Variables
    // https://spec.graphql.org/October2021/#example-7f690
    fun example32() {
        val doc =
            $$"""
            query getProfile($devicePicSize: Int) {
              user(id: 4) { id name profilePic(size: $devicePicSize) }
             }
            """
                .trimIndent()
        val res = parseGraphQlExecutableDocument(doc).getOrFail()
        assertEquals(
            ExecutableDocumentSyntax.graphQl {
                executableDocumentOf(
                    query("getProfile"("devicePicSize".variable("Int".type)))(
                        "user"("id" to 4.value)(
                            "id".field,
                            "name".field,
                            "profilePic"("size" to "devicePicSize".variable),
                        )
                    )
                )
            },
            res,
        )
    }

    @Test
    // 2.12 Directives https://spec.graphql.org/October2021/#example-2a4f9
    fun example34() {
        val doc =
            """
            type Person @addExternalFields(source: "profiles") @excludeField(name: "photo") { name: String } 
            """
                .trimIndent()
        val res = parseGraphQlSchemaDocument(doc).getOrFail()
        assertEquals(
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
        assertEquals(expected, res)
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
        assertEquals(expected, res)
    }

    private fun <A> Either<ParseError, A>.getOrFail() = getOrElse {
        fail("Failed to parse document at ${it.offset}: $it")
    }
}
