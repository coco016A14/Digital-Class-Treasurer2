package com.coco.digitalclasstreasurer

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "students")
data class Student(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val gender: String, // "L" or "P"
    val studentId: String = "" // Optional NIS/NISN
)
