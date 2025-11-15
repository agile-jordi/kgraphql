package com.agilogy.kgraphql.schema

import arrow.core.Either
import arrow.core.NonEmptyList
import com.agilogy.kgraphql.common.CommonGraphQlGrammar
import com.agilogy.kpc.ParseResult
import com.agilogy.kpc.Parser
import com.agilogy.kpc.Parser.Companion.eof
import com.agilogy.kpc.opt
import com.agilogy.kpc.or
import com.agilogy.kpc.parseEnum
import com.agilogy.kpc.ref
import com.agilogy.kpc.times
import com.agilogy.kpc.token

fun parseGraphQlSchemaDocument(document: String): Either<ParseResult.Error, SchemaDocument> =
    SchemaGraphQlGrammar.typeSystemDocument.parseCompletely(document)

object SchemaGraphQlGrammar : CommonGraphQlGrammar() {

    // 3 Type System
    // https://spec.graphql.org/October2021/#sec-Type-System

    val typeSystemDocument: Parser<SchemaDocument> =
        ws * ::typeSystemDefinition.ref.oneOrMore * eof map { SchemaDocument(it.toNonEmptyList()) }

    private val typeSystemDefinition: Parser<TypeSystemDefinition> by
        ::description.ref.opt *
            (::schemaDefinition.ref or ::typeDefinition.ref or ::directiveDefinition.ref) map
            { (description, typeDefinition) ->
                typeDefinition.withDescription(description)
            }

    // 3.1 Type System Extensions
    // https://spec.graphql.org/October2021/#sec-Type-System-Extensions

    private val typeSystemDefinitionOrExtension: Parser<TypeSystemDefinitionOrExtension> =
        ::typeSystemDefinition.ref or ::typeSystemExtension.ref

    private val typeSystemExtension by ::schemaExtension.ref or ::typeExtension.ref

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
            ::objectTypeDefinition.ref or
            ::interfaceTypeDefinition.ref or
            ::unionTypeDefinition.ref or
            ::enumTypeDefinition.ref or
            ::inputObjectTypeDefinition.ref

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
        "type" * name * ::implementsInterfaces.ref.opt * directives.opt * ::fieldsDefinition.ref map
            { (name, interfaces, directives, fields) ->
                ObjectTypeDefinition(
                    name,
                    fields.toNonEmptyList(),
                    interfaces ?: emptyList(),
                    directives ?: emptyList(),
                )
            }

    private val implementsInterfaces by
        "implements" * "&".opt * ::namedType.ref.zeroOrMoreSeparatedBy("&".token)

    private val fieldsDefinition = "{" * ::fieldDefinition.ref.oneOrMore * "}"

    val fieldDefinition: Parser<FieldDefinition> by
        description.opt * name * ::argumentsDefinition.ref.opt * ":" * type * directives map
            { (description, name, arguments, type, directives) ->
                FieldDefinition(
                    name,
                    type,
                    arguments?.toList() ?: emptyList(),
                    directives,
                    description,
                )
            }

    // 3.6.1

    private val argumentsDefinition by "(" * ::inputValueDefinition.ref.oneOrMore * ")"

    private val inputValueDefinition: Parser<InputValueDefinition> by
        description.opt * name * ":" * ::type.ref * defaultValue.opt * directives map
            { (description, name, type, defaultValue, directives) ->
                InputValueDefinition(name, type, defaultValue, directives, description)
            }

    // 3.7 Interfaces
    // https://spec.graphql.org/October2021/#sec-Interfaces

    private val interfaceTypeDefinition: Parser<InterfaceTypeDefinition> by
        "interface" * name * implementsInterfaces.opt * directives * fieldsDefinition.opt map
            { (name, implements, directives, fields) ->
                InterfaceTypeDefinition(
                    name,
                    fields?.toList() ?: emptyList(),
                    implements ?: emptyList(),
                    directives,
                )
            }

    // 3.8 Unions
    // https://spec.graphql.org/October2021/#sec-Unions

    private val unionTypeDefinition: Parser<UnionTypeDefinition> by
        "union" * name * directives * ::unionMemberTypes.ref map
            { (name, directives, memberTypes) ->
                UnionTypeDefinition(name, memberTypes.toNonEmptyList(), directives)
            }

    private val unionMemberTypes by "=" * "|".opt * namedType.oneOrMoreSeparatedBy("|".token)

    // 3.9 Enums

    private val enumTypeDefinition: Parser<EnumTypeDefinition> by
        "enum" * name * directives * ::enumValuesDefinition.ref.opt map
            { (name, directives, values) ->
                EnumTypeDefinition(name, values ?: emptyList(), directives)
            }

    private val enumValuesDefinition: Parser<NonEmptyList<EnumValueDefinition>> by
        "{" * ::enumValueDefinition.ref.oneOrMore * "}"

    private val enumValueDefinition: Parser<EnumValueDefinition> by
        description.opt * enumValue * ::directives.ref map
            { (description, values, directives) ->
                EnumValueDefinition(values.name, directives, description)
            }

    // 3.10 Input Objects
    // https://spec.graphql.org/October2021/#sec-Input-Objects

    private val inputObjectTypeDefinition by
        // inputFieldsDefinition are optional acording to the spec grammar but then are required by
        // the validation rules
        "input" * name * directives * ::inputFieldsDefinition.ref map
            { (name, directives, fields) ->
                InputObjectTypeDefinition(name, fields, directives)
            }

    private val inputFieldsDefinition by "{" * inputValueDefinition.oneOrMore * "}"

    // 3.13 Directives

    private val directiveDefinition: Parser<DirectiveDefinition> by
        description.opt *
            "directive" *
            "@" *
            name *
            argumentsDefinition.opt *
            repeatable.opt *
            "on" *
            ::directiveLocations.ref map
            { (description, name, arguments, repeatable, locations) ->
                DirectiveDefinition(
                    name,
                    locations,
                    arguments?.toList() ?: emptyList(),
                    repeatable != null,
                    description,
                )
            }

    private val directiveLocations by
        "|".opt * ::directiveLocation.ref.oneOrMoreSeparatedBy("|".token)

    private val directiveLocation: Parser<DirectiveLocation> by
        ::typeSystemDirectiveLocation.ref or ::executableDirectiveLocation.ref

    private val executableDirectiveLocation: Parser<ExecutableDirectiveLocation> by parseEnum()

    private val typeSystemDirectiveLocation: Parser<TypeSystemDirectiveLocation> by parseEnum()
}
