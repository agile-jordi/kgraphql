package com.agilogy.arrow.utils

import arrow.core.EitherNel
import arrow.core.NonEmptyList
import arrow.core.raise.context.RaiseAccumulate
import arrow.core.raise.context.accumulate
import arrow.core.raise.context.bindOrAccumulate
import arrow.core.raise.context.either
import arrow.core.raise.context.raise

context(r: RaiseAccumulate<E>)
fun <E> E.accumulateError() = either { raise(this) }.bindOrAccumulate()

fun <Error, A> eitherAccumulate(
    f:
        context(RaiseAccumulate<Error>)
        () -> A
): EitherNel<Error, A> = either { accumulate { f() } }

context(ctx: RaiseAccumulate<Error>)
fun <Error> accumulate(error: Error) {
    ctx.accumulate(error)
}

context(ctx: RaiseAccumulate<Error>)
fun <Error> accumulateAll(errors: NonEmptyList<Error>) {
    ctx.accumulateAll(errors)
}
