package com.jianji.ledger.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionComparatorTest {
    @Test
    fun comparesSemanticVersionsNumerically() {
        assertTrue(VersionComparator.isNewer("1.1.0", "1.0.0"))
        assertTrue(VersionComparator.isNewer("v1.0.10", "1.0.2"))
        assertTrue(VersionComparator.isNewer("1.0.0.1", "1.0.0"))
        assertFalse(VersionComparator.isNewer("v1.0.0", "1.0.0"))
        assertFalse(VersionComparator.isNewer("1.0.0", "1.1.0"))
        assertFalse(VersionComparator.isNewer("abc", "1.0.0"))
        assertFalse(VersionComparator.isNewer("1.0.0", ""))
    }

    @Test
    fun normalizesLeadingPrefixAndSuffixAndPadsMissingSegments() {
        assertEquals(listOf(1, 1, 0), VersionComparator.normalize("v1.1.0-beta"))
        assertEquals(listOf(1, 0, 0, 1), VersionComparator.normalize("V1.0.0.1"))
        assertEquals(listOf(1, 0, 0), VersionComparator.normalize("1.0.0"))
        assertNull(VersionComparator.normalize("1..0"))
        assertNull(VersionComparator.normalize("1.0.0.0.1"))
        assertNull(VersionComparator.normalize("1.a.0"))
        assertFalse(VersionComparator.isNewer("1.0.0.0.1", "1.0.0"))
        assertFalse(VersionComparator.isNewer("1.0", "1.0.0.0"))
    }
}
