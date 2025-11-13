package com.agilogy.kgraphql.parser

import arrow.core.Either
import arrow.core.tail
import com.agilogy.kgraphql.domain.Directive
import com.agilogy.kgraphql.domain.Name
import com.agilogy.kgraphql.domain.OperationType
import com.agilogy.kgraphql.domain.type.ListType
import com.agilogy.kgraphql.domain.type.NamedType
import com.agilogy.kgraphql.domain.value.BooleanValue
import com.agilogy.kgraphql.domain.value.EnumValue
import com.agilogy.kgraphql.domain.value.FloatValue
import com.agilogy.kgraphql.domain.value.IntValue
import com.agilogy.kgraphql.domain.value.ListValue
import com.agilogy.kgraphql.domain.value.NullValue
import com.agilogy.kgraphql.domain.value.ObjectField
import com.agilogy.kgraphql.domain.value.ObjectValue
import com.agilogy.kgraphql.domain.value.StringValue
import com.agilogy.kgraphql.domain.value.Value
import com.agilogy.kgraphql.domain.value.Variable
import com.agilogy.kgraphql.executable.Argument
import com.agilogy.kgraphql.executable.ExecutableDefinition
import com.agilogy.kgraphql.executable.ExecutableDocument
import com.agilogy.kgraphql.executable.Field
import com.agilogy.kgraphql.executable.FragmentDefinition
import com.agilogy.kgraphql.executable.FragmentSpread
import com.agilogy.kgraphql.executable.InlineFragment
import com.agilogy.kgraphql.executable.OperationDefinition
import com.agilogy.kgraphql.executable.Selection
import com.agilogy.kgraphql.executable.SelectionSet
import com.agilogy.kgraphql.executable.VariableDefinition
import com.agilogy.kgraphql.schema.DirectiveDefinition
import com.agilogy.kgraphql.schema.EnumTypeDefinition
import com.agilogy.kgraphql.schema.EnumValueDefinition
import com.agilogy.kgraphql.schema.ExecutableDirectiveLocation
import com.agilogy.kgraphql.schema.FieldDefinition
import com.agilogy.kgraphql.schema.InputValueDefinition
import com.agilogy.kgraphql.schema.ObjectTypeDefinition
import com.agilogy.kgraphql.schema.RootOperationTypeDefinition
import com.agilogy.kgraphql.schema.ScalarTypeDefinition
import com.agilogy.kgraphql.schema.ScalarTypeExtension
import com.agilogy.kgraphql.schema.SchemaDefinition
import com.agilogy.kgraphql.schema.SchemaDocument
import com.agilogy.kgraphql.schema.SchemaExtension
import com.agilogy.kgraphql.schema.TypeDefinition
import com.agilogy.kgraphql.schema.TypeExtension
import com.agilogy.kgraphql.schema.TypeSystemDefinition
import com.agilogy.kgraphql.schema.TypeSystemDefinitionOrExtension
import com.agilogy.kgraphql.schema.TypeSystemDirectiveLocation
import com.agilogy.kpc.IList
import com.agilogy.kpc.INonEmptyList
import com.agilogy.kpc.ParseResult
import com.agilogy.kpc.Parser
import com.agilogy.kpc.ParserSyntax
import com.agilogy.kpc.literalToken
import com.agilogy.kpc.opt
import com.agilogy.kpc.or
import com.agilogy.kpc.quotedString
import com.agilogy.kpc.ref
import com.agilogy.kpc.times
import com.agilogy.kpc.token
import com.agilogy.kpc.trippleQuotedString
import kotlin.enums.enumEntries

fun parseGraphQlExecutableDocument(
    document: String
): Either<ParseResult.Error, ExecutableDocument> =
    GraphQlKGrammar.executableDocument.parseCompletely(document)

fun parseGraphQlSchemaDocument(document: String): Either<ParseResult.Error, SchemaDocument> =
    GraphQlKGrammar.typeSystemDocument.parseCompletely(document)

object GraphQlKGrammar : ParserSyntax {

    // Lexer
    @Suppress("unused") private val ws by regexToken("[\\s\\,]+")

    private val repeatable = literalToken("repeatable")
    private val sName by regexToken("[A-Za-z][A-Za-z0-9]*")
    private val name by sName map { Name(it) }
    private val string = (trippleQuotedString or quotedString).token

    // 2.2 https://spec.graphql.org/October2021/#sec-Document

    val executableDocument: Parser<ExecutableDocument> by
        ::executableDefinition.ref.oneOrMore map { ExecutableDocument(it.toNonEmptyList()) }

