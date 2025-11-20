package com.agilogy.kgraphql.executable.validation

import arrow.core.Either
import arrow.core.getOrElse
import arrow.core.toNonEmptyListOrThrow
import com.agilogy.kgraphql.common.Name
import com.agilogy.kgraphql.common.OperationType
import com.agilogy.kgraphql.common.Path.Companion.root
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

    val schema =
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
        context(schema) {
            assertEquals(
                emptyList(),
                parseAndValidate(
                    """
                    query getDogName { dog { name } }
                    query getOwnerName { dog { owner { name } } }
                    """
                        .trimIndent()
                ),
            )
        }

    @Test
    fun counterExample104() =
        context(schema) {
            val doc =
                parse(
                    """
                    query getName { dog { name } }
                    query getName { dog { owner { name } } }
                    """
                        .trimIndent()
                )
            val name = Name("getName")
            val operations = doc.operations.toNonEmptyListOrThrow()
            assertEquals(listOf(DuplicateOperationName(name, operations)), doc.validate())
        }

    @Test
    fun counterExample105() =
        context(schema) {
            val doc =
                parse(
                    """
                    query dogOperation { dog { name } }
                    mutation dogOperation { mutateDog { id } }
                    """
                        .trimIndent()
                )
            val name = Name("dogOperation")
            val operations = doc.operations.toNonEmptyListOrThrow()
            assertEquals(
                listOf(
                    DuplicateOperationName(name, operations),
                    UnsupportedOperation(OperationType.MUTATION),
                ),
                doc.validate(),
            )
        }

    // 5.2.2 Anonymous Operation Definitions

    // 5.2.2.1 Lone Anonymous Operation
    // https://spec.graphql.org/October2021/#sec-Lone-Anonymous-Operation

    @Test
    fun example106() =
        context(schema) {
            assertEquals(emptyList(), parseAndValidate(""" { dog { name } } """.trimIndent()))
        }

    @Test
    fun counterExample107() =
        context(schema) {
            val doc =
                parse(
                    """
                    { dog { name } }
                    query getName { dog { owner { name } } }
                    """
                        .trimIndent()
                )
            assertEquals(listOf(AnonymousNotSingleOperation), doc.validate())
        }

    // 5.2.3 https://spec.graphql.org/October2021/#sec-Subscription-Operation-Definitions

    // TODO

    // 5.3 Fields

    // 5.3.1 Field Selections
    // https://spec.graphql.org/September2025/#sec-Field-Selections

    @Test
    fun counterExample121Oct2025() =
        context(schema) {
            val doc =
                parse(
                    """
                    fragment fieldNotDefined on Dog { meowVolume }
                    fragment aliasedLyingFieldTargetNotDefined on Dog { barkVolume: kawVolume }
                    """
                        .trimIndent()
                )
            assertEquals(
                listOf(
                    FieldDoesNotExist(root / "fieldNotDefined" / "meowVolume", dog),
                    FieldDoesNotExist(root / "aliasedLyingFieldTargetNotDefined" / "kawVolume", dog),
                ),
                doc.validate(),
            )
        }

    @Test
    fun example122Oct2025() =
        context(schema) {
            assertEquals(
                emptyList(),
                parse(""" fragment interfaceFieldSelection on Pet { name } """).validate(),
            )
        }

    @Test
    fun counterExample123Oct2025() =
        context(schema) {
            assertEquals(
                listOf(
                    FieldDoesNotExist(
                        root / "definedOnImplementersButNotInterface" / "nickname",
                        pet,
                    )
                ),
                parse("""fragment definedOnImplementersButNotInterface on Pet { nickname }""")
                    .validate(),
            )
        }

    @Test
    fun counterExample124Oct2025WithoutIntrospection() =
        context(schema) {
            assertEquals(
                emptyList(),
                parse(
                        """
                        fragment inDirectFieldSelectionOnUnion on CatOrDog {
                          ... on Pet { name }
                          ... on Dog { barkVolume }
                        }
                        """
                            .trimIndent()
                    )
                    .validate(),
            )
        }

    @Test
    fun counterExample125Oct2025() =
        context(schema) {
            assertEquals(
                listOf(
                    FieldDoesNotExist(root / "directFieldSelectionOnUnion" / "name", catOrDog),
                    FieldDoesNotExist(root / "directFieldSelectionOnUnion" / "barkVolume", catOrDog),
                ),
                parse(""" fragment directFieldSelectionOnUnion on CatOrDog { name barkVolume } """)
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
}

private fun parse(document: String) = parseGraphQlExecutableDocument(document).getOrFail()

context(_: SchemaDocument)
private fun parseAndValidate(document: String) =
    parseGraphQlExecutableDocument(document).getOrFail().validate()

private fun <A> Either<ParseResult.Error, A>.getOrFail() = getOrElse {
    fail("Failed to parse document:\n${it.show()}")
}

@Suppress("UNCHECKED_CAST") fun <A> Any.castOrThrow(): A = this as A
