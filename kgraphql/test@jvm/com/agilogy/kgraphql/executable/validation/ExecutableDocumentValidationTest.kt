package com.agilogy.kgraphql.executable.validation

import arrow.core.Either
import arrow.core.NonEmptyList
import arrow.core.getOrElse
import arrow.core.left
import arrow.core.nonEmptyListOf
import arrow.core.toNonEmptyListOrThrow
import com.agilogy.kgraphql.common.Name
import com.agilogy.kgraphql.common.OperationType
import com.agilogy.kgraphql.common.Path.Companion.root
import com.agilogy.kgraphql.common.name
import com.agilogy.kgraphql.executable.parseGraphQlExecutableDocument
import com.agilogy.kgraphql.schema.InterfaceTypeDefinition
import com.agilogy.kgraphql.schema.ObjectTypeDefinition
import com.agilogy.kgraphql.schema.SchemaDocument
import com.agilogy.kgraphql.schema.UnionTypeDefinition
import com.agilogy.kgraphql.schema.parseGraphQlSchemaDocument
import com.agilogy.kpc.ParseResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.fail

class ExecutableDocumentValidationTest {

    val schema: SchemaDocument =
        parseGraphQlSchemaDocument(this.javaClass.getResource("example101.graphql")!!.readText())
            .getOrElse {
                throw IllegalArgumentException("Failed to parse example schema:\n${it.show()}")
            }

    val dog: ObjectTypeDefinition = schema.type(Name("Dog"))!!.castOrThrow()
    val pet: InterfaceTypeDefinition = schema.type(Name("Pet"))!!.castOrThrow()
    val catOrDog: UnionTypeDefinition = schema.type(Name("CatOrDog"))!!.castOrThrow()

    // 5.2 Operations

    // 5.2.1 Named Operation Definitions

    // 5.2.1.1 Operation Name Uniqueness
    // https://spec.graphql.org/October2021/#sec-Operation-Name-Uniqueness

    @Test
    fun example103() =
        assertEquals(
            Unit,
            parseAndValidate(
                    schema,
                    """
                    query getDogName { dog { name } }
                    query getOwnerName { dog { owner { name } } }
                    """
                        .trimIndent(),
                )
                .getOrFail(),
        )

    @Test
    fun counterExample104() {
        val doc =
            parse(
                schema,
                """
                query getName { dog { name } }
                query getName { dog { owner { name } } }
                """
                    .trimIndent(),
            )
        val name = Name("getName")
        val operations = doc.operations.toNonEmptyListOrThrow()
        assertEquals(leftNel(DuplicateOperationName(name)), doc.validate())
    }

    @Test
    fun counterExample105() {
        val doc =
            parse(
                schema,
                """
                query dogOperation { dog { name } }
                mutation dogOperation { mutateDog { id } }
                """
                    .trimIndent(),
            )
        val name = Name("dogOperation")
        assertEquals(
            leftNel(DuplicateOperationName(name), UnsupportedOperation(OperationType.MUTATION)),
            doc.validate(),
        )
    }

    // 5.2.2 Anonymous Operation Definitions

    // 5.2.2.1 Lone Anonymous Operation
    // https://spec.graphql.org/October2021/#sec-Lone-Anonymous-Operation

    @Test
    fun example106() = parseAndValidate(schema, """ { dog { name } } """.trimIndent()).getOrFail()

    @Test
    fun counterExample107() {
        val doc =
            parse(
                schema,
                """
                { dog { name } }
                query getName { dog { owner { name } } }
                """
                    .trimIndent(),
            )
        assertEquals(leftNel(AnonymousNotSingleOperation), doc.validate())
    }

    // 5.2.3 https://spec.graphql.org/October2021/#sec-Subscription-Operation-Definitions

    // TODO

    // 5.3 Fields

    // 5.3.1 Field Selections
    // https://spec.graphql.org/September2025/#sec-Field-Selections

    @Test
    fun counterExample121Oct2025() {
        val doc =
            parse(
                schema,
                """
                fragment fieldNotDefined on Dog { meowVolume }
                fragment aliasedLyingFieldTargetNotDefined on Dog { barkVolume: kawVolume }
                """
                    .trimIndent(),
            )
        assertEquals(
            leftNel(
                FieldDoesNotExist(
                    root / "fieldNotDefined" / "meowVolume",
                    dog.name,
                    "meowVolume".name,
                ),
                FieldDoesNotExist(
                    root / "aliasedLyingFieldTargetNotDefined" / "barkVolume",
                    dog.name,
                    "kawVolume".name,
                ),
            ),
            doc.validate(),
        )
    }

    @Test
    fun example122Oct2025() {
        parse(schema, """ fragment interfaceFieldSelection on Pet { name } """)
            .validate()
            .getOrFail()
    }

    @Test
    fun counterExample123Oct2025() {
        assertEquals(
            leftNel(
                FieldDoesNotExist(
                    root / "definedOnImplementersButNotInterface" / "nickname",
                    pet.name,
                    "nickname".name,
                )
            ),
            parse(schema, """fragment definedOnImplementersButNotInterface on Pet { nickname }""")
                .validate(),
        )
    }

    @Test
    fun counterExample124Oct2025WithoutIntrospection() {
        parse(
                schema,
                """
                fragment inDirectFieldSelectionOnUnion on CatOrDog {
                  ... on Pet { name }
                  ... on Dog { barkVolume }
                }
                """
                    .trimIndent(),
            )
            .validate()
            .getOrFail()
    }

    @Test
    fun counterExample125Oct2025() {
        assertEquals(
            leftNel(
                FieldDoesNotExist(
                    root / "directFieldSelectionOnUnion" / "name",
                    catOrDog.name,
                    "name".name,
                ),
                FieldDoesNotExist(
                    root / "directFieldSelectionOnUnion" / "barkVolume",
                    catOrDog.name,
                    "barkVolume".name,
                ),
            ),
            parse(
                    schema,
                    """ fragment directFieldSelectionOnUnion on CatOrDog { name barkVolume } """,
                )
                .validate(),
        )
    }

    // 5.3.2 Field Selection Merging
    // https://spec.graphql.org/September2025/#sec-Field-Selection-Merging

    // TODO

    // 5.3.3 Leaf Field Selections
    // https://spec.graphql.org/October2021/#sec-Leaf-Field-Selections

    // TODO

    // 5.4 Arguments
    // https://spec.graphql.org/October2021/#sec-Validation.Arguments

    // TODO: From here on

    fun <E, A> Either<E, A>.getOrFail() = getOrElse { fail("Expected Right but got $it") }
}

private fun parse(schema: SchemaDocument, document: String) =
    parseGraphQlExecutableDocument(schema, document).getOrFail()

private fun parseAndValidate(schema: SchemaDocument, document: String) =
    parseGraphQlExecutableDocument(schema, document).getOrFail().validate()

private fun <A> Either<ParseResult.Error, A>.getOrFail() = getOrElse {
    fail("Failed to parse document:\n${it.show()}")
}

@Suppress("UNCHECKED_CAST") fun <A> Any.castOrThrow(): A = this as A

fun <Error> leftNel(
    errorsHead: Error,
    vararg errorsTail: Error,
): Either<NonEmptyList<Error>, Nothing> = nonEmptyListOf(errorsHead, *errorsTail).left()
