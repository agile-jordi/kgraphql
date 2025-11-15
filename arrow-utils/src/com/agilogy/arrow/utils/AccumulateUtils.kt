package com.agilogy.arrow.utils

import arrow.core.raise.RaiseAccumulate
import arrow.core.raise.context.bindOrAccumulate
import arrow.core.raise.context.either
import arrow.core.raise.context.raise

context(r: RaiseAccumulate<E>)
fun <E> E.accumulateError() = either { raise(this) }.bindOrAccumulate()
