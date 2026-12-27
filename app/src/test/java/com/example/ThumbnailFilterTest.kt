package com.example

import com.example.data.model.FilterSettings
import com.example.data.model.RecoveryCategory
import com.example.data.scanner.ThumbnailFilter
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThumbnailFilterTest {

    @Test
    fun detectsThumbnailAndCachePaths() {
        assertTrue(ThumbnailFilter.isThumbnailOrCachePath("DCIM/.thumbnails", "12345.jpg"))
        assertTrue(ThumbnailFilter.isThumbnailOrCachePath("Android/data/app/cache", "img.jpg"))
        assertTrue(ThumbnailFilter.isThumbnailOrCachePath("DCIM", ".thumbdata4--123456"))
        assertTrue(ThumbnailFilter.isThumbnailOrCachePath("Pictures", ".nomedia"))
        assertFalse(ThumbnailFilter.isThumbnailOrCachePath("DCIM/Camera", "IMG_20261227_140000.jpg"))
    }

    @Test
    fun detectsHiddenAndTrashPaths() {
        assertTrue(ThumbnailFilter.isHiddenOrTrashPath("DCIM/.trash", "IMG_1.jpg"))
        assertTrue(ThumbnailFilter.isHiddenOrTrashPath("Pictures", ".trashed-170000000-IMG.jpg"))
        assertTrue(ThumbnailFilter.isHiddenOrTrashPath("Movies/.recycle", "VID.mp4"))
        assertFalse(ThumbnailFilter.isHiddenOrTrashPath("DCIM/Camera", "IMG_1.jpg"))
    }

    @Test
    fun enforcesSizeAndDimensionThresholds() {
        val settings = FilterSettings(minPhotoSizeKb = 10, minImageDimensionPx = 300)
        assertFalse(ThumbnailFilter.passesSizeCheck(4 * 1024L, RecoveryCategory.PHOTOS, settings))
        assertTrue(ThumbnailFilter.passesSizeCheck(25 * 1024L, RecoveryCategory.PHOTOS, settings))
        assertFalse(ThumbnailFilter.passesImageDimensionCheck(180, 180, RecoveryCategory.PHOTOS, settings))
        assertTrue(ThumbnailFilter.passesImageDimensionCheck(1920, 1080, RecoveryCategory.PHOTOS, settings))
        assertTrue(ThumbnailFilter.passesImageDimensionCheck(180, 180, RecoveryCategory.VIDEOS, settings))
    }
}
