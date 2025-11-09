package com.agilogy.kgraphql

import com.agilogy.kgraphql.value.Value

// GraphQL Language (Spec October 2021 §2) minimal AST model
// https://spec.graphql.org/October2021/

// 2.12 Directives

data class Directive(val name: Name, val arguments: Map<Name, Value> = emptyMap())

typealias Directives = List<Directive>
