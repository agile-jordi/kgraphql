package com.agilogy.kgraphql

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import arrow.core.toNonEmptyListOrThrow
import kotlin.reflect.KProperty0
import me.alllex.parsus.parser.Grammar
import me.alllex.parsus.parser.NoMatchingToken
import me.alllex.parsus.parser.ParseError
import me.alllex.parsus.parser.ParsedValue
import me.alllex.parsus.parser.Parser
import me.alllex.parsus.parser.ParsingScope
import me.alllex.parsus.parser.map
import me.alllex.parsus.parser.oneOrMore
import me.alllex.parsus.parser.optional
import me.alllex.parsus.parser.or
import me.alllex.parsus.parser.ref
import me.alllex.parsus.parser.separated
import me.alllex.parsus.parser.times
import me.alllex.parsus.parser.unaryMinus
import me.alllex.parsus.parser.zeroOrMore
import me.alllex.parsus.token.Token
import me.alllex.parsus.token.TokenMatch
import me.alllex.parsus.token.literalToken
import me.alllex.parsus.token.regexToken

fun parseGraphQlExecutableDocument(document: String): Either<ParseError, ExecutableDocument> {
    val res = ExecutableDocGrammar.parse(document)
    @Suppress("UNCHECKED_CAST")
    return when (res) {
        is ParseError -> res.left()
        is ParsedValue<*> -> (res.value as ExecutableDocument).right()
    }
}

private object ExecutableDocGrammar : Grammar<ExecutableDocument>() {

    // Lexer
    @Suppress("unused") private val ws by regexToken("[\\s\\,]+", ignored = true)
    private val spread by literalToken("...")
    private val lbrace by literalToken("{")
    private val rbrace by literalToken("}")
    private val lparen by literalToken("(")
    private val rparen by literalToken(")")
    private val lsqb by literalToken("[")
    private val rsqb by literalToken("]")
    private val colon by literalToken(":")
    private val comma by literalToken(",")
    private val dollar by literalToken("$")
    private val excl by literalToken("!")
    private val equals by literalToken("=")
    private val at by literalToken("@")

    private val nameToken: Token by regexToken("[A-Za-z][A-Za-z0-9]*", name = "name")
    private val nullToken by literalToken("null")
    private val trueToken by literalToken("true")
    private val falseToken by literalToken("false")
    private val name by nameToken map { Name(it.text) }

    // 2.2 https://spec.graphql.org/October2021/#sec-Document

    private val executableDocument: Parser<ExecutableDocument> by ::executableDefinition.oneOrMore

    private val executableDefinition: Parser<ExecutableDefinition> by
        ::operationDefinition or ::fragmentDefinition

    // 2.3 https://spec.graphql.org/October2021/#sec-Language.Operations

    private val operationDefinition by
        ::typedOperation or ::selectionSet.map { TypedOperationDefinition(OperationType.QUERY, it) }

    private val typedOperation: Parser<TypedOperationDefinition> by
        ::operationType.ref *
            name.opt *
            ::variableDefinitions.ref *
            ::directives.ref *
            ::selectionSet.ref map
            { (opType, name, variables, directives, sel) ->
                TypedOperationDefinition(opType, sel, name, variables, directives)
            }

    private val operationType: Parser<OperationType> by
        (literalToken("query") or literalToken("mutation") or literalToken("subscription")) map
            {
                when (it.text) {
                    OperationType.MUTATION.label -> OperationType.MUTATION
                    OperationType.QUERY.label -> OperationType.QUERY
                    OperationType.SUBSCRIPTION.label -> OperationType.SUBSCRIPTION
                    else -> error("Unexpected operation type: ${it.text}")
                }
            }

    // 2.4 https://spec.graphql.org/October2021/#sec-Selection-Sets

    private val selectionSet: Parser<SelectionSet> by
        -lbrace * ::selection.ref.oneOrMore * -rbrace map { SelectionSet(it) }

