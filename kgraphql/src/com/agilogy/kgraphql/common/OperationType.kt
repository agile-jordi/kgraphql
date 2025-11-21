package com.agilogy.kgraphql.common

// GraphQL Language (Spec October 2021 §2) minimal AST model
// https://spec.graphql.org/October2021/

// 2.3 Operations

enum class OperationType(val label: String, val defaultOperationTypeName: Name = Name(label)) {
    QUERY("query", Name("Query")),
    MUTATION("mutation", Name("Mutation")),
    SUBSCRIPTION("subscription", Name("Subscription")),
}
