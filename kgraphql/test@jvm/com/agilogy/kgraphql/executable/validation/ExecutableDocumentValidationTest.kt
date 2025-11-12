package com.agilogy.kgraphql.executable.validation

import arrow.core.Either
import arrow.core.getOrElse
import arrow.core.toNonEmptyListOrThrow
import com.agilogy.kgraphql.domain.Name
import com.agilogy.kgraphql.parser.ParseError
import com.agilogy.kgraphql.parser.parseGraphQlExecutableDocument
import com.agilogy.kgraphql.parser.parseGraphQlSchemaDocument
import com.agilogy.kgraphql.schema.ObjectTypeDefinition
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.fail

class ExecutableDocumentValidationTest {

    val schema =
        parseGraphQlSchemaDocument(this.javaClass.getResource("example101.graphql")!!.readText())
            .getOrElse {
                throw IllegalArgumentException("Failed to parse example schema: ${it.describe()}")
            }

    val dog: ObjectTypeDefinition = schema.type(Name("Dog"))!!.castOrThrow()

    // 5.2 Operations

    // 5.2.1 Named Operation Definitions

    // 5.2.1.1 Operation Name Uniqueness
    // https://spec.graphql.org/October2021/#sec-Operation-Name-Uniqueness

    @Test
    fun example103() {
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
    fun counterExample104() {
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
    fun counterExample105() {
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
        assertEquals(listOf(DuplicateOperationName(name, operations)), doc.validate())
    }

    // 5.2.2 Anonymous Operation Definitions

    // 5.2.2.1 Lone Anonymous Operation
    // https://spec.graphql.org/October2021/#sec-Lone-Anonymous-Operation

    @Test
    fun example106() {
        assertEquals(emptyList(), parseAndValidate(""" { dog { name } } """.trimIndent()))
    }

    @Test
    fun counterExample107() {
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

    // 5.3 Fields

    // 5.3.1 Field Selections
    // https://spec.graphql.org/October2021/#sec-Field-Selections

    @Test
    fun counterExample113() {
        val doc =
            parse(
                """
                fragment fieldNotDefined on Dog { meowVolume }
                fragment aliasedLyingFieldTargetNotDefined on Dog { barkVolume: kawVolume }
                """
                    .trimIndent()
            )
        println(doc)
        assertEquals(
            listOf(
                FieldDoesNotExist(
                    "fragments" / "fieldNotDefined" / "meowVolume",
                    dog,
                    Name("meowVolume"),
                ),
                FieldDoesNotExist(
                    "fragments" / "aliasedLyingFieldTargetNotDefined" / "kawVolume",
                    dog,
                    Name("barkVolume"),
                ),
            ),
            doc.validate(),
        )
    }
}

private fun parse(document: String) = parseGraphQlExecutableDocument(document).getOrFail()

private fun parseAndValidate(document: String) =
    parseGraphQlExecutableDocument(document).getOrFail().validate()

private fun <A> Either<ParseError, A>.getOrFail() = getOrElse {
    fail("Failed to parse document: ${it.describe()}")
}

@Suppress("UNCHECKED_CAST") fun <A> Any.castOrThrow(): A = this as A
