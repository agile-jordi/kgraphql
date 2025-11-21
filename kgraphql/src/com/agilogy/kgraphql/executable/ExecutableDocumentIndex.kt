package com.agilogy.kgraphql.executable

import com.agilogy.arrow.utils.IdentityMap
import com.agilogy.kgraphql.common.Directive
import com.agilogy.kgraphql.common.Name
import com.agilogy.kgraphql.common.NamedType
import com.agilogy.kgraphql.schema.DirectiveDefinition
import com.agilogy.kgraphql.schema.FieldDefinition
import com.agilogy.kgraphql.schema.InputValueDefinition
import com.agilogy.kgraphql.schema.OutputTypeDefinitionWithFields
import com.agilogy.kgraphql.schema.SchemaDocument
import com.agilogy.kgraphql.schema.TypeDefinition

class ExecutableDocumentIndex(doc: ExecutableDocument, val schemaDocument: SchemaDocument) {

    internal val selectionOwners: Map<Selection, HasSelectionSet>

    internal val argumentOwners: Map<Name, Field>

    internal val directiveArgumentOwners: Map<Name, Directive>

    internal val directiveOwners: Map<Directive, HasDirectives>

    // We want a map that uses === instead of ==
    init {
        val selectionOwners = IdentityMap<Selection, HasSelectionSet>()
        this.selectionOwners = selectionOwners
        val directiveOwners = IdentityMap<Directive, HasDirectives>()
        this.directiveOwners = directiveOwners
        val argumentOwners = IdentityMap<Name, Field>()
        this.argumentOwners = argumentOwners
        val directiveArgumentOwners = IdentityMap<Name, Directive>()
        this.directiveArgumentOwners = directiveArgumentOwners
        fun indexDirective(owner: HasDirectives, directive: Directive) {
            directiveOwners[directive] = owner
            directive.arguments.forEach { argument ->
                directiveArgumentOwners[argument.key] = directive
            }
        }

        fun indexSelection(owner: HasSelectionSet, selection: Selection) {
            selectionOwners[selection] = owner
            selection.directives.forEach { indexDirective(selection, it) }
            when (selection) {
                is Field -> {
                    selection.selectionSet?.selections?.forEach { indexSelection(selection, it) }
                    selection.arguments.keys.forEach { argumentOwners[it] = selection }
                }

                is FragmentSpread -> {}
                is InlineFragment -> {
                    selection.selectionSet.selections.forEach { indexSelection(selection, it) }
                }
            }
        }

        doc.definitions.forEach { executableDefinition ->
            executableDefinition.selectionSet.selections.forEach { selection ->
                indexSelection(executableDefinition, selection)
            }
        }
    }
}

context(index: ExecutableDocumentIndex)
val Selection.owner: HasSelectionSet
    get() = index.selectionOwners[this]!! // TODO: Handle errors

context(index: ExecutableDocumentIndex)
val HasSelectionSet.type: OutputTypeDefinitionWithFields
    get() =
        when (this) {
            is FragmentDefinition -> typeCondition.innerType.definition
            is OperationDefinition ->
                index.schemaDocument.schemaDefinition
                    .rootOperationTypeDefinition(operationType)
                    ?.typeName
                    ?.innerType
                    ?.definition!! // TODO: Handle errors
            is Field -> definition
            is InlineFragment -> typeCondition?.innerType?.definition ?: owner.type
        }
            as OutputTypeDefinitionWithFields // TODO: Handle cast errors

context(index: ExecutableDocumentIndex)
val NamedType.definition: TypeDefinition
    get() = index.schemaDocument.type(this.name)!! // TODO: Handle errors

context(index: ExecutableDocumentIndex)
val Field.definition: FieldDefinition
    get() = owner.type.field(this.name)!! // TODO: Handle errors

context(index: ExecutableDocumentIndex)
val Name.argumentOwner: Field
    get() = index.argumentOwners[this]!! // TODO: Handle errors

context(index: ExecutableDocumentIndex)
val Name.argumentDefinition: InputValueDefinition
    get() =
        argumentOwner.definition.arguments.singleOrNull { it.name == this }!! // TODO: Handle errors

context(index: ExecutableDocumentIndex)
val Name.directiveArgumentOwner: Directive
    get() = index.directiveArgumentOwners[this]!! // TODO: Handle errors

context(index: ExecutableDocumentIndex)
val Name.directiveArgumentDefinition: InputValueDefinition
    get() =
        directiveArgumentOwner.definition.arguments.singleOrNull {
            it.name == this
        }!! // TODO: Handle errors

context(index: ExecutableDocumentIndex)
val Directive.definition: DirectiveDefinition
    get() = index.schemaDocument.directive(name)!! // TODO: Handle errors
