package com.agilogy.kgraphql.executable.validation

import arrow.core.Either
import arrow.core.getOrElse
import com.agilogy.kgraphql.domain.Name
import com.agilogy.kgraphql.executable.ExecutableDocument
import com.agilogy.kgraphql.parser.parseGraphQlExecutableDocument
import com.agilogy.kgraphql.parser.parseGraphQlSchemaDocument
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.fail
import me.alllex.parsus.parser.ParseError

class ExecutableDocumentValidationTest {

    val schema =
        parseGraphQlSchemaDocument(this.javaClass.getResource("example101.graphql")!!.readText())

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
        val operations = doc.operations.filter { it.name == name }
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
        val operations = doc.operations.filter { it.name == name }
        assertEquals(listOf(DuplicateOperationName(name, operations)), doc.validate())
    }
}

private fun parse(document: String) = parseGraphQlExecutableDocument(document).getOrFail()

private fun parseAndValidate(document: String) =
    parseGraphQlExecutableDocument(document).getOrFail().validate()

private fun Either<ParseError, ExecutableDocument>.getOrFail() = getOrElse {
    fail("Failed to parse document: $it")
}
