package com.agilogy.kgraphql.executable.execution

import com.agilogy.kgraphql.common.ConstObjectValue
import com.agilogy.kgraphql.common.Name
import com.agilogy.kgraphql.executable.Field
import com.agilogy.kgraphql.schema.FieldDefinition
import com.agilogy.kgraphql.schema.ObjectTypeDefinition

data class TypedObjectValue(val definition: ObjectTypeDefinition, val value: ConstObjectValue)

data class TypedField(val definition: FieldDefinition, val value: Field) {
    val name: Name
        get() = definition.name
}
