package com.example

import android.app.Application
import com.example.data.local.LocalMediaStorage
import com.example.data.local.OptiHauntDatabase
import com.example.data.local.StudioPrefsStore
import com.example.data.local.StudioRepository
import com.example.data.perchance.PerchanceAiBridge

class OptiHauntApp : Application() {

    val database: OptiHauntDatabase by lazy { OptiHauntDatabase.getInstance(this) }
    val mediaStorage: LocalMediaStorage by lazy { LocalMediaStorage(this) }
    val prefsStore: StudioPrefsStore by lazy { StudioPrefsStore(this) }
    val repository: StudioRepository by lazy {
        StudioRepository(database, mediaStorage, prefsStore)
    }
    val perchanceBridge: PerchanceAiBridge by lazy {
        PerchanceAiBridge(this)
    }
}
