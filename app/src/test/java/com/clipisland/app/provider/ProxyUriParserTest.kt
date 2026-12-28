package com.clipisland.app.provider

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProxyUriParserTest {

    @Test
    fun authorityFollowsPackageConvention() {
        assertEquals(
            "com.clipisland.app.media",
            ClipIslandMediaProvider.authority("com.clipisland.app")
        )
    }

    @Test
    fun acceptsValidProxyUriParts() {
        val id = ClipIslandMediaProvider.parseMediaIdParts(
            scheme = "content",
            authority = "com.clipisland.app.media",
            segments = listOf("image", "123456"),
            expectedAuthority = "com.clipisland.app.media"
        )
        assertEquals(123456L, id)
    }

    @Test
    fun rejectsMalformedOrTraversalUriParts() {
        assertNull(
            ClipIslandMediaProvider.parseMediaIdParts(
                scheme = "file",
                authority = "com.clipisland.app.media",
                segments = listOf("image", "123")
            )
        )
        assertNull(
            ClipIslandMediaProvider.parseMediaIdParts(
                scheme = "content",
                authority = "evil.provider",
                segments = listOf("image", "123"),
                expectedAuthority = "com.clipisland.app.media"
            )
        )
        assertNull(
            ClipIslandMediaProvider.parseMediaIdParts(
                scheme = "content",
                authority = "com.clipisland.app.media",
                segments = listOf("image", "0")
            )
        )
        assertNull(
            ClipIslandMediaProvider.parseMediaIdParts(
                scheme = "content",
                authority = "com.clipisland.app.media",
                segments = listOf("image", "-1")
            )
        )
        assertNull(
            ClipIslandMediaProvider.parseMediaIdParts(
                scheme = "content",
                authority = "com.clipisland.app.media",
                segments = listOf("image", "..", "123")
            )
        )
        assertNull(
            ClipIslandMediaProvider.parseMediaIdParts(
                scheme = "content",
                authority = "com.clipisland.app.media",
                segments = listOf("other", "123")
            )
        )
        assertNull(
            ClipIslandMediaProvider.parseMediaIdParts(
                scheme = "content",
                authority = "com.clipisland.app.media",
                segments = listOf("image", "abc")
            )
        )
    }
}
