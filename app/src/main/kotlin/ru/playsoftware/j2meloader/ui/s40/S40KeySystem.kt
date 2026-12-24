package ru.playsoftware.j2meloader.ui.s40

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import ru.playsoftware.j2meloader.data.model.KeyMapper

enum class HardwareKey(val midpCode: Int, val digit: Int? = null) {
    LSK(KeyMapper.KEY_SOFT_LEFT),
    RSK(KeyMapper.KEY_SOFT_RIGHT),
    CALL(KeyMapper.KEY_SEND),
    END(KeyMapper.KEY_END),
    UP(KeyMapper.KEY_UP),
    DOWN(KeyMapper.KEY_DOWN),
    LEFT(KeyMapper.KEY_LEFT),
    RIGHT(KeyMapper.KEY_RIGHT),
    OK(KeyMapper.KEY_FIRE),
    NUM_1(KeyMapper.KEY_NUM1, 1),
    NUM_2(KeyMapper.KEY_NUM2, 2),
    NUM_3(KeyMapper.KEY_NUM3, 3),
    NUM_4(KeyMapper.KEY_NUM4, 4),
    NUM_5(KeyMapper.KEY_NUM5, 5),
    NUM_6(KeyMapper.KEY_NUM6, 6),
    NUM_7(KeyMapper.KEY_NUM7, 7),
    NUM_8(KeyMapper.KEY_NUM8, 8),
    NUM_9(KeyMapper.KEY_NUM9, 9),
    STAR(KeyMapper.KEY_STAR),
    NUM_0(KeyMapper.KEY_NUM0, 0),
    POUND(KeyMapper.KEY_POUND)
}

@Immutable
data class SoftkeyLabels(
    val left: String = "",
    val center: String = "",
    val right: String = ""
)

@Immutable
data class ScreenChrome(
    val title: String = "Menu",
    val softkeys: SoftkeyLabels = SoftkeyLabels(),
    val showStatusBar: Boolean = true,
    val showSoftkeyBar: Boolean = true
)

class S40KeyHost {
    private val handlers = mutableStateListOf<Pair<Any, (HardwareKey, Boolean) -> Boolean>>()
    var chrome by mutableStateOf(ScreenChrome())
        private set

    fun updateChrome(newChrome: ScreenChrome) {
        chrome = newChrome
    }

    fun pushHandler(token: Any, handler: (HardwareKey, Boolean) -> Boolean) {
        handlers.removeAll { it.first === token }
        handlers.add(token to handler)
    }

    fun removeHandler(token: Any) {
        handlers.removeAll { it.first === token }
    }

    fun dispatch(key: HardwareKey, pressed: Boolean) {
        // Dispatch to top-most handler (modal overlays sit above screens)
        for (i in handlers.indices.reversed()) {
            if (handlers[i].second.invoke(key, pressed)) {
                return
            }
        }
    }
}

val LocalS40KeyHost = staticCompositionLocalOf<S40KeyHost> {
    error("LocalS40KeyHost not provided")
}

@Composable
fun RegisterS40Handler(
    token: Any,
    enabled: Boolean = true,
    onKey: (HardwareKey, Boolean) -> Boolean
) {
    val host = LocalS40KeyHost.current
    val currentOnKey by rememberUpdatedState(onKey)
    DisposableEffect(host, token, enabled) {
        if (enabled) {
            host.pushHandler(token) { key, pressed ->
                currentOnKey(key, pressed)
            }
        }
        onDispose {
            host.removeHandler(token)
        }
    }
}

@Composable
fun SetS40Chrome(chrome: ScreenChrome) {
    val host = LocalS40KeyHost.current
    DisposableEffect(host, chrome) {
        host.updateChrome(chrome)
        onDispose {}
    }
}
