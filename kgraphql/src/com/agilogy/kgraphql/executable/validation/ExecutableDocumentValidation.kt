package com.agilogy.kgraphql.executable.validation

import arrow.core.toNonEmptyListOrThrow
import com.agilogy.kgraphql.common.Path
import com.agilogy.kgraphql.executable.ExecutableDefinition
import com.agilogy.kgraphql.executable.ExecutableDocument
import com.agilogy.kgraphql.executable.Field
import com.agilogy.kgraphql.executable.FragmentDefinition
import com.agilogy.kgraphql.executable.FragmentSpread
import com.agilogy.kgraphql.executable.InlineFragment
import com.agilogy.kgraphql.executable.OperationDefinition
import com.agilogy.kgraphql.executable.Selection
import com.agilogy.kgraphql.executable.SelectionSet
import com.agilogy.kgraphql.schema.ObjectTypeDefinition
import com.agilogy.kgraphql.schema.OutputTypeDefinitionWithFields
import com.agilogy.kgraphql.schema.SchemaDocument
import com.agilogy.kgraphql.schema.definition

context(schema: SchemaDocument)
fun ExecutableDocument.validate(): List<ExecutableDocumentValidationError> =
    listOfNotNull(
            // 5.2 Operations
            // 5.2.1 Named Operation Definitions
            // 5.2.1.1 Operation Name Uniqueness
            // https://spec.graphql.org/October2021/#sec-Operation-Name-Uniqueness
            operations
                .mapNotNull { it.takeIf { it.name != null } }
                .groupBy { it.name }
                .filter { it.value.size > 1 }
                .mapNotNull { (name, operations) ->
                    DuplicateOperationName(name!!, operations.toNonEmptyListOrThrow())
                },
            // 5.2.2 Anonymous Operation Definitions
            // 5.2.2.1 Lone Anonymous Operation
            // https://spec.graphql.org/October2021/#sec-Lone-Anonymous-Operation
            listOf(AnonymousNotSingleOperation).takeIf {
                operations.size > 1 && operations.any { it.name == null }
            },
            // 5.2.3 Subscription Operation Definitions
            // https://spec.graphql.org/October2021/#sec-Subscription-Operation-Definitions
            // TODO

            definitions.toList().flatMap { it.validate() },
        )
        .flatten()

context(schema: SchemaDocument)
fun ExecutableDefinition.validate(): List<ExecutableDocumentValidationError> =
    when (this) {
        is FragmentDefinition -> this.validate()
        is OperationDefinition -> this.validate()
    }

context(schema: SchemaDocument)
fun OperationDefinition.validate(): List<ExecutableDocumentValidationError> {
    val type = schema.schemaDefinition.rootOperationTypeDefinition(operationType)?.typeName
    return if (type == null) listOf(UnsupportedOperation(operationType))
    else selectionSet.validate(Path.root / nameOrId, type.definition as ObjectTypeDefinition)
}

context(schema: SchemaDocument)
fun FragmentDefinition.validate(): List<ExecutableDocumentValidationError> {
    val type = typeCondition.definition as OutputTypeDefinitionWithFields
    return selectionSet.validate(Path.root / name, type)
}

context(schema: SchemaDocument)
fun SelectionSet.validate(
    path: Path,
    type: OutputTypeDefinitionWithFields,
): List<ExecutableDefinitionValidationError> =
    selections.toList().flatMap { it.validate(path, type) }

context(schema: SchemaDocument)
fun Selection.validate(
    path: Path,
    type: OutputTypeDefinitionWithFields,
): List<ExecutableDefinitionValidationError> =
    when (this) {
        is Field -> validateField(path, type)
        is FragmentSpread -> validateFragmentSpread()
        is InlineFragment -> validateInlineFragment(path, type)
    }

context(schema: SchemaDocument)
fun Field.validateField(
    parentPath: Path,
    owner: OutputTypeDefinitionWithFields,
): List<ExecutableDefinitionValidationError> {
    val path = parentPath / name
    // 5.3 https://spec.graphql.org/October2021/#sec-Field-Selections
    return owner.field(name)?.let { definition ->
        val type =
            definition.type.innerType.definition
                ?: throw IllegalStateException(
                    "Field $name has unknown inner type ${definition.type.innerType}"
                )
        selectionSet?.let {
            if (type is OutputTypeDefinitionWithFields) it.validate(path, type)
            else listOf(TypeDoesNotAdmitSelection(path, type))
        } ?: emptyList()
        // TODO: Validate arguments
        // v5.4 https://spec.graphql.org/October2021/#sec-Validation.Arguments
    } ?: listOf(FieldDoesNotExist(path, owner))
}

// TODO
fun FragmentSpread.validateFragmentSpread(): List<ExecutableDefinitionValidationError> = emptyList()

context(schema: SchemaDocument)
fun InlineFragment.validateInlineFragment(
    parentPath: Path,
    type: OutputTypeDefinitionWithFields,
): List<ExecutableDefinitionValidationError> {
    val actualType = typeCondition?.let { it.definition as OutputTypeDefinitionWithFields } ?: type
    val segment = "...${typeCondition?.name?.value?.let{" on $it"}}"
    return selectionSet.validate(parentPath / segment, actualType)
}

fun <A> (() -> A).runIf(predicate: (A) -> Boolean): A? = this().takeIf(predicate)
