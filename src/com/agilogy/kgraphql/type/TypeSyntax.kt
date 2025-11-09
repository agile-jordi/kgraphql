package com.agilogy.kgraphql.type

import com.agilogy.kgraphql.Name

interface TypeSyntax {

    val String.type
        get() = NamedType(Name(this))
}