    private val executableDefinition: Parser<ExecutableDefinition> by
        ::operationDefinition.ref or ::fragmentDefinition.ref

    // 2.3 https://spec.graphql.org/October2021/#sec-Language.Operations

    private val operationDefinition: Parser<OperationDefinition> by
        ::typedOperation.ref or
            ::selectionSet.ref.map { OperationDefinition(OperationType.QUERY, it) }

    private val typedOperation: Parser<OperationDefinition> by
        ::operationType.ref *
            name.opt *
            ::variableDefinitions.ref *
            ::directives.ref *
            ::selectionSet.ref map
            { (opType, name, variables, directives, sel) ->
                OperationDefinition(opType, sel, name, variables, directives)
            } scope
            "typedOperation"

    private val operationType: Parser<OperationType> by parseEnum { label }

    // 2.4 https://spec.graphql.org/October2021/#sec-Selection-Sets

    private val selectionSet: Parser<SelectionSet> by
        "{" * ::selection.ref.oneOrMore * "}" map { SelectionSet(it.toNonEmptyList()) }

    private val selection: Parser<Selection> by
        ::field.ref or ::inlineFragment.ref.attempt() or ::fragmentSpread.ref

    // 2.5 https://spec.graphql.org/October2021/#sec-Language.Fields

    private val field: Parser<Field> by
        ::alias.ref.attempt().opt * name.scope("name") * ::arguments.ref.opt * selectionSet.opt map
            { (alias, name, args, sel) ->
                //                val (alias, name) = if (aliasOrName2 == null) null to aliasOrName1
                // else aliasOrName1
                // to aliasOrName2
                Field(
                    name = name,
                    arguments = args?.toMap() ?: emptyMap(),
                    selectionSet = sel,
                    alias,
                )
            }

    // 2.6 https://spec.graphql.org/October2021/#sec-Language.Arguments

    private val arguments: Parser<List<Argument>> by
        ("(" * ::argument.ref.oneOrMoreSeparatedBy(",".opt) * ")").scope("arguments")

    private val argument: Parser<Argument> by
        name * ":" * ::value.ref map { (n, v) -> Argument(n, v) }

    // 2.7 https://spec.graphql.org/October2021/#sec-Field-Alias

    private val alias = name * ":"

    // 2.8 https://spec.graphql.org/October2021/#sec-Language.Fragments

    private val fragmentSpread by "..." * ::fragmentName.ref map { FragmentSpread(it) }

    private val fragmentDefinition: Parser<FragmentDefinition> by
        "fragment" * ::fragmentName.ref * ::typeCondition.ref * ::directives.ref * selectionSet map
            { (fragmentName, on, directives, selectionSet) ->
                FragmentDefinition(fragmentName, on, selectionSet, directives)
            }

    private val fragmentName by regexToken("(?!on$)[A-Za-z][A-Za-z0-9]*") map { Name(it) }

    // 2.8.1 https://spec.graphql.org/October2021/#sec-Type-Conditions

    private val typeCondition: Parser<NamedType> by "on" * name map { NamedType(it) }

    // 2.8.2 https://spec.graphql.org/October2021/#sec-Inline-Fragments

    private val inlineFragment: Parser<InlineFragment> by
        "..." * typeCondition.opt * ::directives.ref * ::selectionSet.ref map
            { (on, directives, selectionSet) ->
                InlineFragment(on, selectionSet, directives)
            }

    // 2.9 https://spec.graphql.org/October2021/#sec-Input-Values
    // TODO https://spec.graphql.org/October2021/#sec-Input-Values
    private val value: Parser<Value> by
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

    // TODO: https://spec.graphql.org/October2021/#sec-Int-Value
    private val intValue by regexToken("(-?0)|(-?[1-9][0-9]*)") map { IntValue(it.toLong()) }

    // TODO: https://spec.graphql.org/October2021/#sec-Float-Value exponents
    private val floatValue by
        regexToken("((-?0)|(-?[1-9][0-9]*))(\\.[0-9]*)") map { FloatValue(it.toDouble()) }

    private val booleanValue by regexToken("true|false") map { BooleanValue(it.toBoolean()) }

    private val nullValue by "null".token map { NullValue }

    // TODO: https://spec.graphql.org/October2021/#sec-Enum-Value
    private val enumValue by
        sName.butNot("true".token, "false".token, nullValue) map { EnumValue(Name(it)) }

    // TODO: https://spec.graphql.org/October2021/#sec-String-Value

    val stringValue: Parser<StringValue> = string map { StringValue(it) }

