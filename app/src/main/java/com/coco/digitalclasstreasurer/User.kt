package com.coco.digitalclasstreasurer

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "users")
data class User(
    @PrimaryKey val id: Int = 1, // We only have one treasurer/user for this app
    val name: String,
    val role: String,
    val className: String,
    val email: String,
    val nisn: String,
    val password: String
)
