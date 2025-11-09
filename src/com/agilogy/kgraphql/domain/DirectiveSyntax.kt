package com.agilogy.kgraphql.domain

import com.agilogy.kgraphql.domain.value.Value

interface DirectiveSyntax {

    val String.directive
        get() = Directive(Name(this))

    fun String.directive(vararg arguments: Pair<String, Value>) =
        Directive(Name(this), arguments.associate { (k, v) -> Name(k) to v })
}
