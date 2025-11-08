package com.agilogy.kgraphql.parser

import arrow.core.NonEmptyList
import arrow.core.tail
import com.agilogy.kgraphql.Argument
import com.agilogy.kgraphql.BooleanValue
import com.agilogy.kgraphql.Definition
import com.agilogy.kgraphql.Directive
import com.agilogy.kgraphql.Directives
import com.agilogy.kgraphql.Document
import com.agilogy.kgraphql.EnumTypeDefinition
import com.agilogy.kgraphql.EnumValue
import com.agilogy.kgraphql.EnumValueDefinition
import com.agilogy.kgraphql.ExecutableDefinition
import com.agilogy.kgraphql.ExecutableDirectiveLocation
import com.agilogy.kgraphql.ExecutableDocument
import com.agilogy.kgraphql.Field
import com.agilogy.kgraphql.FieldDefinition
import com.agilogy.kgraphql.FloatValue
import com.agilogy.kgraphql.FragmentDefinition
import com.agilogy.kgraphql.FragmentSpread
import com.agilogy.kgraphql.InlineFragment
import com.agilogy.kgraphql.InputValueDefinition
import com.agilogy.kgraphql.IntValue
import com.agilogy.kgraphql.ListType
import com.agilogy.kgraphql.ListValue
import com.agilogy.kgraphql.Name
import com.agilogy.kgraphql.NamedType
import com.agilogy.kgraphql.NullValue
import com.agilogy.kgraphql.ObjectField
import com.agilogy.kgraphql.ObjectTypeDefinition
import com.agilogy.kgraphql.ObjectValue
import com.agilogy.kgraphql.OperationDefinition
import com.agilogy.kgraphql.OperationType
import com.agilogy.kgraphql.RootOperationTypeDefinition
import com.agilogy.kgraphql.ScalarTypeDefinition
import com.agilogy.kgraphql.ScalarTypeExtension
import com.agilogy.kgraphql.SchemaDefinition
import com.agilogy.kgraphql.SchemaExtension
import com.agilogy.kgraphql.Selection
import com.agilogy.kgraphql.SelectionSet
import com.agilogy.kgraphql.StringValue
import com.agilogy.kgraphql.TypeDefinition
import com.agilogy.kgraphql.TypeExtension
import com.agilogy.kgraphql.TypeSystemDefinition
import com.agilogy.kgraphql.TypeSystemDefinitionOrExtension
import com.agilogy.kgraphql.TypeSystemDirectiveLocation
import com.agilogy.kgraphql.TypeSystemDocument
import com.agilogy.kgraphql.Value
import com.agilogy.kgraphql.Variable
import com.agilogy.kgraphql.VariableDefinition
import com.agilogy.kgraphql.parser.StringParser.string
import kotlin.enums.enumEntries
import me.alllex.parsus.parser.Grammar
import me.alllex.parsus.parser.Parser
import me.alllex.parsus.parser.map
import me.alllex.parsus.parser.or
import me.alllex.parsus.parser.times
import me.alllex.parsus.parser.unaryMinus
import me.alllex.parsus.token.LiteralToken
import me.alllex.parsus.token.Token
import me.alllex.parsus.token.literalToken
import me.alllex.parsus.token.regexToken

object GraphQlGrammar : Grammar<ExecutableDocument>() {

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
    private val dollar by literalToken("$")
    private val excl by literalToken("!")
    private val equals by literalToken("=")
    private val at by literalToken("@")
    private val amp by literalToken("&")

    private val nameToken: Token by regexToken("[A-Za-z][A-Za-z0-9]*", name = "name")
    private val nullToken by literalToken("null")
    private val trueToken by literalToken("true")
    private val falseToken by literalToken("false")
    private val name by nameToken map { Name(it.text) }

    // 2.2 https://spec.graphql.org/October2021/#sec-Document

    val document: Parser<Document> by
        ::definition.oneOrMore map
            {
                object : Document() {
                    override val definitions: NonEmptyList<Definition> = it
                }
            }

