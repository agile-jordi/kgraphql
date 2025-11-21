package com.agilogy.kgraphql.executable

import arrow.core.Either
import arrow.core.getOrElse
import com.agilogy.kgraphql.executable.ExecutableDocumentSyntax.Companion.graphQl
import com.agilogy.kgraphql.schema.SchemaDocument
import com.agilogy.kgraphql.schema.SchemaDocumentSyntax
import com.agilogy.kgraphql.schema.parseGraphQlSchemaDocument
import com.agilogy.kpc.ParseResult
import kotlin.test.Test
import kotlin.test.fail
import org.junit.jupiter.api.Assertions

// https://spec.graphql.org/October2021

// 2. Language
// https://spec.graphql.org/October2021/#sec-Language

class ParseGraphQlExecutableDocumentTest {

    private val schemaDocument = SchemaDocument(emptyList())

    @Test
    // 2.3 Operations
    // https://spec.graphql.org/October2021/#example-ed6a8
    fun example5() {
        val doc = """mutation { likeStory(storyID: 12345) { story { likeCount } } } """.trimIndent()
        val res = parseGraphQlExecutableDocument(schemaDocument, doc).getOrFail()
        Assertions.assertEquals(
            graphQl {
                executableDocumentOf(
                    schemaDocument,
                    mutation("likeStory"("storyID" to 12345.value)("story"("likeCount".field))),
                )
            },
            res,
        )
    }

    @Test
    // 2.3 Operations - Query shorthand
    // https://spec.graphql.org/October2021/#example-63b18
    fun example6() {
        val doc = """ { field } """.trimIndent()
        val res = parseGraphQlExecutableDocument(schemaDocument, doc).getOrFail()
        Assertions.assertEquals(
            graphQl { executableDocumentOf(schemaDocument, query("field".field)) },
            res,
        )
    }

    @Test
    // 2.4 Selection Sets
    // https://spec.graphql.org/October2021/#example-21649
    fun example7() {
        val doc = """ { id firstName lastName } """.trimIndent()
        val res = parseGraphQlExecutableDocument(schemaDocument, doc).getOrFail()
        Assertions.assertEquals(
            graphQl {
                executableDocumentOf(
                    schemaDocument,
                    query("id".field, "firstName".field, "lastName".field),
                )
            },
            res,
        )
    }

    @Test
    // 2.5 Fields
    // https://spec.graphql.org/October2021/#example-100a3
    fun example8() {
        val doc =
            """ { me { id firstName birthday { month day } friends { name } } } """.trimIndent()
        val res = parseGraphQlExecutableDocument(schemaDocument, doc).getOrFail()
        Assertions.assertEquals(
            graphQl {
                executableDocumentOf(
                    schemaDocument,
                    query(
                        "me"(
                            "id".field,
                            "firstName".field,
                            "birthday"("month".field, "day".field),
                            "friends"("name".field),
                        )
                    ),
                )
            },
            res,
        )
    }

    @Test
    // 2.5 Fields
    // https://spec.graphql.org/October2021/#example-e1984
    fun example9() {
        val doc = """ { user(id: 4) { name } } """.trimIndent()
        val res = parseGraphQlExecutableDocument(schemaDocument, doc).getOrFail()
        Assertions.assertEquals(
            graphQl {
                executableDocumentOf(schemaDocument, query("user"("id" to 4.value)("name".field)))
            },
            res,
        )
    }

    @Test
    // 2.6 Arguments
    // https://spec.graphql.org/October2021/#example-1a865
    fun example10() {
        val doc = """ { user(id: 4) { id name profilePic(size: 100) } } """.trimIndent()
        val res = parseGraphQlExecutableDocument(schemaDocument, doc).getOrFail()
        Assertions.assertEquals(
            graphQl {
                executableDocumentOf(
                    schemaDocument,
                    query(
                        "user"("id" to 4.value)(
                            "id".field,
                            "name".field,
                            "profilePic"("size" to 100.value),
                        )
                    ),
                )
            },
            res,
        )
    }

    @Test
    // 2.6 Arguments
    // https://spec.graphql.org/October2021/#example-34b2d
    fun example11() {
        val doc = """ { user(id: 4) { id name profilePic(size: 100, height: 50) } } """.trimIndent()
        val res = parseGraphQlExecutableDocument(schemaDocument, doc).getOrFail()
        Assertions.assertEquals(
            graphQl {
                executableDocumentOf(
                    schemaDocument,
                    query(
                        "user"("id" to 4.value)(
                            "id".field,
                            "name".field,
                            "profilePic"("size" to 100.value, "height" to 50.value),
                        )
                    ),
                )
            },
            res,
        )
    }

    @Test
    // 2.7 Field Alias
    // https://spec.graphql.org/October2021/#example-6e98a
    fun example15() {
        val doc =
            """
            { user(id: 4) { id name smallPic: profilePic(size: 64) bigPic: profilePic(size: 1024) } }
            """
                .trimIndent()
        val res = parseGraphQlExecutableDocument(schemaDocument, doc).getOrFail()
        Assertions.assertEquals(
            graphQl {
                executableDocumentOf(
                    schemaDocument,
                    query(
                        "user"("id" to 4.value)(
                            "id".field,
                            "name".field,
                            "profilePic".invoke("size" to 64.value).withAlias("smallPic"),
                            "profilePic"("size" to 1024.value).withAlias("bigPic"),
                        )
                    ),
                )
            },
            res,
        )
    }

