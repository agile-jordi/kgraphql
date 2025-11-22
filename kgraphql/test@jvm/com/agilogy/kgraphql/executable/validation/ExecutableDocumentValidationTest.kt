package com.agilogy.kgraphql.executable.validation

import arrow.core.Either
import arrow.core.EitherNel
import arrow.core.NonEmptyList
import arrow.core.getOrElse
import arrow.core.left
import arrow.core.nonEmptyListOf
import arrow.core.right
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

    // 5.1.1 Executable Definitions
    // https://spec.graphql.org/September2025/#sec-Executable-Definitions
    // Enforced by type system

    // 5.2 Operations
    // https://spec.graphql.org/September2025/#sec-Validation.Operations

    // 5.2.1 All Operations Definitions
    // https://spec.graphql.org/September2025/#sec-All-Operation-Definitions

    // 5.2.1.1 Operation Type Existence
    // https://spec.graphql.org/September2025/#sec-Operation-Type-Existence

    @Test
    fun example107_109_2025() {
        val schema = parseGraphQlSchemaDocument("""type Query { hello: String }""").getOrFail()
        assertEquals(Unit.right(), """query { hello }""".validate(schema))
        assertEquals(
            leftNel(UnsupportedOperation(OperationType.MUTATION)),
            """mutation goodbyeMutation { goodbye }""".validate(schema),
        )
    }

    // 5.2.2 Named Operation Definitions
    // https://spec.graphql.org/September2025/#sec-Named-Operation-Definitions

    // 5.2.1.1 Operation Name Uniqueness
    // https://spec.graphql.org/September2025/#sec-Operation-Name-Uniqueness

    @Test
    fun example110_2025() =
        assertEquals(
            Unit.right(),
            """
            query getDogName { dog { name } }
            query getOwnerName { dog { owner { name } } }
            """
                .trimIndent()
                .validate(),
        )

    @Test
    fun counterExample111_2025() {
        val name = Name("getName")
        assertEquals(
            leftNel(DuplicateOperationName(name)),
            """
            query getName { dog { name } }
            query getName { dog { owner { name } } }
            """
                .trimIndent()
                .validate(),
        )
    }

    @Test
    fun counterExample112_2025() {
        val name = Name("dogOperation")
        assertEquals(
            leftNel(DuplicateOperationName(name), UnsupportedOperation(OperationType.MUTATION)),
            """
            query dogOperation { dog { name } }
            mutation dogOperation { mutateDog { id } }
            """
                .trimIndent()
                .validate(),
        )
    }

    // 5.2.3 Anonymous Operation Definitions
    // https://spec.graphql.org/September2025/#sec-Anonymous-Operation-Definitions

    // 5.2.3.1 Lone Anonymous Operation
    // https://spec.graphql.org/September2025/#sec-Lone-Anonymous-Operation

    @Test fun example113_2025() = """ { dog { name } } """.trimIndent().validate().getOrFail()

    @Test
    fun counterExample114_2025() {
        assertEquals(
            leftNel(AnonymousNotSingleOperation),
            """
            { dog { name } }
            query getName { dog { owner { name } } }
            """
                .trimIndent()
                .validate(),
        )
    }

    // 5.2.4 Subscription Operation Definitions
    // https://spec.graphql.org/September2025/#sec-Subscription-Operation-Definitions
    // TODO

    // 5.3 Fields
    // https://spec.graphql.org/September2025/#sec-Validation.Fields

    // 5.3.1 Field Selections
    // https://spec.graphql.org/September2025/#sec-Field-Selections

    @Test
    fun counterExample121_2025() {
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
            """
            fragment fieldNotDefined on Dog { meowVolume }
            fragment aliasedLyingFieldTargetNotDefined on Dog { barkVolume: kawVolume }
            """
                .trimIndent()
                .validate(),
        )
    }

    @Test
    fun example122_2025() {
        """ fragment interfaceFieldSelection on Pet { name } """.validate().getOrFail()
    }

    @Test
    fun counterExample123_2025() {
        assertEquals(
            leftNel(
                FieldDoesNotExist(
                    root / "definedOnImplementersButNotInterface" / "nickname",
                    pet.name,
                    "nickname".name,
                )
            ),
            """fragment definedOnImplementersButNotInterface on Pet { nickname }""".validate(),
        )
    }

    @Test
    fun counterExample124_2025WithoutIntrospection() {
        """
        fragment inDirectFieldSelectionOnUnion on CatOrDog {
          ... on Pet { name }
          ... on Dog { barkVolume }
        }
        """
            .trimIndent()
            .validate()
            .getOrFail()
    }

    @Test
    fun counterExample125_2025() {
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
            """ fragment directFieldSelectionOnUnion on CatOrDog { name barkVolume } """.validate(),
        )
    }

    // 5.3.2 Field Selection Merging
    // https://spec.graphql.org/September2025/#sec-Field-Selection-Merging

    @Test
    fun example126_2025() =
        """
        fragment mergeIdenticalFields on Dog { name name }
        fragment mergeIdenticalAliasesAndFields on Dog { otherName: name otherName: name }
        """
            .trimIndent()
            .validate()
            .getOrFail()

    @Test
    fun counterExample127_2025() {
        assertEquals(
            leftNel(ConflictingMarges(root / "name", nonEmptyListOf("name".name, "nickname".name))),
            """
            fragment conflictingBecauseAlias on Dog { name: nickname name }
            """
                .trimIndent()
                .validate(),
        )
    }

    // 5.3.3 Leaf Field Selections
    // https://spec.graphql.org/October2021/#sec-Leaf-Field-Selections

    // TODO

    // 5.4 Arguments
    // https://spec.graphql.org/September2025/#sec-Validation.Arguments

    // 5.4.1 Argument Names
    // https://spec.graphql.org/September2025/#sec-Argument-Names

    // TODO

    // 5.4.2 Argument Uniqueness
    // https://spec.graphql.org/September2025/#sec-Argument-Uniqueness

    // TODO

    // 5.4.3 Required Arguments
    // https://spec.graphql.org/September2025/#sec-Required-Arguments

    // 5.5 Fragments
    // https://spec.graphql.org/September2025/#sec-Validation.Fragments

    // 5.5.1 Fragment Declarations
    // https://spec.graphql.org/September2025/#sec-Fragment-Declarations

    // 5.5.1.1 Fragment Name Uniqueness
    // https://spec.graphql.org/September2025/#sec-Fragment-Name-Uniqueness

    // TODO

    // 5.5.1.2 Fragment Spread Type Existence
    // https://spec.graphql.org/September2025/#sec-Fragment-Spread-Type-Existence

    // TODO

    // 5.5.1.3 Fragments on Object, Interface or Union Types
    // https://spec.graphql.org/September2025/#sec-Fragments-on-Object-Interface-or-Union-Types

    // TODO

    // 5.5.1.4 Fragments Must Be Used
    // https://spec.graphql.org/September2025/#sec-Fragments-Must-Be-Used

    // TODO

    // 5.5.2 Fragment Spreads
    // https://spec.graphql.org/September2025/#sec-Fragment-Spreads

    // TODO

    // 5.5.2.1 Fragment Spread Target Defined
    // https://spec.graphql.org/September2025/#sec-Fragment-Spread-Target-Defined

    // TODO

    // 5.5.2.2 Fragment Spreads Must Not Form Cycles
    // https://spec.graphql.org/September2025/#sec-Fragment-Spreads-Must-Not-Form-Cycles

    // TODO

    // 5.5.2.3 Fragment Spread Is Possible
    // https://spec.graphql.org/September2025/#sec-Fragment-Spread-Is-Possible

    // 5.5.2.3.1 Object Spreads in Object Scope
    // https://spec.graphql.org/September2025/#sec-Object-Spreads-in-Object-Scope

    // TODO

    // 5.5.2.3.2 Abstract Spreads in Object Scope
    // https://spec.graphql.org/September2025/#sec-Abstract-Spreads-in-Object-Scope

    // TODO

    // 5.5.2.3.3 Object Spreads in Abstract Scope
    // https://spec.graphql.org/September2025/#sec-Object-Spreads-in-Abstract-Scope

    // TODO

    // 5.5.2.3.4 Abstract Spreads in Abstract Scope
    // https://spec.graphql.org/September2025/#sec-Abstract-Spreads-in-Abstract-Scope

    // TODO

    // 5.6 Values
    // https://spec.graphql.org/September2025/#sec-Values

    // 5.6.1 Values of Correct Type
    // https://spec.graphql.org/September2025/#sec-Values-of-Correct-Type

    // TODO

    // 5.6.2 Input Object Field Names
    // https://spec.graphql.org/September2025/#sec-Input-Object-Field-Names

    // TODO

    // 5.6.3 Input Object Field Uniqueness
    // https://spec.graphql.org/September2025/#sec-Input-Object-Field-Uniqueness

    // TODO

    // 5.6.4 Input Object Required Fields
    // https://spec.graphql.org/September2025/#sec-Input-Object-Required-Fields

    // 5.7 Directives
    // https://spec.graphql.org/September2025/#sec-Validation.Directives

    // 5.7.1 Directives Are Defined
    // https://spec.graphql.org/September2025/#sec-Directives-Are-Defined

    // TODO

    // 5.7.2 Directives Are in Valid Locations
    // https://spec.graphql.org/September2025/#sec-Directives-Are-in-Valid-Locations

    // TODO

    // 5.7.3 Directives Are Unique per Location
    // https://spec.graphql.org/September2025/#sec-Directives-Are-Unique-per-Location

    // TODO

    // 5.8 Variables
    // https://spec.graphql.org/September2025/#sec-Validation.Variables

    // 5.8.1 Variable Uniqueness
    // https://spec.graphql.org/September2025/#sec-Variable-Uniqueness

    // 5.8.2 Variables Are Input Types
    // https://spec.graphql.org/September2025/#sec-Variables-Are-Input-Types

    // TODO

    // 5.8.3 All Variable Uses Defined
    // https://spec.graphql.org/September2025/#sec-All-Variable-Uses-Defined

    // TODO

    // 5.8.4 All Variables Used
    // https://spec.graphql.org/September2025/#sec-All-Variables-Used

    // TODO

    // 5.8.5 All Variable Usages Are Allowed
    // https://spec.graphql.org/September2025/#sec-All-Variable-Usages-Are-Allowed

    // TODO

    fun <E, A> Either<E, A>.getOrFail() = getOrElse { fail("Expected Right but got $it") }

    private fun String.validate(
        schema: SchemaDocument = this@ExecutableDocumentValidationTest.schema
    ): EitherNel<ExecutableDocumentValidationError, Unit> =
        parseGraphQlExecutableDocument(schema, this).getOrFail().validate()
}

@Suppress("UNCHECKED_CAST") fun <A> Any.castOrThrow(): A = this as A

fun <Error> leftNel(
    errorsHead: Error,
    vararg errorsTail: Error,
): Either<NonEmptyList<Error>, Nothing> = nonEmptyListOf(errorsHead, *errorsTail).left()
