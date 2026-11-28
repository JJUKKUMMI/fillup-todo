package com.example.fillup

import android.app.Application
import com.example.fillup.data.db.FillUpDatabase
import com.example.fillup.data.repository.FillUpRepository
import com.example.fillup.focus.FocusNotifications
import com.example.fillup.focus.FocusTimer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** 간단한 수동 DI: 앱 전체에서 DB / Repository / 집중 타이머를 하나만 공유한다. */
class FillUpApp : Application() {

    /** 화면 생명주기와 무관하게 끝나야 하는 작업(예시 데이터 삽입, 집중 세션 기록 등)용 */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val database: FillUpDatabase by lazy { FillUpDatabase.getInstance(this, seedScope = appScope) }
    val repository: FillUpRepository by lazy { FillUpRepository(database) }
    val focusTimer: FocusTimer by lazy { FocusTimer(this, repository, appScope) }

    override fun onCreate() {
        super.onCreate()
        FocusNotifications.createChannel(this)
        // 앱이 꺼진 사이 집중 세션이 끝났다면 바로 기록되도록 미리 만든다
        focusTimer
    }
}