    @Test
    // 2.7 Field Alias
    // https://spec.graphql.org/October2021/#example-27d2f
    fun example16() {
        val doc = """{ john: user(id: 4) { id name } }"""
        val res = parseGraphQlExecutableDocument(schemaDocument, doc).getOrFail()
        Assertions.assertEquals(
            graphQl {
                executableDocumentOf(
                    schemaDocument,
                    query("user"("id" to 4.value).withAlias("john")("id".field, "name".field)),
                )
            },
            res,
        )
    }

    @Test
    // 2.8 Fragments
    // https://spec.graphql.org/October2021/#example-72b4e
    fun example19() {
        val doc =
            """
            query withFragments {
              user(id: 4) { friends(first: 10) { ...friendFields } mutualFriends(first: 10) { ...friendFields } }
            }

            fragment friendFields on User { id name profilePic(size: 50) }
            """
                .trimIndent()

        val res = parseGraphQlExecutableDocument(schemaDocument, doc).getOrFail()
        Assertions.assertEquals(
            graphQl {
                executableDocumentOf(
                    schemaDocument,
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
    // https://spec.graphql.org/October2021/#example-fb6c3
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
        val res = parseGraphQlExecutableDocument(schemaDocument, doc).getOrFail()
        Assertions.assertEquals(
            graphQl {
                executableDocumentOf(
                    schemaDocument,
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
    // https://spec.graphql.org/October2021/#example-80138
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
        val res = parseGraphQlExecutableDocument(schemaDocument, doc).getOrFail()
        Assertions.assertEquals(
            graphQl {
                executableDocumentOf(
                    schemaDocument,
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
    // https://spec.graphql.org/October2021/#example-10b94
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
        val res = parseGraphQlExecutableDocument(schemaDocument, doc).getOrFail()
        Assertions.assertEquals(
            graphQl {
                executableDocumentOf(
                    schemaDocument,
                    query("inlineFragmentTyping")(
                        "profiles"("handles" to listOf("john".value, "coca-cola".value).value)(
                            "handle".field,
                            spread.on("User")("friends"("count".field)),
                            spread.on("Page")("likers"("count".field)),
                        )
                    ),
                )
            },
            res,
        )
    }

    @Test
    // 2.8.2 Inline Fragments https://spec.graphql.org/October2021/#example-77377
    // https://spec.graphql.org/October2021/#example-77377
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
        val res = parseGraphQlExecutableDocument(schemaDocument, doc).getOrFail()
        Assertions.assertEquals(
            graphQl {
                executableDocumentOf(
                    schemaDocument,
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
                    ),
                )
            },
            res,
        )
    }

    @Test
    // 2.9.4 String Value https://spec.graphql.org/October2021/#example-fe73f
    // https://spec.graphql.org/October2021/#example-fe73f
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
        val res1 = parseGraphQlExecutableDocument(schemaDocument, doc1).getOrFail()
        val res2 = parseGraphQlExecutableDocument(schemaDocument, doc2).getOrFail()
        Assertions.assertEquals(res2, res1)
    }

    @Test
    // 2.9.5 Null Value https://spec.graphql.org/October2021/#example-1c7eb
    // https://spec.graphql.org/October2021/#example-1c7eb
    fun example29() {
        val doc = """{ field(arg: null) field }"""
        val res = parseGraphQlExecutableDocument(schemaDocument, doc).getOrFail()
        Assertions.assertEquals(
            graphQl {
                executableDocumentOf(
                    schemaDocument,
                    query("field"("arg" to null.value), "field".field),
                )
            },
            res,
        )
    }

    @Test
    // 2.9.8 Input Object Values https://spec.graphql.org/October2021/#sec-Input-Object-Values
    // https://spec.graphql.org/October2021/#example-09646
    fun example30() {
        val expected = graphQl {
            executableDocumentOf(
                schemaDocument,
                query(
                    "nearestThing"(
                        "location" to objectValue("lon" to 12.43.value, "lat" to -53.211.value)
                    )
                ),
            )
        }
        Assertions.assertEquals(
            expected,
            parseGraphQlExecutableDocument(
                    schemaDocument,
                    """ { nearestThing(location: { lon: 12.43, lat: -53.211 }) } """.trimIndent(),
                )
                .getOrFail(),
        )
        Assertions.assertEquals(
            expected,
            parseGraphQlExecutableDocument(
                    schemaDocument,
                    """ { nearestThing(location: { lat: -53.211 lon: 12.43 }) } """.trimIndent(),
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
        val res = parseGraphQlExecutableDocument(schemaDocument, doc).getOrFail()
        Assertions.assertEquals(
            graphQl {
                executableDocumentOf(
                    schemaDocument,
                    query("getProfile"("devicePicSize".variable("Int".type)))(
                        "user"("id" to 4.value)(
                            "id".field,
                            "name".field,
                            "profilePic"("size" to "devicePicSize".variable),
                        )
                    ),
                )
            },
            res,
        )
    }

    private fun <A> Either<ParseResult.Error, A>.getOrFail() = getOrElse {
        fail("Failed to parse document:\n${it.show()}")
    }

    @Test
    // 2.12 Directives
    // https://spec.graphql.org/October2021/#example-2a4f9
    fun example34() {
        val doc =
            """
            type Person @addExternalFields(source: "profiles") @excludeField(name: "photo") { name: String } 
            """
                .trimIndent()
        val res = parseGraphQlSchemaDocument(doc).getOrFail()
        Assertions.assertEquals(
            SchemaDocumentSyntax.graphQl {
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
}
