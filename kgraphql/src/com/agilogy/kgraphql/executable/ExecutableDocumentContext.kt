package com.agilogy.kgraphql.executable

import arrow.core.Either
import arrow.core.raise.either
import com.agilogy.arrow.utils.IdentityMap
import com.agilogy.kgraphql.common.Directive
import com.agilogy.kgraphql.common.Name
import com.agilogy.kgraphql.common.Path
import com.agilogy.kgraphql.executable.validation.ExecutableDocumentValidationError
import com.agilogy.kgraphql.executable.validation.FieldDoesNotExist
import com.agilogy.kgraphql.executable.validation.UnsupportedOperation
import com.agilogy.kgraphql.schema.DirectiveDefinition
import com.agilogy.kgraphql.schema.FieldDefinition
import com.agilogy.kgraphql.schema.InputValueDefinition
import com.agilogy.kgraphql.schema.ObjectTypeDefinition
import com.agilogy.kgraphql.schema.OutputTypeDefinitionWithFields
import com.agilogy.kgraphql.schema.SchemaContext
import com.agilogy.kgraphql.schema.SchemaDocument
import com.agilogy.kgraphql.schema.TypeDefinition
import com.agilogy.kgraphql.schema.definition

class ExecutableDocumentContext(
    val doc: ExecutableDocument,
    override val schemaDocument: SchemaDocument,
) : SchemaContext {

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
                    selection.selectionSet?.forEach { indexSelection(selection, it) }
                    selection.arguments.keys.forEach { argumentOwners[it] = selection }
                }

                is FragmentSpread -> {}
                is InlineFragment -> {
                    selection.selectionSet.forEach { indexSelection(selection, it) }
                }
            }
        }

        doc.definitions.forEach { executableDefinition ->
            executableDefinition.selectionSet.forEach { selection ->
                indexSelection(executableDefinition, selection)
            }
        }
    }
}

context(index: ExecutableDocumentContext)
val HasSelectionSet.path: Path
    get() =
        when (this) {
            is FragmentDefinition -> Path.root / name
            is OperationDefinition -> Path.root / (name ?: operationType.defaultOperationTypeName)
            is Field -> path
            is InlineFragment -> path
        }

context(index: ExecutableDocumentContext)
val Selection.path: Path
    get() =
        when (this) {
            is Field -> path
            is FragmentSpread -> owner.path / name
            is InlineFragment -> path
        }

context(index: ExecutableDocumentContext)
val InlineFragment.path
    get() = owner.path

context(index: ExecutableDocumentContext)
val Field.path
    get() = owner.path / (alias ?: name)

context(index: ExecutableDocumentContext)
val Selection.owner: HasSelectionSet
    get() =
        index.selectionOwners[this]
            ?: throw IllegalArgumentException("Selection $this does not exist")

context(index: ExecutableDocumentContext)
val OperationDefinition.type: Either<UnsupportedOperation, ObjectTypeDefinition>
    get() = either {
        index.schemaDocument.schemaDefinition
            .rootOperationTypeDefinition(operationType)
            .ensureNotNull(UnsupportedOperation(operationType))
            .bind()
            .typeName
            .innerType
            .definition as ObjectTypeDefinition // TODO: Handle errors
    }

context(index: ExecutableDocumentContext)
val HasSelectionSet.type: Either<ExecutableDocumentValidationError, TypeDefinition>
    get() = either {
        val typeDefinition: TypeDefinition =
            when (this@type) {
                is FragmentDefinition -> typeCondition.innerType.definition
                is OperationDefinition -> type.bind()
                is Field -> definition.bind().type.innerType.definition
                is InlineFragment -> typeCondition?.innerType?.definition ?: owner.type.bind()
            }
        typeDefinition
    }

context(index: ExecutableDocumentContext)
val Field.definition: Either<ExecutableDocumentValidationError, FieldDefinition>
    get() = either {
        val ownerType = owner.type.bind() as OutputTypeDefinitionWithFields // TODO: Handle errors
        ownerType.field(name).ensureNotNull(FieldDoesNotExist(path, ownerType.name, name)).bind()
    }

// TODO: Tests from here on:

context(index: ExecutableDocumentContext)
val Name.argumentOwner: Field
    get() = index.argumentOwners[this]!! // TODO: Handle errors

context(index: ExecutableDocumentContext)
val Name.argumentDefinition
    get() = either {
        argumentOwner.definition.bind().arguments.singleOrNull {
            it.name == this@argumentDefinition
        }!! // TODO: Handle errors
    }

context(index: ExecutableDocumentContext)
val Name.directiveArgumentOwner: Directive
    get() = index.directiveArgumentOwners[this]!! // TODO: Handle errors

context(index: ExecutableDocumentContext)
val Name.directiveArgumentDefinition: InputValueDefinition
    get() =
        directiveArgumentOwner.definition.arguments.singleOrNull {
            it.name == this
        }!! // TODO: Handle errors

context(index: ExecutableDocumentContext)
val Directive.definition: DirectiveDefinition
    get() = index.schemaDocument.directive(name)!! // TODO: Handle errors

fun <A : Any, E> A?.ensureNotNull(error: E): Either<E, A> =
    if (this == null) Either.Left(error) else Either.Right(this)
