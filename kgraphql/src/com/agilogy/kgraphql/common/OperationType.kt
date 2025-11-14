package com.agilogy.kgraphql.common

// GraphQL Language (Spec October 2021 §2) minimal AST model
// https://spec.graphql.org/October2021/

// 2.3 Operations

enum class OperationType(val label: String, val defaultOperatonTypeName: String = label) {
    QUERY("query", "Query"),
    MUTATION("mutation", "Mutation"),
    SUBSCRIPTION("subscription", "Subscription"),
}
