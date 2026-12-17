package com.example

import com.example.util.NextOrderPolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NextOrderPolicyTest {
    @Test
    fun `offered only close to the drop-off`() {
        assertFalse(NextOrderPolicy.ready(11))
        assertTrue(NextOrderPolicy.ready(10))
        assertFalse(NextOrderPolicy.ready(null))
    }
}
