package com.agilogy.kgraphql.executable.validation

import arrow.core.Either
import arrow.core.EitherNel
import arrow.core.NonEmptyList
import arrow.core.raise.context.bindNelOrAccumulate
import arrow.core.raise.context.bindOrAccumulate
import arrow.core.raise.context.either
import arrow.core.toNonEmptyListOrNull
import com.agilogy.arrow.utils.accumulate
import com.agilogy.arrow.utils.accumulateAll
import com.agilogy.arrow.utils.eitherAccumulate
import com.agilogy.kgraphql.executable.ExecutableDefinition
import com.agilogy.kgraphql.executable.ExecutableDocument
import com.agilogy.kgraphql.executable.ExecutableDocumentContext
import com.agilogy.kgraphql.executable.Field
import com.agilogy.kgraphql.executable.FragmentDefinition
import com.agilogy.kgraphql.executable.FragmentSpread
import com.agilogy.kgraphql.executable.InlineFragment
import com.agilogy.kgraphql.executable.OperationDefinition
import com.agilogy.kgraphql.executable.Selection
import com.agilogy.kgraphql.executable.definition
import com.agilogy.kgraphql.executable.owner
import com.agilogy.kgraphql.executable.type

fun ExecutableDocument.validate(): EitherNel<ExecutableDocumentValidationError, Unit> = use {
    eitherAccumulate {

        // 5.2 Operations
        // 5.2.1 Named Operation Definitions
        // 5.2.1.1 Operation Name Uniqueness
        // https://spec.graphql.org/October2021/#sec-Operation-Name-Uniqueness
        operations
            .mapNotNull { it.takeIf { it.name != null } }
            .groupBy { it.name }
            .filter { it.value.size > 1 }
            .asIterable()
            .toNonEmptyListOrNull()
            ?.let { duplicates ->
                accumulateAll(duplicates.map { (name, _) -> DuplicateOperationName(name!!) })
            }
        // 5.2.2 Anonymous Operation Definitions
        // 5.2.2.1 Lone Anonymous Operation
        // https://spec.graphql.org/October2021/#sec-Lone-Anonymous-Operation
        if (operations.size > 1 && operations.any { it.name == null })
            accumulate(AnonymousNotSingleOperation)
        // 5.2.3 Subscription Operation Definitions
        // https://spec.graphql.org/October2021/#sec-Subscription-Operation-Definitions
        // TODO

        definitions.toList().forEach { it.validate().bindNelOrAccumulate() }
    }
}

context(schema: ExecutableDocumentContext)
fun ExecutableDefinition.validate(): EitherNel<ExecutableDocumentValidationError, Unit> =
    when (this) {
        is FragmentDefinition -> validate()
        is OperationDefinition -> validate()
    }

context(schema: ExecutableDocumentContext)
fun OperationDefinition.validate(): EitherNel<ExecutableDocumentValidationError, Unit> =
    eitherAccumulate {
        // Already validated by fields:
        // val type by type.bindOrAccumulate()
        selectionSet.validate().bindNelOrAccumulate()
    }

context(_: ExecutableDocumentContext)
fun FragmentDefinition.validate(): EitherNel<ExecutableDocumentValidationError, Unit> =
    selectionSet.validate()

context(_: ExecutableDocumentContext)
fun NonEmptyList<Selection>.validate(): EitherNel<ExecutableDocumentValidationError, Unit> =
    eitherAccumulate {
        forEach {
            val res = it.validate()
            res.bindNelOrAccumulate()
        }
    }

context(_: ExecutableDocumentContext)
fun Selection.validate(): EitherNel<ExecutableDocumentValidationError, Unit> =
    when (this) {
        is Field -> validate()
        is FragmentSpread -> validate()
        is InlineFragment -> validate()
    }

context(_: ExecutableDocumentContext)
fun Field.validate(): EitherNel<ExecutableDocumentValidationError, Unit> = eitherAccumulate {
    definition.bindOrAccumulate()
    // 5.3 https://spec.graphql.org/October2021/#sec-Field-Selections
    selectionSet?.validate()
    // TODO: Validate arguments
    // v5.4 https://spec.graphql.org/October2021/#sec-Validation.Arguments
}

// TODO
context(_: ExecutableDocumentContext)
fun FragmentSpread.validate(): Either<Nothing, Unit> = either {}

context(_: ExecutableDocumentContext)
fun InlineFragment.validate(): EitherNel<ExecutableDocumentValidationError, Unit> =
    eitherAccumulate {
        // Why don't use by? Because I can't freely inline type here
        val type by owner.type.bindOrAccumulate()
        selectionSet.validate().bindNelOrAccumulate()
    }

fun <A> (() -> A).runIf(predicate: (A) -> Boolean): A? = this().takeIf(predicate)
