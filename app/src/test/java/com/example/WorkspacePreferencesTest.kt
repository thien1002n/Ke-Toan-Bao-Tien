package com.example

import com.example.data.workspace.WorkspacePreferencesStore
import org.junit.Assert.assertEquals
import org.junit.Test

class WorkspacePreferencesTest {

    @Test
    fun `normalizeStoredOwnerId falls back to ownUserId when blank or self`() {
        assertEquals("user_a", WorkspacePreferencesStore.normalizeStoredOwnerId(null, "user_a"))
        assertEquals("user_a", WorkspacePreferencesStore.normalizeStoredOwnerId("   ", "user_a"))
        assertEquals("user_a", WorkspacePreferencesStore.normalizeStoredOwnerId("user_a", "user_a"))
        assertEquals("owner_b", WorkspacePreferencesStore.normalizeStoredOwnerId(" owner_b ", "user_a"))
    }

    @Test
    fun `resolveEffectiveDefaultOwnerId honors active linked workspace and reverts if revoked`() {
        val activeLinks = setOf("owner_b", "owner_c")
        assertEquals(
            "owner_b",
            WorkspacePreferencesStore.resolveEffectiveDefaultOwnerId("owner_b", "user_a", activeLinks)
        )
        assertEquals(
            "user_a",
            WorkspacePreferencesStore.resolveEffectiveDefaultOwnerId("owner_revoked", "user_a", activeLinks)
        )
        assertEquals(
            "user_a",
            WorkspacePreferencesStore.resolveEffectiveDefaultOwnerId(null, "user_a", activeLinks)
        )
    }
}
