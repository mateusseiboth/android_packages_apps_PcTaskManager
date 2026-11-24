package org.lineageos.pctaskmanager.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EndTaskPolicyTest {
    private val policy = EndTaskPolicy(protectedPackages = setOf("com.android.systemui", "org.lineageos.pctaskmanager"))

    private fun app(packageName: String?) = AppEntry(
        key = packageName ?: "pid:1", label = "x", packageName = packageName, processes = emptyList(),
    )

    @Test
    fun `an app can be ended`() {
        assertTrue(policy.isEndable(app("com.example.browser")))
    }

    @Test
    fun `a process that is not an app cannot be ended`() {
        assertFalse(policy.isEndable(app(null)))
    }

    @Test
    fun `protected packages cannot be ended`() {
        assertFalse(policy.isEndable(app("com.android.systemui")))
        assertFalse(policy.isEndable(app("org.lineageos.pctaskmanager")))
    }
}