    private val listValue by "[" * value.zeroOrMoreSeparatedBy(",".opt) * "]" map { ListValue(it) }

    val objectValue by
        "{" * ::objectField.ref.zeroOrMoreSeparatedBy(",".opt) * "}" map
            {
                ObjectValue(linkedMapOf(*it.toTypedArray()))
            }

    private val objectField by name * ":" * value map { (name, value) -> ObjectField(name, value) }

    // 2.10 Variables https://spec.graphql.org/October2021/#sec-Language.Variables

    private val variable by "$" * name map { Variable(it) }

    private val variableDefinitions: Parser<IList<VariableDefinition>> by
        ("(" * ::variableDefinition.ref.zeroOrMore * ")").opt map { it ?: IList.Nil }

    private val variableDefinition by
        variable * ":" * ::type.ref * ::defaultValue.ref.opt * ::directives.ref map
            { (v, type, defaultValue, directives) ->
                VariableDefinition(v, type, defaultValue, directives)
            }

    private val defaultValue by "=" * value

    // 2.11 Type References https://spec.graphql.org/October2021/#sec-Type-References

    private val type by ::nonNullType.ref.attempt() or ::listType.ref or ::namedType.ref

    private val namedType: Parser<NamedType> by name.map { NamedType(it) }

    private val listType: Parser<ListType> by "[" * ::type.ref * "]" map { ListType(it) }

    private val nonNullType by (namedType * "!") or (listType * "!")

    // 2.12 Directives https://spec.graphql.org/October2021/#sec-Language.Directives

    private val directives: Parser<IList<Directive>> by ::directive.ref.zeroOrMore

    private val directive: Parser<Directive> by
        "@" * name * arguments.opt map
            { (name, args) ->
                Directive(name, args?.toMap() ?: emptyMap())
            }

    // ---------------------------------------------------------------------------

    // 3 Type System

    val typeSystemDocument: Parser<SchemaDocument> =
        ::typeSystemDefinition.ref.oneOrMore map { SchemaDocument(it.toNonEmptyList()) }

    // TODO: Directives
    private val typeSystemDefinition: Parser<TypeSystemDefinition> by
        ::description.ref.opt *
            (::schemaDefinition.ref or ::typeDefinition.ref) map // or ::directiveDefinition
            { (description, typeDefinition) ->
                typeDefinition.withDescription(description)
            }

    // 3.1 Type System Extensions

    private val typeSystemDefinitionOrExtension: Parser<TypeSystemDefinitionOrExtension> =
        ::typeSystemDefinition.ref or ::typeSystemExtension.ref

    private val typeSystemExtension by ::schemaExtension.ref or ::typeExtension.ref

    // 3.2 Description

    private val description by string

    // 3.3 Schema

    private val schemaDefinition: Parser<SchemaDefinition> by
        "schema" * directives * "{" * ::rootOperationTypeDefinition.ref.oneOrMore * "}" map
            { (directives, rootOperationTypes) ->
                SchemaDefinition(rootOperationTypes, directives)
            }

    private val rootOperationTypeDefinition by
        operationType * ":" * namedType map
            { (operationType, namedType) ->
                RootOperationTypeDefinition(operationType, namedType)
            }

    // 3.3.2 Schema Extension

    private val schemaExtension: Parser<SchemaExtension> by
        "extend" *
            "schema" *
            directives *
            ("{" * ::rootOperationTypeDefinition.ref.oneOrMore * "}").opt map
            { (directives, rootOperationTypes) ->
                SchemaExtension(rootOperationTypes ?: emptyList(), directives)
            }

    // 3.4 Types https://spec.graphql.org/October2021/#sec-Types

    private val typeDefinition: Parser<TypeDefinition> by
        ::scalarTypeDefinition.ref or
            //            or ::scalarTypeDefinition
            ::objectTypeDefinition.ref or
            //            or ::interfaceTypeDefinition
            //            or ::unionTypeDefinition
            ::enumTypeDefinition.ref
    //            or ::inputObjectTypeDefinition

    // 3.4.3 Type Extensions

    private val typeExtension: Parser<TypeExtension> by ::scalarTypeExtension // or
    //            ::scalarTypeExtension or
    //            ::objectTypeExtension or
    //            ::interfaceTypeExtension or
    //            ::unionTypeExtension or
    //            ::enumTypeExtension or
    //            ::inputObjectTypeExtension

    // 3.5 Scalars https://spec.graphql.org/October2021/#sec-Scalars