    private val selection: Parser<Selection> by ::field.ref or ::inlineFragment or ::fragmentSpread

    // 2.5 https://spec.graphql.org/October2021/#sec-Language.Fields

    private val field: Parser<Field> by
        ::alias.opt * name * ::arguments.opt * selectionSet.opt map
            { (alias, name, args, sel) ->
                //                val (alias, name) = if (aliasOrName2 == null) null to aliasOrName1
                // else aliasOrName1
                // to aliasOrName2
                Field(
                    alias = alias,
                    name = name,
                    arguments = args ?: emptyList(),
                    selectionSet = sel,
                )
            }

    // 2.6 https://spec.graphql.org/October2021/#sec-Language.Arguments

    private val arguments: Parser<List<Argument>> by
        -lparen * ::argument.separatedBy(comma) * -rparen

    private val argument: Parser<Argument> by
        name * -colon * ::value.ref map { (n, v) -> Argument(n, v) }

    // 2.7 https://spec.graphql.org/October2021/#sec-Field-Alias

    private val alias = name * -colon

    // 2.8 https://spec.graphql.org/October2021/#sec-Language.Fragments

    private val fragmentSpread by -spread * ::fragmentName.ref map { FragmentSpread(it) }

    private val fragmentDefinition: Parser<FragmentDefinition> by
        -literalToken("fragment") *
            ::fragmentName.ref *
            ::typeCondition.ref *
            ::directives.ref *
            selectionSet map
            { (fragmentName, on, directives, selectionSet) ->
                FragmentDefinition(fragmentName, on, directives, selectionSet)
            }

    private val fragmentName by
        regexToken("(?!on$)[A-Za-z][A-Za-z0-9]*", name = "spreadName") map { Name(it.text) }

    // 2.8.1 https://spec.graphql.org/October2021/#sec-Type-Conditions

    private val typeCondition: Parser<NamedType> by -literalToken("on") * name map { NamedType(it) }

    // 2.8.2 https://spec.graphql.org/October2021/#sec-Inline-Fragments

    private val inlineFragment: Parser<InlineFragment> by
        -spread * typeCondition.opt * ::directives.ref * ::selectionSet.ref map
            { (on, directives, selectionSet) ->
                InlineFragment(on, directives, selectionSet)
            }

    // 2.9 https://spec.graphql.org/October2021/#sec-Input-Values

    // TODO https://spec.graphql.org/October2021/#sec-Input-Values
    private val value: Parser<Value> by
        ::variable or
            ::intValue or
            ::floatValue or
            ::stringValue or
            ::booleanValue or
            ::nullValue or
            ::enumValue or
            ::listValue or
            ::objectValue

    // TODO: https://spec.graphql.org/October2021/#sec-Int-Value
    private val intValue by
        regexToken("-?(0|[1-9][0-9]*)", name = "int") map { IntValue(it.text.toLong()) }

    // TODO: https://spec.graphql.org/October2021/#sec-Float-Value
    private val floatValue by
        regexToken("-?(0|[1-9][0-9]*)(\\.[0-9]+)?", name = "float") map
            {
                FloatValue(it.text.toDouble())
            }

    private val booleanValue by
        regexToken("true|false", name = "boolean") map { BooleanValue(it.text.toBoolean()) }

    private val nullValue by literalToken("null") map { NullValue }

    // TODO: https://spec.graphql.org/October2021/#sec-Enum-Value
    private val enumValue by
        nameToken.butNot(trueToken, falseToken, nullToken) map { EnumValue(Name(it.text)) }

    // TODO: https://spec.graphql.org/October2021/#sec-String-Value
    private val stringValue by
        regexToken(Regex("\\\"[^\"]*\\\""), name = "string") map
            {
                StringValue(it.text.removeSurrounding("\""))
            }

    private val listValue by -lsqb * value.zeroOrMore * -rsqb map { ListValue(it) }

