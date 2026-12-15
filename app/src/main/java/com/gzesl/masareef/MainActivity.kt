package com.gzesl.masareef

import android.content.Intent
import android.net.Uri
import android.os.Build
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
        if (savedInstanceState == null) handleSharedReceipt(intent)
        setContent {
            MizanTheme {
                MizanApp(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleSharedReceipt(intent)
    }

    /** A photo shared to the app ("مشاركة" → مصاريف) is opened in the receipt scanner. */
    private fun handleSharedReceipt(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        if (intent.type?.startsWith("image/") != true) return
        val uri: Uri = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        } ?: return
        viewModel.onReceiptShared(uri.toString())
    }
}
