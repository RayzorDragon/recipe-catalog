package io.github.rayzordragon.recipecatalog.data

import kotlin.test.Test
import kotlin.test.assertEquals

class PhotoLoaderTest {

    @Test
    fun photoUrl_fullAndThumbnail_pointAtTheServersPaths() {
        val urls = listOf(false, true).map { photoUrl("http://test-server/", RecipePhoto("abc", thumbnail = it)) }

        assertEquals(listOf("http://test-server/api/v1/images/abc", "http://test-server/api/v1/images/abc/thumbnail"), urls)
    }
}
