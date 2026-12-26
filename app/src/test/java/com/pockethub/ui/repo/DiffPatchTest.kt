package com.pockethub.ui.repo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class DiffPatchTest {
    @Test
    fun `parse patch tracks line numbers and skips no newline metadata`() {
        val lines = parsePatch("""@@ -10,2 +20,3 @@ function
 context
-old
+new
\ No newline at end of file
+last""")
        assertEquals(
            listOf(
                DiffLine('@', content = "@@ -10,2 +20,3 @@ function"),
                DiffLine(' ', oldNumber = 10, newNumber = 20, content = "context"),
                DiffLine('-', oldNumber = 11, content = "old"),
                DiffLine('+', newNumber = 21, content = "new"),
                DiffLine('+', newNumber = 22, content = "last"),
            ),
            lines,
        )
    }

    @Test
    fun `parse patch observes cancellation for large inputs`() {
        val patch = buildString {
            append("@@ -1,20000 +1,20000 @@\n")
            repeat(20_000) { append(" line $it\n") }
        }
        var checks = 0
        assertThrows(IllegalStateException::class.java) {
            parsePatch(patch) { if (++checks == 100) error("cancelled") }
        }
        assertEquals(100, checks)
    }
}
