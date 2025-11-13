package com.agilogy.kpc.common

import com.agilogy.kpc.Location
import kotlin.test.Test
import kotlin.test.assertEquals

class LocationTest {
    @Test
    fun test() {
        val s =
            """
            1:3456789
            2:3456789
            """
                .trimIndent()

        val error = Location(s, 9).toError("Error here", false)
        val shown = error.show()
        val expected =
            """
            1:10: Error here

            1:3456789
                     ^
            """
                .trimIndent()

        assertEquals("\n$expected", "\n$shown")
    }
}
