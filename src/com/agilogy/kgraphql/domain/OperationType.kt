package com.agilogy.kgraphql.domain

// GraphQL Language (Spec October 2021 §2) minimal AST model
// https://spec.graphql.org/October2021/

// 2.3 Operations

enum class OperationType(val label: String) {
    QUERY("query"),
    MUTATION("mutation"),
    SUBSCRIPTION("subscription"),
}
