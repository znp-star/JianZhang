package com.jianji.ledger.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "expenses",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["occurredAt"]),
        Index(value = ["categoryId"]),
        Index(value = ["orderNo"], unique = true),
    ],
)
data class ExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val amountCents: Int,
    val refundedCents: Int = 0,
    val merchant: String? = null,
    val categoryId: Long?,
    val occurredAt: Long,
    val note: String? = null,
    val source: String,
    val txnType: String = "PAYMENT",
    val app: String? = null,
    val orderNo: String? = null,
    val createdAt: Long,
)
