package com.example.fillup.data.db

import androidx.room.TypeConverter
import com.example.fillup.data.model.EventType
import com.example.fillup.data.model.FocusMode
import com.example.fillup.data.model.Priority

class Converters {
    @TypeConverter
    fun priorityToString(priority: Priority): String = priority.name

    @TypeConverter
    fun stringToPriority(value: String): Priority =
        runCatching { Priority.valueOf(value) }.getOrDefault(Priority.MEDIUM)

    @TypeConverter
    fun focusModeToString(mode: FocusMode): String = mode.name

    @TypeConverter
    fun stringToFocusMode(value: String): FocusMode =
        runCatching { FocusMode.valueOf(value) }.getOrDefault(FocusMode.POMODORO)

    @TypeConverter
    fun eventTypeToString(type: EventType): String = type.name

    @TypeConverter
    fun stringToEventType(value: String): EventType =
        runCatching { EventType.valueOf(value) }.getOrDefault(EventType.OTHER)
}
