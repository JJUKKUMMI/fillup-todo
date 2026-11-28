package com.example.fillup.data.db

import androidx.room.TypeConverter
import com.example.fillup.data.model.Priority

class Converters {
    @TypeConverter
    fun priorityToString(priority: Priority): String = priority.name

    @TypeConverter
    fun stringToPriority(value: String): Priority =
        runCatching { Priority.valueOf(value) }.getOrDefault(Priority.MEDIUM)
}
