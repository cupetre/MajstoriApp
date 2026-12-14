package mk.rapportino.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import mk.rapportino.app.ui.RapportinoApp
import mk.rapportino.app.ui.theme.RapportinoTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RapportinoTheme {
                RapportinoApp()
            }
        }
    }
}
