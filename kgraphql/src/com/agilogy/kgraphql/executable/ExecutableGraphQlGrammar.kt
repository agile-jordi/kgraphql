package com.agilogy.kgraphql.executable

import arrow.core.Either
import arrow.core.NonEmptyList
import com.agilogy.kgraphql.common.CommonGraphQlGrammar
import com.agilogy.kgraphql.common.Name
import com.agilogy.kgraphql.common.NamedType
import com.agilogy.kgraphql.common.OperationType
import com.agilogy.kgraphql.executable.ExecutableGraphQlGrammar.executableDocument
import com.agilogy.kgraphql.schema.SchemaDocument
import com.agilogy.kpc.ParseResult
import com.agilogy.kpc.Parser
import com.agilogy.kpc.Parser.Companion.eof
import com.agilogy.kpc.opt
import com.agilogy.kpc.or
import com.agilogy.kpc.ref
import com.agilogy.kpc.regexToken
import com.agilogy.kpc.times

fun parseGraphQlExecutableDocument(
    schemaDocument: SchemaDocument,
    document: String,
): Either<ParseResult.Error, ExecutableDocument> =
    executableDocument(schemaDocument).parseCompletely(document)

object ExecutableGraphQlGrammar : CommonGraphQlGrammar() {

    // 2.2 https://spec.graphql.org/October2021/#sec-Document

    fun executableDocument(schemaDocument: SchemaDocument): Parser<ExecutableDocument> =
        ws * ::executableDefinition.ref.oneOrMore * eof map
            {
                ExecutableDocument(schemaDocument, it.toNonEmptyList())
            }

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

    // 2.4 https://spec.graphql.org/October2021/#sec-Selection-Sets

    private val selectionSet: Parser<NonEmptyList<Selection>> by
        "{" * ::selection.ref.oneOrMore * "}" map { it.toNonEmptyList() }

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
}
