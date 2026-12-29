package com.jianji.ledger

import org.junit.Assert.assertEquals
import org.junit.Test

class AppInfoTest {
    @Test fun packageAndSchemaConstantsMatchSpec() {
        assertEquals("com.jianji.ledger", AppInfo.PACKAGE_NAME)
        assertEquals("简账", AppInfo.APP_NAME)
        assertEquals("jianzhang.db", AppInfo.DATABASE_NAME)
        assertEquals(1, AppInfo.BACKUP_SCHEMA_VERSION)
    }
}
