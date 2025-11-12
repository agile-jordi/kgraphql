package com.agilogy.kpc

sealed interface ParseResult<out A> {
    data class Error(val stack: IList<Pair<Location, String>>, val isCommitted: Boolean) :
        ParseResult<Nothing> {
        fun push(location: Location, message: String) = copy(stack = (location to message) + stack)

        fun label(message: String) =
            Error(
                stack.lastOrNull()?.let { (l, _) -> iListOf(l to message) } ?: IList.Nil,
                isCommitted,
            )

        /**
         * Display collapsed error stack - any adjacent stack elements with the same location are
         * combined on one line. For the bottommost error, we display the full line, with a caret
         * pointing to the column of the error. Example:
         *
         * 1.1 file 'companies.json'; array 5.1 object 5.2 key-value 5.10 ':'
         *
         * { "MSFT" ; 24, ^
         */
        fun show(): String =
            if (stack.isEmpty()) "no error message"
            else {
                val collapsed = collapseStack(stack)
                val context =
                    (collapsed.lastOrNull()?.let { "\n\n${it.key.currentLine}" } ?: "") +
                        (collapsed.lastOrNull()?.let { "\n${it.key.columnCaret}" } ?: "")

                collapsed.joinToString("\n") { (loc, msg) -> "${formatLoc(loc)}: $msg" } + context
            }

        private val Location.columnCaret
            get() = (" ".repeat(column - 1)) + "^"

        /* Builds a collapsed version of the given error stack -
         * messages at the same location have their messages merged,
         * separated by semicolons */
        fun collapseStack(s: IList<Pair<Location, String>>): IList<Map.Entry<Location, String>> =
            s.groupBy { it.first }
                .mapValues { it.value.joinToString("; ") { it.second } }
                .asIterable()
                .sortedBy { it.key.offset }
                .toIList()

        fun formatLoc(l: Location): String = "${l.line}:${l.column}"
    }

    data class Success<out A>(val result: A, val length: Int) : ParseResult<A>

    fun <B> map(f: (A) -> B): ParseResult<B> =
        when (this) {
            is Error -> this
            is Success<A> -> f(result).success(length)
        }

    fun mapError(f: (Error) -> Error): ParseResult<A> =
        when (this) {
            is Error -> f(this)
            is Success<A> -> this
        }

    fun uncommit() = mapError { it.copy(isCommitted = false) }

    fun addCommitIf(ifCommitted: Boolean) = mapError {
        it.copy(isCommitted = it.isCommitted || ifCommitted)
    }

    fun advanceSuccessBy(n: Int) =
        when (this) {
            is Error -> this
            is Success<A> -> copy(length = length + n)
        }

    fun getOrElse(other: (Error) -> ParseResult<@UnsafeVariance A>): ParseResult<A> =
        when (this) {
            is Error -> other(this)
            is Success<A> -> this
        }
}

fun <A> A.success(length: Int): ParseResult<A> = ParseResult.Success(this, length)
