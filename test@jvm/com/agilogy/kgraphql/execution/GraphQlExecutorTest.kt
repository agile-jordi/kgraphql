package com.agilogy.kgraphql.execution

import arrow.core.getOrElse
import arrow.core.nonEmptyListOf
import com.agilogy.kgraphql.ExecutableDocument
import com.agilogy.kgraphql.Name
import com.agilogy.kgraphql.NamedType
import com.agilogy.kgraphql.ObjectTypeDefinition
import com.agilogy.kgraphql.ObjectValue
import com.agilogy.kgraphql.ScalarTypeDefinition
import com.agilogy.kgraphql.TypeSystemDocument
import com.agilogy.kgraphql.syntax.field
import com.agilogy.kgraphql.syntax.fieldDefinition
import com.agilogy.kgraphql.syntax.query
import com.agilogy.kgraphql.syntax.value
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.fail

class GraphQlExecutorTest {

    @Test
    fun testSimpleExecution() {
        val schema =
            TypeSystemDocument(
                nonEmptyListOf(
                    ObjectTypeDefinition(
                        name = Name("Query"),
                        fields =
                            nonEmptyListOf(
                                "hello".fieldDefinition(NamedType(ScalarTypeDefinition.String.name))
                            ),
                    )
                )
            )
        val request = ExecutableDocument(nonEmptyListOf(query("hello".field)))
        val initialValue = ObjectValue(linkedHashMapOf(Name("hello") to "world".value))
        val result =
            context(schema) { GraphQlExecutor.executeRequest(request, initialValue = initialValue) }
        assertEquals(
            ObjectValue(linkedMapOf(Name("hello") to "world".value)),
            result.getOrElse { fail("Failed to execute query: $it") },
        )
    }
}

fun <K, V> linkedHashMapOf(vararg pairs: Pair<K, V>): LinkedHashMap<K, V> {
    val result = LinkedHashMap<K, V>()
    result.putAll(pairs)
    return result
}
