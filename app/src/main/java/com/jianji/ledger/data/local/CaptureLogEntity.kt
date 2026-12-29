package com.jianji.ledger.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "capture_logs")
data class CaptureLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val source: String,
    val packageName: String? = null,
    val app: String? = null,
    val pageTitle: String? = null,
    val rawText: String? = null,
    val parsedAmountCents: Int? = null,
    val parsedMerchant: String? = null,
    val orderNo: String? = null,
    val direction: String? = null,
    val outcome: String,
    val createdAt: Long,
)
