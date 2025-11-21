package com.agilogy.kgraphql.executable

import arrow.core.Either
import arrow.core.getOrElse
import com.agilogy.kgraphql.common.Path
import com.agilogy.kgraphql.common.name
import com.agilogy.kgraphql.schema.ObjectTypeDefinition
import com.agilogy.kgraphql.schema.ScalarTypeDefinition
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
    fun operation() {
        parse("""query QueryName{ dog { name } }""").use { doc ->
            val queryDefinition = doc.operations[0]
            assertEquals(Path.root / "QueryName", queryDefinition.path)
            assertEquals(schema.type("Query".name), queryDefinition.type.getOrFail())
        }
    }

    @Test
    fun anonymousOperation() =
        queryDogName.use {
            val queryDefinition = queryDogName.definitions[0]
            assertEquals(Path.root / "Query", queryDefinition.path)
            assertEquals(schema.type("Query".name), queryDefinition.type.getOrFail())
        }

    @Test
    fun selection() {
        val query = queryDogName.definitions[0]
        val dog = query.selectionSet[0]
        val name = (dog as Field).selectionSet!![0]
        queryDogName.use {
            assertEquals(Path.root / "Query" / "dog", dog.path)
            assertEquals(query, dog.owner)
            assertEquals(schema.type("Dog".name), dog.type.getOrFail())
            assertEquals(Path.root / "Query" / "dog" / "name", name.path)
            assertEquals(dog, name.owner)
            assertEquals(ScalarTypeDefinition.String, (name as Field).type.getOrFail())
        }
    }

    @Test
    fun field() {
        val query = queryDogName.definitions[0]
        val dog = query.selectionSet[0] as Field
        val dogType = schema.type("Dog".name) as ObjectTypeDefinition
        val name = dog.selectionSet!![0] as Field
        queryDogName.use {
            assertEquals(ScalarTypeDefinition.String, name.type.getOrFail())
            assertEquals(dogType.field("name".name), name.definition.getOrFail())
        }
    }

    @Test
    fun fragment() =
        parse(""" fragment dogFields on Dog { name nickname } """).use { doc ->
            val dogFields = doc.fragment("dogFields".name)!!
            val name = dogFields.selectionSet[0]

            assertEquals(Path.root / "dogFields", dogFields.path)
            assertEquals(Path.root / "dogFields" / "name", name.path)
            assertEquals(schema.type("Dog".name), dogFields.type.getOrFail())
        }

    @Test
    fun inlineFragment() =
        parse(""" { ...on Dog { name } } """).use { doc ->
            val query = doc.operations[0]
            val onDog = query.selectionSet[0]
            assertEquals(query, onDog.owner)
            assertEquals(Path.root / "Query", onDog.path)
            assertEquals(Path.root / "Query", (onDog as InlineFragment).path)
            assertEquals(schema.type("Dog".name), onDog.type.getOrFail())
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
                val query = doc.operations[0]
                val dogFieldsSpread = query.selectionSet[0]
                assertEquals(query, dogFieldsSpread.owner)
                assertEquals(Path.root / "Query" / "dogFields", dogFieldsSpread.path)
            }

    fun parse(doc: String) = parseGraphQlExecutableDocument(schema, doc).getOrFail()
}

fun <E, A> Either<E, A>.getOrFail() = getOrElse { fail("Expected right but got $it") }
