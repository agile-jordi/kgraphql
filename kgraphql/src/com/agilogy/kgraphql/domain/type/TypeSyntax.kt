package com.agilogy.kgraphql.domain.type

import com.agilogy.kgraphql.domain.Name

interface TypeSyntax {

    val String.type
        get() = NamedType(Name(this))
}
