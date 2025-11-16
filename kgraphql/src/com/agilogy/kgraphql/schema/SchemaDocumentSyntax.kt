package com.agilogy.kgraphql.schema

import arrow.core.nonEmptyListOf
import com.agilogy.kgraphql.common.ConstValue
import com.agilogy.kgraphql.common.Directive
import com.agilogy.kgraphql.common.DirectiveSyntax
import com.agilogy.kgraphql.common.Name
import com.agilogy.kgraphql.common.NamedType
import com.agilogy.kgraphql.common.Type
import com.agilogy.kgraphql.common.TypeSyntax
import com.agilogy.kgraphql.common.ValueSyntax

class SchemaDocumentSyntax private constructor() : DirectiveSyntax, ValueSyntax, TypeSyntax {
    fun String.fieldDefinition(type: Type, description: String? = null): FieldDefinition =
        FieldDefinition(Name(this), type, description = description)

    operator fun FieldDefinition.invoke(
        vararg inputValueDefinition: InputValueDefinition
    ): FieldDefinition {
        require(arguments.isEmpty()) { "Field already has arguments" }
        return copy(arguments = inputValueDefinition.toList())
    }

    fun FieldDefinition.directives(vararg directives: Directive): FieldDefinition {
        require(this.directives.isEmpty()) { "Field already has directives" }
        return copy(directives = directives.toList())
    }

    fun String.argument(type: Type, default: ConstValue? = null, description: String? = null) =
        InputValueDefinition(Name(this), type, default, description = description)

    fun NamedType.directives(vararg directives: Directive) =
        TypeBuilder(this, directives = directives.toList())

    data class TypeBuilder(
        val namedType: NamedType,
        val description: String? = null,
        val directives: List<Directive> = emptyList(),
        val implements: List<NamedType> = emptyList(),
    ) {
        fun implements(vararg interfaces: NamedType): TypeBuilder {
            require(implements.isEmpty()) { "Type already implements interfaces" }
            return copy(implements = interfaces.toList())
        }

        operator fun invoke(fieldsH: FieldDefinition, vararg fieldsT: FieldDefinition) =
            ObjectTypeDefinition(
                namedType.name,
                nonEmptyListOf(fieldsH, *fieldsT),
                implements,
                directives,
                description,
            )
    }

    fun String.type(description: String?) = TypeBuilder(NamedType(Name(this)), description)

    fun schemaDocumentOf(
        definitionsH: TypeSystemDefinitionOrExtension,
        vararg definitionsT: TypeSystemDefinitionOrExtension,
    ) = SchemaDocument(nonEmptyListOf(definitionsH, *definitionsT))

    companion object {
        fun <A> graphQl(block: SchemaDocumentSyntax.() -> A): A = block(SchemaDocumentSyntax())
    }
}
