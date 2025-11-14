package com.agilogy.kgraphql.common

interface TypeSyntax {

    val String.type
        get() = NamedType(Name(this))
}
