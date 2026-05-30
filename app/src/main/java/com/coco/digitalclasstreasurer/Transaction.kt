package com.coco.digitalclasstreasurer

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "transactions")
data class Transaction(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val title: String,
    val date: String,
    val amount: Long, // Changed to Long for easier calculation
    val isIncome: Boolean
)
