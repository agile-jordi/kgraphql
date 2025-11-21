package com.agilogy.kgraphql.executable

import arrow.core.Either
import arrow.core.getOrElse
import com.agilogy.kgraphql.common.Path
import com.agilogy.kgraphql.common.name
import com.agilogy.kgraphql.schema.SchemaDocument
import com.agilogy.kgraphql.schema.parseGraphQlSchemaDocument
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.fail

class ExecutableDocumentContextTest {

    val schema: SchemaDocument =
        parseGraphQlSchemaDocument(
                this.javaClass.getResource("validation/example101.graphql")!!.readText()
            )
            .getOrElse {
                throw IllegalArgumentException("Failed to parse example schema:\n${it.show()}")
            }

    val queryDogName = parseGraphQlExecutableDocument(schema, "query { dog { name } }").getOrFail()

    @Test
    fun operationPath() {
        parse("""query QueryName{ dog { name } }""").use { doc ->
            val queryDefinition = doc.operations[0]
            doc.use { assertEquals(Path.root / "QueryName", queryDefinition.path) }
        }
    }

    @Test
    fun anonymousOperationPath() {
        val queryDefinition = queryDogName.definitions[0]
        queryDogName.use { assertEquals(Path.root / "Query", queryDefinition.path) }
    }

    @Test
    fun selectionPath() {
        val dog = queryDogName.definitions[0].selectionSet[0]
        val name = (dog as Field).selectionSet!![0]
        queryDogName.use { assertEquals(Path.root / "Query" / "dog", dog.path) }
        queryDogName.use { assertEquals(Path.root / "Query" / "dog" / "name", name.path) }
    }

    @Test
    fun fragmentDefinitionPath() =
        parse(""" fragment dogFields on Dog { name nickname } """).use { doc ->
            val dogFields = doc.fragment("dogFields".name)!!
            val name = dogFields.selectionSet[0]

            assertEquals(Path.root / "dogFields", dogFields.path)
            assertEquals(Path.root / "dogFields" / "name", name.path)
        }

    @Test
    fun inlineFragmentPath() =
        parse(""" { ...on Dog { name } } """).use { doc ->
            val onDog = doc.operations[0].selectionSet[0]
            assertEquals(Path.root / "Query", onDog.path)
        }

    @Test
    fun fragmentSpreadPath() =
        parse(
                """
                { ...dogFields }
                fragment dogFields on Dog { name nickname } 
                """
                    .trimIndent()
            )
            .use { doc ->
                val dogFieldsSpread = doc.operations[0].selectionSet[0]
                assertEquals(Path.root / "Query" / "dogFields", dogFieldsSpread.path)
            }

    fun parse(doc: String) = parseGraphQlExecutableDocument(schema, doc).getOrFail()
}

fun <E, A> Either<E, A>.getOrFail() = getOrElse { fail("Expected right but got $it") }
