package com.agilogy.kgraphql.common

import com.agilogy.kgraphql.executable.Argument
import com.agilogy.kgraphql.executable.VariableDefinition
import com.agilogy.kpc.IList
import com.agilogy.kpc.Parser
import com.agilogy.kpc.ParserSyntax
import com.agilogy.kpc.butNot
import com.agilogy.kpc.literalToken
import com.agilogy.kpc.opt
import com.agilogy.kpc.or
import com.agilogy.kpc.parseEnum
import com.agilogy.kpc.quotedString
import com.agilogy.kpc.ref
import com.agilogy.kpc.regexToken
import com.agilogy.kpc.success
import com.agilogy.kpc.times
import com.agilogy.kpc.token
import com.agilogy.kpc.trippleQuotedString
import com.agilogy.kpc.unit

open class CommonGraphQlGrammar : ParserSyntax {

    protected val ws by regexToken("\\s*").unit

    protected val repeatable = literalToken("repeatable")
    protected val sName by regexToken("[A-Za-z][A-Za-z0-9]*")
    protected val name by sName map { Name(it) }
    protected val string = (trippleQuotedString or quotedString).token
    protected val operationType: Parser<OperationType> by parseEnum { label }
    protected val description by string

    // 2.6 https://spec.graphql.org/October2021/#sec-Language.Arguments

    protected val arguments: Parser<List<Argument>> by
        ("(" * ::argument.ref.oneOrMoreSeparatedBy(",".opt) * ")").scope("arguments")

    protected val argument: Parser<Argument> by
        name * ":" * ::value.ref map { (n, v) -> Argument(n, v) }

    // 2.9 https://spec.graphql.org/October2021/#sec-Input-Values
    // TODO https://spec.graphql.org/October2021/#sec-Input-Values
    protected val value: Parser<Value> by
        ::variable.ref or
            // floatValue must go before intValue
            ::floatValue.ref or
            ::intValue.ref or
            ::stringValue.ref or
            ::booleanValue.ref or
            ::nullValue.ref or
            ::enumValue.ref or
            ::listValue.ref or
            ::objectValue.ref

    protected val constValue: Parser<ConstValue> =
        value.flatMap { value ->
            Parser { l ->
                if (!value.isConstant) l.toError("expected constant value", false)
                else (value as ConstValue).success(0)
            }
        }

    // TODO: https://spec.graphql.org/October2021/#sec-Int-Value
    protected val intValue by regexToken("(-?0)|(-?[1-9][0-9]*)") map { IntValue(it.toLong()) }

    // TODO: https://spec.graphql.org/October2021/#sec-Float-Value exponents
    protected val floatValue by
        regexToken("((-?0)|(-?[1-9][0-9]*))(\\.[0-9]*)") map { FloatValue(it.toDouble()) }

    protected val booleanValue by regexToken("true|false") map { BooleanValue(it.toBoolean()) }

    protected val nullValue by "null".token map { NullValue }

    // TODO: https://spec.graphql.org/October2021/#sec-Enum-Value
    protected val enumValue by
        sName.butNot("true".token, "false".token, nullValue) map { EnumValue(Name(it)) }

    // TODO: https://spec.graphql.org/October2021/#sec-String-Value

    val stringValue: Parser<StringValue> = string map { StringValue(it) }

    protected val listValue by
        "[" * value.zeroOrMoreSeparatedBy(",".opt) * "]" map { ListValue(it) }

    val objectValue by
        "{" * ::objectField.ref.zeroOrMoreSeparatedBy(",".opt) * "}" map
            {
                ObjectValue(linkedMapOf(*it.toTypedArray()))
            }

    protected val objectField by name * ":" * value map { (name, value) -> name to value }

    // 2.10 Variables https://spec.graphql.org/October2021/#sec-Language.Variables

    protected val variable by "$" * name map { Variable(it) }

    protected val variableDefinitions: Parser<IList<VariableDefinition>> by
        ("(" * ::variableDefinition.ref.zeroOrMore * ")").opt map { it ?: IList.Nil }

    protected val variableDefinition by
        variable * ":" * ::type.ref * ::defaultValue.ref.opt * ::directives.ref map
            { (v, type, defaultValue, directives) ->
                VariableDefinition(v, type, defaultValue, directives)
            }

    protected val defaultValue by "=" * constValue

    // 2.11 Type References https://spec.graphql.org/October2021/#sec-Type-References

    protected val type by ::nonNullType.ref.attempt() or ::listType.ref or ::namedType.ref

    protected val namedType: Parser<NamedType> by name.map { NamedType(it) }

    protected val listType: Parser<ListType> by "[" * ::type.ref * "]" map { ListType(it) }

    protected val nonNullType by (namedType * "!") or (listType * "!") map { NonNullType(it) }

    // 2.12 Directives https://spec.graphql.org/October2021/#sec-Language.Directives

    protected val directives: Parser<IList<Directive>> by ::directive.ref.zeroOrMore

    protected val directive: Parser<Directive> by
        "@" * name * arguments.opt map
            { (name, args) ->
                Directive(name, args?.toMap() ?: emptyMap())
            }
}
