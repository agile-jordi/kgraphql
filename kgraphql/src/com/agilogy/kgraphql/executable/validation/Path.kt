package com.agilogy.kgraphql.executable.validation

import kotlin.jvm.JvmInline

@JvmInline value class PathSegment(val name: String)

data class Path(val segments: List<PathSegment>) {

    operator fun div(segment: PathSegment) = Path(segments + segment)

    operator fun div(segment: String) = this / PathSegment(segment)

    companion object {
        val root = Path(emptyList())
    }
}

operator fun String.div(segment: String) = Path.root / this / segment
