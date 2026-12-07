package com.gzesl.masareef

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.gzesl.masareef.ui.MizanApp
import com.gzesl.masareef.ui.theme.MizanTheme
import com.gzesl.masareef.ui.viewmodel.MizanViewModel
import com.gzesl.masareef.ui.viewmodel.MizanViewModelFactory

class MainActivity : ComponentActivity() {

    private val viewModel: MizanViewModel by viewModels {
        val app = application as MizanApplication
        MizanViewModelFactory(app.repository)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            MizanTheme {
                MizanApp(viewModel = viewModel)
            }
        }
    }
}
