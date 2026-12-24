package com.wavetext.airledbanner

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wavetext.airledbanner.core.LedMessage
import com.wavetext.airledbanner.core.ProjectionConfig
import com.wavetext.airledbanner.projection.ProjectionActivity
import com.wavetext.airledbanner.projection.fastestMode
import com.wavetext.airledbanner.ui.WaveTextUi

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        val store = (application as WaveTextApp).store
        val refreshHz = ContextCompat.getDisplayOrDefault(this).fastestMode().refreshRate
        setContent {
            val data by store.data.collectAsStateWithLifecycle()
            data?.let { WaveTextUi(it, refreshHz, store::update, onStart = ::startProjection) }
        }
    }

    private fun startProjection() {
        val data = (application as WaveTextApp).store.data.value ?: return
        val used = LedMessage.iconNames(data.draft.text)
        val config = ProjectionConfig(data.draft, data.sweep, data.icons.filter { it.name in used })
        startActivity(ProjectionActivity.intent(this, config))
    }
}
