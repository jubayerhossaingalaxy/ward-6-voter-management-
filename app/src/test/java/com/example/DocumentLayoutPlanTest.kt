package com.example

import com.example.core.database.AuthorizedRecordEntity
import com.example.data.pdf.planListPages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * DOC-01 (testable half): pagination and page geometry of the multi-page list PDF.
 * `android.graphics.pdf.PdfDocument` cannot render on a JVM (Robolectric native mode throws
 * "document is closed"), so glyph shaping and the final PDF bytes are verified on device (PRT-04).
 */
class DocumentLayoutPlanTest {

    private fun records(n: Int): List<AuthorizedRecordEntity> = (1..n).map {
        AuthorizedRecordEntity(serialCode = "P-%04d".format(it), fullNameBn = "নমুনা $it", guardianNameBn = "অভিভাবক", areaId = 1L, areaNameBn = "পদুঘর", householdNo = "H$it", referenceMasked = "***")
    }

    @Test
    fun a4Portrait_fitsElevenCardsPerPageAndChunksInOrder() {
        val plan = planListPages(records(30), recordsPerPage = 2, pageSizeCode = "A4", orientationCode = "PORTRAIT")
        assertEquals(595, plan.pageWidthPt)
        assertEquals(842, plan.pageHeightPt)
        assertEquals(30f, plan.marginPt, 0f)
        assertEquals(54f, plan.cardHeightPt, 0f)
        assertEquals(8f, plan.gapPt, 0f)
        assertEquals(74f, plan.headerHeightPt, 0f)
        assertEquals(2, plan.recordsPerPage)
        assertEquals(listOf(2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2), plan.pages.map { it.size })
        assertEquals("P-0003", plan.pages[1][0].serialCode)

        // A4 portrait can hold 11 cards: (842 - 74 - 60) / (54 + 8) = 11
        val capped = planListPages(records(30), recordsPerPage = 100, pageSizeCode = "A4", orientationCode = "PORTRAIT")
        assertEquals(11, capped.recordsPerPage)
        assertEquals(listOf(11, 11, 8), capped.pages.map { it.size })

        // Never fewer than one card per page, even for a tiny custom page
        val tiny = planListPages(records(2), recordsPerPage = 0, pageSizeCode = "CUSTOM", orientationCode = "PORTRAIT", customWidthMm = 30, customHeightMm = 30)
        assertEquals(1, tiny.recordsPerPage)
        assertEquals(2, tiny.pages.size)
    }

    @Test
    fun emptyRecordSet_yieldsOnePageAndSmallPageSizesUseTheirOwnGeometry() {
        val empty = planListPages(emptyList(), recordsPerPage = 8, pageSizeCode = "A4", orientationCode = "PORTRAIT")
        assertEquals(1, empty.pages.size)
        assertTrue("the single page must be the explicit empty page", empty.pages.single().isEmpty())

        val a6 = planListPages(records(12), recordsPerPage = 8, pageSizeCode = "A6", orientationCode = "PORTRAIT")
        assertEquals(298, a6.pageWidthPt)
        assertEquals(420, a6.pageHeightPt)
        assertEquals(18f, a6.marginPt, 0f)
        assertEquals(46f, a6.cardHeightPt, 0f)
        assertEquals(56f, a6.headerHeightPt, 0f)
        // (420 - 56 - 60) / (46 + 8) = 5 cards
        assertEquals(5, a6.recordsPerPage)
        assertEquals(listOf(5, 5, 2), a6.pages.map { it.size })

        val landscape = planListPages(records(9), recordsPerPage = 8, pageSizeCode = "A4", orientationCode = "LANDSCAPE")
        assertEquals(842, landscape.pageWidthPt)
        assertEquals(595, landscape.pageHeightPt)
        // (595 - 74 - 60) / 62 = 7
        assertEquals(7, landscape.recordsPerPage)
        assertEquals(listOf(7, 2), landscape.pages.map { it.size })
    }
}
