package com.agilogy.kgraphql.executable.execution

import arrow.core.getOrElse
import arrow.core.nonEmptyListOf
import com.agilogy.kgraphql.common.ConstObjectValue
import com.agilogy.kgraphql.common.Name
import com.agilogy.kgraphql.common.NamedType
import com.agilogy.kgraphql.common.ObjectValue
import com.agilogy.kgraphql.executable.ExecutableDocumentSyntax
import com.agilogy.kgraphql.executable.execution.GraphQlExecutor.execute
import com.agilogy.kgraphql.schema.ObjectTypeDefinition
import com.agilogy.kgraphql.schema.ScalarTypeDefinition
import com.agilogy.kgraphql.schema.SchemaDocument
import com.agilogy.kgraphql.schema.SchemaDocumentSyntax.Companion.graphQl
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.fail

class GraphQlExecutorTest {

    @Test
    fun testSimpleExecution() {
        val schema: SchemaDocument = graphQl {
            SchemaDocument(
                nonEmptyListOf(
                    ObjectTypeDefinition(
                        Name("Query"),
                        fields =
                            nonEmptyListOf(
                                "hello".fieldDefinition(NamedType(ScalarTypeDefinition.String.name))
                            ),
                    )
                )
            )
        }
        val request =
            ExecutableDocumentSyntax.graphQl { executableDocumentOf(schema, query("hello".field)) }
        val initialValue = graphQl {
            ConstObjectValue(linkedHashMapOf(Name("hello") to "world".value))
        }
        val result = request.use { request.execute(initialValue = initialValue) }
        assertEquals(
            graphQl { ObjectValue(linkedMapOf(Name("hello") to "world".value)) },
            result.getOrElse { fail("Failed to execute query: $it") },
        )
    }
}

fun <K, V> linkedHashMapOf(vararg pairs: Pair<K, V>): LinkedHashMap<K, V> {
    val result = LinkedHashMap<K, V>()
    result.putAll(pairs)
    return result
}
