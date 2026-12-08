package tw.drill.roster

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tw.drill.roster.ui.MainScreen
import tw.drill.roster.ui.RosterTheme
import tw.drill.roster.ui.SettingsScreen

class MainActivity : ComponentActivity() {
    private val vm: RosterViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            RosterTheme {
                val data by vm.data.collectAsStateWithLifecycle()
                // null＝主畫面；其他＝要打開的設定清單（ListRef.key）
                var settings by rememberSaveable { mutableStateOf<String?>(null) }
                BackHandler(enabled = settings != null) { settings = null }
                AnimatedContent(
                    targetState = settings,
                    contentKey = { it != null },
                    transitionSpec = {
                        val dir = if (targetState != null) 1 else -1
                        (slideInHorizontally { it * dir / 4 } + fadeIn()) togetherWith
                            (slideOutHorizontally { -it * dir / 4 } + fadeOut())
                    },
                    label = "screen",
                ) { tab ->
                    if (tab != null) {
                        SettingsScreen(data = data, onUpdate = vm::update, onBack = { settings = null }, initial = ListRef.parse(tab))
                    } else {
                        MainScreen(data = data, onUpdate = vm::update, onOpenSettings = { settings = (it ?: ListRef.People).key })
                    }
                }
            }
        }
    }
}
