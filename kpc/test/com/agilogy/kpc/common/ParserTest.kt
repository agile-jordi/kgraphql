package com.agilogy.kpc.common

import arrow.core.Either
import arrow.core.getOrElse
import com.agilogy.kpc.ParseResult
import com.agilogy.kpc.Parser
import com.agilogy.kpc.Parser.Companion.double
import com.agilogy.kpc.Parser.Companion.regex
import com.agilogy.kpc.Parser.Companion.token
import com.agilogy.kpc.Parser.Companion.whitespace
import com.agilogy.kpc.ParserSyntax
import com.agilogy.kpc.firstNonMatchingIndex
import com.agilogy.kpc.or
import com.agilogy.kpc.ref
import com.agilogy.kpc.times
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.fail

sealed interface Json {

    sealed interface Lit : Json

    data class Num(val value: Double) : Lit

    data class Str(val value: String) : Lit

    data class Bool(val value: Boolean) : Lit

    data class Obj(val value: Map<String, Json>) : Json

    data class Arr(val value: List<Json>) : Json

    object Null : Lit
}

object JsonParser : ParserSyntax {

    val quotedString: Parser<String> by regex(Regex("\"[^\"]*\"")).label("expected string").token

    val lit: Parser<Json.Lit> by
        (token("null").map { Json.Null } or
                double.map { Json.Num(it) } or
                quotedString.map { Json.Str(it) } or
                token("true").map { Json.Bool(true) } or
                token("false").map { Json.Bool(false) })
            .scope("literal")

    val array: Parser<Json.Arr> by
        -token("[") * ::value.ref.zeroOrMoreSeparatedBy(token(",")) * -token("]") map
            {
                Json.Arr(it)
            }

    val keyVal: Parser<Pair<String, Json>> by quotedString * -token(":") * ::value.ref

    val obj: Parser<Json.Obj> by
        -token("{") * keyVal.zeroOrMoreSeparatedBy(token(",")) * -token("}") map
            {
                Json.Obj(it.toMap())
            }

    val value: Parser<Json> by lit or obj or array

    val document: Parser<Json> by -whitespace * (obj or array)
}

class ParserTest {

    @Test
    fun firstNonMatchingIndexTest() {
        assertEquals(5, firstNonMatchingIndex("456789", "012345678a", 4))
    }

    @Test
    fun simplerTest() {
        val parser =
            object : ParserSyntax {
                val a by token("a").zeroOrMoreSeparatedBy(token(","))
                val b by token("b")
                val p = a or b
            }
        parser.p.parseCompletely("b").getOrFail()
    }

    @Test
    fun test() {
        val jsonTxt =
            """
            {
              "Company name" : "Microsoft Corporation",
              "Ticker"  : "MSFT",
              "Active"  : true,
              "Price"   : 30.66,
              "Shares outstanding" : 8.38e9,
              "Related companies" : [ "HPQ", "IBM", "YHOO", "DELL", "GOOG" ]
            }
            """
                .trimIndent()
                .also { println(it) }
        val result = JsonParser.document.parseCompletely(jsonTxt).getOrFail()
        println(result)
    }
}

private fun <A> Either<ParseResult.Error, A>.getOrFail() = getOrElse {
    fail("Failed to parse input:\n$it\n\n${it.show()}")
}
