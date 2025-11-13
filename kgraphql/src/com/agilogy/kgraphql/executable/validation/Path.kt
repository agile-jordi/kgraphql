package com.agilogy.kgraphql.executable.validation

import com.agilogy.kgraphql.domain.Name
import kotlin.jvm.JvmInline

@JvmInline value class PathSegment(val name: String)

data class Path(val segments: List<PathSegment>) {

    operator fun div(segment: PathSegment) = Path(segments + segment)

    operator fun div(segment: String) = this / PathSegment(segment)

    operator fun div(name: Name) = this / PathSegment(name.value)

    companion object {
        val root = Path(emptyList())
    }

    override fun toString(): String = segments.joinToString("/") { it.name }
}
