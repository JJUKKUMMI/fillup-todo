package com.example.fillup

import android.app.Application
import com.example.fillup.data.db.FillUpDatabase
import com.example.fillup.data.repository.FillUpRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** 간단한 수동 DI: 앱 전체에서 DB / Repository 를 하나만 공유한다. */
class FillUpApp : Application() {

    /** 화면 생명주기와 무관하게 끝나야 하는 작업(예시 데이터 삽입 등)용 */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val database: FillUpDatabase by lazy { FillUpDatabase.getInstance(this, seedScope = appScope) }
    val repository: FillUpRepository by lazy { FillUpRepository(database) }
}
