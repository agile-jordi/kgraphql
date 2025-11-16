package com.agilogy.kgraphql.executable.execution

import com.agilogy.kgraphql.common.ConstValue
import com.agilogy.kgraphql.common.Name

data class VariableValues(val values: LinkedHashMap<Name, ConstValue>) {
    operator fun get(name: Name) = values[name]
}
