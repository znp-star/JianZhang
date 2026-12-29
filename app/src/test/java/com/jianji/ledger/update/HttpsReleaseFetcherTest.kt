package com.jianji.ledger.update

import org.junit.Assert.assertThrows
import org.junit.Test

class HttpsReleaseFetcherTest {
    @Test
    fun rejectsNonHttpsApiUrl() {
        assertThrows(IllegalArgumentException::class.java) {
            HttpsReleaseFetcher("http://api.github.com/repos/znp-star/JianZhang/releases/latest")
        }
    }
}