    private val scalarTypeDefinition: Parser<ScalarTypeDefinition> by
        "scalar" * name * directives map
            { (name, directives) ->
                ScalarTypeDefinition(name, directives)
            }

    private val scalarTypeExtension: Parser<TypeExtension> by
        "extend" * "scalar" * name * directives map
            { (name, directives) ->
                ScalarTypeExtension(name, directives)
            }

    // 3.6 Objects https://spec.graphql.org/October2021/#sec-Objects

    val objectTypeDefinition: Parser<ObjectTypeDefinition> by
        "type" * name * ::implementsInterfaces.ref.opt * directives * ::fieldsDefinition.ref map
            { (name, interfaces, directives, fields) ->
                ObjectTypeDefinition(
                    name,
                    interfaces ?: emptyList(),
                    fields.toNonEmptyList(),
                    directives,
                )
            }

    private val implementsInterfaces by
        "implements" * "&".opt * ::namedType.ref.zeroOrMoreSeparatedBy("&".token)

    private val fieldsDefinition = "{" * ::fieldDefinition.ref.oneOrMore * "}"

    val fieldDefinition: Parser<FieldDefinition> by
        description.opt * name * ::argumentsDefinition.ref.opt * ":" * type * directives map
            { (description, name, arguments, type, directives) ->
                FieldDefinition(name, type, arguments ?: emptyList(), directives, description)
            }

    // 3.6.1

    private val argumentsDefinition by "(" * ::inputValueDefinition.ref.oneOrMore * ")"

    private val inputValueDefinition: Parser<InputValueDefinition> by
        description.opt * name * ":" * ::type.ref * defaultValue.opt * directives map
            { (description, name, type, defaultValue, directives) ->
                InputValueDefinition(name, type, defaultValue, directives, description)
            }

    // 3.9 Enums

    private val enumTypeDefinition: Parser<EnumTypeDefinition> by
        "enum" * name * directives * ::enumValuesDefinition.ref.opt map
            { (name, directives, values) ->
                EnumTypeDefinition(name, values ?: emptyList(), directives)
            }

    private val enumValuesDefinition: Parser<INonEmptyList<EnumValueDefinition>> by
        "{" * ::enumValueDefinition.ref.oneOrMore * "}"

    private val enumValueDefinition: Parser<EnumValueDefinition> by
        description.opt * enumValue * ::directives.ref map
            { (description, values, directives) ->
                EnumValueDefinition(values.name, directives, description)
            }

    // 3.13 Directives

    private val directiveDefinition: Parser<DirectiveDefinition> by
        description.opt *
            "directive" *
            "@" *
            name *
            arguments.opt *
            repeatable.opt *
            "on" *
            ::directiveLocations.ref map { TODO() }

    private val directiveLocations by ::directiveLocation.ref.oneOrMore

    private val directiveLocation by
        ::executableDirectiveLocation.ref or ::typeSystemDirectiveLocation.ref

    private val executableDirectiveLocation: Parser<ExecutableDirectiveLocation> by parseEnum()

    private val typeSystemDirectiveLocation: Parser<TypeSystemDirectiveLocation> by parseEnum()
}

// object ExecutableGraphQlGrammar : GraphQlGrammar<ExecutableDocument>() {
//    override val rootParser: Parser<ExecutableDocument> = executableDocument
// }
//
// object SchemaGraphQlGrammar : GraphQlGrammar<SchemaDocument>() {
//    override val rootParser: Parser<SchemaDocument> = typeSystemDocument
// }

private inline fun <reified E : Enum<E>> parseEnum(
    noinline literal: E.() -> String = { name }
): Parser<E> {
    val entries = enumEntries<E>()
    return entries.tail().fold(entries.first().parser(literal)) { acc, e ->
        acc or e.parser(literal)
    }
}

private fun <E : Enum<E>> E.parser(literal: E.() -> String): Parser<E> {
    val name = literal()
    return literalToken(name).map { this@parser }
}

fun regexToken(s: String): Parser<String> = regexToken(Regex(s))

fun regexToken(r: Regex): Parser<String> = Parser.regex(r).token

fun <A> Parser<A>.butNot(vararg parsers: Parser<*>) = Parser { l ->
    val res = this.run(l)
    if (res is ParseResult.Error) res
    else {
        val exclusion =
            parsers.firstNotNullOfOrNull { parser -> parser.run(l) as? ParseResult.Success }
        if (exclusion != null)
            l.toError(
                "Unexpected ${l.input.substring(l.offset, l.offset + exclusion.length)}",
                false,
            )
        else res
    }
}
