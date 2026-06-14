package com.futar

import android.app.Application
import com.futar.data.db.AppDatabase

class FutArApp : Application() {
    val database by lazy { AppDatabase.getInstance(this) }
}
