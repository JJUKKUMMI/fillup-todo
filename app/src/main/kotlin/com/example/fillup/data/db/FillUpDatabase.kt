package com.example.fillup.data.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.fillup.data.model.CalendarEvent
import com.example.fillup.data.model.Chapter
import com.example.fillup.data.model.FocusSession
import com.example.fillup.data.model.Goal
import com.example.fillup.data.model.GoalGroup
import com.example.fillup.data.model.TimerPreset
import com.example.fillup.data.model.Todo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Database(
    entities = [GoalGroup::class, Goal::class, Chapter::class, Todo::class, FocusSession::class, TimerPreset::class, CalendarEvent::class],
    // v2: 집중 세션 / v3: 내 타이머 + 세션 label / v4: 캘린더 일정 / v5: 목표 보관 시각 / v6: 챕터 라벨 (모두 자동 마이그레이션)
    version = 6,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6),
    ],
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class FillUpDatabase : RoomDatabase() {
    abstract fun groupDao(): GroupDao
    abstract fun goalDao(): GoalDao
    abstract fun chapterDao(): ChapterDao
    abstract fun todoDao(): TodoDao
    abstract fun focusDao(): FocusDao
    abstract fun timerPresetDao(): TimerPresetDao
    abstract fun eventDao(): EventDao

    companion object {
        private const val DB_NAME = "fillup.db"

        @Volatile
        private var instance: FillUpDatabase? = null

        /**
         * @param seedScope DB 파일이 처음 만들어질 때 예시 데이터를 넣을 스코프.
         *                  null 이면 빈 DB 로 시작한다.
         */
        fun getInstance(context: Context, seedScope: CoroutineScope? = null): FillUpDatabase =
            instance ?: synchronized(this) {
                instance ?: build(context.applicationContext, seedScope).also { instance = it }
            }

        private fun build(context: Context, seedScope: CoroutineScope?): FillUpDatabase =
            Room.databaseBuilder(context, FillUpDatabase::class.java, DB_NAME)
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        // onCreate 는 최초 1회만 호출 → 재시작 시 예시 데이터가 중복되지 않는다.
                        seedScope?.launch { SampleData.populate(getInstance(context)) }
                    }
                })
                .build()
    }
}
