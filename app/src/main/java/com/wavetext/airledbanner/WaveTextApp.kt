package com.wavetext.airledbanner

import android.app.Application
import com.wavetext.airledbanner.data.AppStore

class WaveTextApp : Application() {
    val store by lazy { AppStore(this) }
}