    private val objectValue by -lbrace * ::objectField.zeroOrMore * -rbrace map { ObjectValue(it) }

    private val objectField by name * -colon * value map { ObjectField(it.first, it.second) }

    // 2.10 Variables https://spec.graphql.org/October2021/#sec-Language.Variables

    private val variable by -dollar * name map { Variable(it) }

    private val variableDefinitions by
        (-lparen * ::variableDefinition.zeroOrMore * -rparen).opt map { it ?: emptyList() }

    private val variableDefinition by
        variable * -colon * ::type.ref * ::defaultValue.opt * ::directives.ref map
            { (v, type, defaultValue, directives) ->
                VariableDefinition(v, type, defaultValue, directives)
            }

    private val defaultValue by -equals * value

    // 2.11 Type References https://spec.graphql.org/October2021/#sec-Type-References

    private val type by ::namedType.ref or ::listType.ref or ::nonNullType.ref

    private val namedType: Parser<NamedType> by name.map { NamedType(it) }

    private val listType: Parser<ListType> by -lsqb * ::type.ref * -rsqb map { ListType(it) }

    private val nonNullType by (namedType * -excl) or (listType * -excl)

    // 2.12 Directives https://spec.graphql.org/October2021/#sec-Language.Directives

    private val directives: Parser<Directives> by
        ::directive.oneOrMore.opt map { it ?: emptyList() }

    private val directive: Parser<Directive> by
        -at * name * arguments.opt map { (name, args) -> Directive(name, args ?: emptyList()) }

    // ---------------------------------------------------------------------------

    override val root: Parser<ExecutableDocument> by executableDocument
}

val <T> KProperty0<Parser<T>>.ref: Parser<T>
    get() = ref(this)

infix fun <R> Parser<R>.or(p: KProperty0<Parser<R>>): Parser<R> = or(p.ref)

infix fun <R> KProperty0<Parser<R>>.or(p: KProperty0<Parser<R>>): Parser<R> = this.ref or p.ref

infix fun <R> KProperty0<Parser<R>>.or(p: Parser<R>): Parser<R> = this.ref or p

inline infix fun <T, R> KProperty0<Parser<T>>.map(crossinline f: ParsingScope.(T) -> R): Parser<R> =
    this.ref.map(f)

val <T : Any> Parser<T>.opt: Parser<T?>
    get() = optional(this)

val <T : Any> KProperty0<Parser<T>>.opt: Parser<T?>
    get() = optional(this.ref)

val <T : Any> Parser<T>.oneOrMore
    get() = oneOrMore(this) map { it.toNonEmptyListOrThrow() }

val <T : Any> KProperty0<Parser<T>>.oneOrMore
    get() = ref.oneOrMore

val <T : Any> Parser<T>.zeroOrMore
    get() = zeroOrMore(this)

val <T : Any> KProperty0<Parser<T>>.zeroOrMore
    get() = zeroOrMore(this.ref)

fun <T : Any, S : Any> Parser<T>.separatedBy(
    separator: Parser<S>,
    allowEmpty: Boolean = true,
    trailingSeparator: Boolean = false,
): Parser<List<T>> = separated(this, separator, allowEmpty, trailingSeparator)

fun <T : Any, S : Any> KProperty0<Parser<T>>.separatedBy(
    separator: Parser<S>,
    allowEmpty: Boolean = true,
    trailingSeparator: Boolean = false,
): Parser<List<T>> = ref.separatedBy(separator, allowEmpty, trailingSeparator)

private fun Token.butNot(vararg tokens: Token) =
    object : Parser<TokenMatch> {
        @Suppress("DEPRECATION")
        override suspend fun ParsingScope.parse(): TokenMatch {
            val currentToken = currentToken?.token
            if (currentToken in tokens) fail(NoMatchingToken(currentOffset))
            return with(this@butNot) { parse() }
        }
    }
