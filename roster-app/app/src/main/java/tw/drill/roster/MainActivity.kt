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
                var settings by rememberSaveable { mutableStateOf(false) }
                BackHandler(enabled = settings) { settings = false }
                AnimatedContent(
                    targetState = settings,
                    transitionSpec = {
                        val dir = if (targetState) 1 else -1
                        (slideInHorizontally { it * dir / 4 } + fadeIn()) togetherWith
                            (slideOutHorizontally { -it * dir / 4 } + fadeOut())
                    },
                    label = "screen",
                ) { inSettings ->
                    if (inSettings) {
                        SettingsScreen(data = data, onUpdate = vm::update, onBack = { settings = false })
                    } else {
                        MainScreen(data = data, onUpdate = vm::update, onOpenSettings = { settings = true })
                    }
                }
            }
        }
    }
}