    private val definition: Parser<Definition> by
        ::executableDefinition or ::typeSystemDefinitionOrExtension

    private val executableDocument: Parser<ExecutableDocument> by
        ::executableDefinition.oneOrMore map { ExecutableDocument(it) }

    private val executableDefinition: Parser<ExecutableDefinition> by
        ::operationDefinition or ::fragmentDefinition

    // 2.3 https://spec.graphql.org/October2021/#sec-Language.Operations

    private val operationDefinition: Parser<OperationDefinition> by
        ::typedOperation or ::selectionSet.map { OperationDefinition(OperationType.QUERY, it) }

    private val typedOperation: Parser<OperationDefinition> by
        ::operationType.ref *
            name.opt *
            ::variableDefinitions.ref *
            ::directives.ref *
            ::selectionSet.ref map
            { (opType, name, variables, directives, sel) ->
                OperationDefinition(opType, sel, name, variables, directives)
            }

    private val operationType: Parser<OperationType> by parseEnum { label }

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
                    arguments = args?.toMap() ?: emptyMap(),
                    selectionSet = sel,
                )
            }

    // 2.6 https://spec.graphql.org/October2021/#sec-Language.Arguments

    private val arguments: Parser<List<Argument>> by -lparen * ::argument.oneOrMore * -rparen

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
            // floatValue must go before intValue
            ::floatValue or
            ::intValue or
            ::stringValue or
            ::booleanValue or
            ::nullValue or
            ::enumValue or
            ::listValue or
            ::objectValue

    // TODO: https://spec.graphql.org/October2021/#sec-Int-Value
    private val intValue by
        regexToken("(-?0)|(-?[1-9][0-9]*)", name = "int") map { IntValue(it.text.toLong()) }

    // TODO: https://spec.graphql.org/October2021/#sec-Float-Value exponents
    private val floatValue by
        regexToken("((-?0)|(-?[1-9][0-9]*))(\\.[0-9]*)", name = "float") map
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

    val stringValue = string map { StringValue(it) }

    private val listValue by -lsqb * value.zeroOrMore * -rsqb map { ListValue(it) }

    val objectValue by
        -lbrace * ::objectField.zeroOrMore * -rbrace map
            {
                ObjectValue(linkedMapOf(*it.toTypedArray()))
            }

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

    private val directives: Parser<Directives> by ::directive.zeroOrMore

    private val directive: Parser<Directive> by
        -at * name * arguments.opt map
            { (name, args) ->
                Directive(name, args?.toMap() ?: emptyMap())
            }

    // ---------------------------------------------------------------------------

    // 3 Type System

    val typeSystemDocument = ::typeSystemDefinition.oneOrMore map { TypeSystemDocument(it) }

    // TODO: Directives
    private val typeSystemDefinition: Parser<TypeSystemDefinition> by
        ::schemaDefinition or ::typeDefinition // or ::directiveDefinition

    // 3.1 Type System Extensions

    private val typeSystemDefinitionOrExtension: Parser<TypeSystemDefinitionOrExtension> =
        ::typeSystemDefinition or ::typeSystemExtension

    private val typeSystemExtension by ::schemaExtension or ::typeExtension

    override val root: Parser<ExecutableDocument> by executableDocument

    // 3.2 Description

    private val description by string

    // 3.3 Schema

    private val schemaDefinition by
        description.opt *
            -literalToken("schema") *
            directives *
            -lbrace *
            ::rootOperationTypeDefinition.oneOrMore *
            -rbrace map
            { (description, directives, rootOperationTypes) ->
                SchemaDefinition(
                    description = description,
                    directives = directives,
                    rootOperationTypeDefinitions = rootOperationTypes,
                )
            }

    private val rootOperationTypeDefinition by
        operationType * -colon * namedType map
            { (operationType, namedType) ->
                RootOperationTypeDefinition(operationType, namedType)
            }

    // 3.3.2 Schema Extension

    private val schemaExtension by
        -literalToken("extend") *
            -literalToken("schema") *
            directives *
            (-lbrace * ::rootOperationTypeDefinition.oneOrMore * -rbrace).opt map
            { (directives, rootOperationTypes) ->
                SchemaExtension(directives, rootOperationTypes ?: emptyList())
            }

    // 3.4 Types https://spec.graphql.org/October2021/#sec-Types

    private val typeDefinition: Parser<TypeDefinition> by
        ::scalarTypeDefinition or
            //            or ::scalarTypeDefinition
            ::objectTypeDefinition or
            //            or ::interfaceTypeDefinition
            //            or ::unionTypeDefinition
            ::enumTypeDefinition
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
        description.opt * -literalToken("scalar") * name * directives map
            { (description, name, directives) ->
                ScalarTypeDefinition(description, name, directives)
            }

    private val scalarTypeExtension: Parser<TypeExtension> by
        -literalToken("extend") * -literalToken("scalar") * name * directives map
            { (name, directives) ->
                ScalarTypeExtension(name, directives)
            }

    // 3.6 Objects https://spec.graphql.org/October2021/#sec-Objects

    val objectTypeDefinition by
        description.opt *
            -literalToken("type") *
            name *
            ::implementsInterfaces.opt *
            directives *
            ::fieldsDefinition.ref map
            { (description, name, interfaces, directives, fields) ->
                ObjectTypeDefinition(
                    description,
                    name,
                    interfaces ?: emptyList(),
                    directives,
                    fields,
                )
            }

    private val implementsInterfaces by
        -literalToken("implements") * -amp.opt * ::namedType.separatedBy(amp)

    private val fieldsDefinition = -lbrace * ::fieldDefinition.oneOrMore * -rbrace

    val fieldDefinition by
        description.opt * name * ::argumentsDefinition.opt * -colon * type * directives map
            { (description, name, arguments, type, directives) ->
                FieldDefinition(description, name, arguments ?: emptyList(), type, directives)
            }

    // 3.6.1

    private val argumentsDefinition by -lparen * ::inputValueDefinition.ref.oneOrMore * -rparen

    private val inputValueDefinition by
        description.opt * name * -colon * ::type.ref * defaultValue.opt * directives map
            { (description, name, type, defaultValue, directives) ->
                InputValueDefinition(description, name, type, defaultValue, directives)
            }

    // 3.9 Enums

    private val enumTypeDefinition by
        description.opt * -literalToken("enum") * name * directives * ::enumValuesDefinition.opt map
            { (description, name, directives, values) ->
                EnumTypeDefinition(description, name, directives, values ?: emptyList())
            }

    private val enumValuesDefinition by -lbrace * ::enumValueDefinition.oneOrMore * -rbrace

    private val enumValueDefinition by
        description.opt * enumValue * ::directives.ref map
            { (description, values, directives) ->
                EnumValueDefinition(description, values.name, directives)
            }

    // 3.13 Directives

    private val directiveDefinition by
        description.opt *
            -literalToken("directive") *
            -at *
            name *
            arguments.opt *
            literalToken("repeatable").opt *
            literalToken("on") *
            ::directiveLocations.ref

    private val directiveLocations by ::directiveLocation.oneOrMore

    private val directiveLocation by ::executableDirectiveLocation or ::typeSystemDirectiveLocation

    private val executableDirectiveLocation: Parser<ExecutableDirectiveLocation> by parseEnum()

    private val typeSystemDirectiveLocation: Parser<TypeSystemDirectiveLocation> by parseEnum()
}

private inline fun <reified E : Enum<E>> parseEnum(
    noinline literal: E.() -> String = { name }
): Parser<E> {
    val entries = enumEntries<E>()
    return entries.tail().fold(entries.first().parser(literal)) { acc, e ->
        acc or e.parser(literal)
    }
}

private fun <E : Enum<E>> E.parser(literal: E.() -> String): Parser<E> =
    LiteralToken(literal()).map { this@parser }
