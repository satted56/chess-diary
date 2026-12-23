package com.chessdiary.app

import android.app.Application
import com.chessdiary.app.data.db.AppDatabase

class ChessDiaryApp : Application() {
    val database: AppDatabase by lazy { AppDatabase.get(this) }
}
