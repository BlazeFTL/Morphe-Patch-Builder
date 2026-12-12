package app.ftl.mppbuilder

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class ThemeViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = Prefs(app)
    private val _state = MutableStateFlow(prefs.theme)
    val state: StateFlow<ThemeSettings> = _state.asStateFlow()

    fun update(f: (ThemeSettings) -> ThemeSettings) {
        val next = f(_state.value)
        _state.value = next
        prefs.theme = next
    }

    fun reset() {
        update { ThemeSettings() }
    }
}
