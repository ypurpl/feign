package purpl.feign

import android.Manifest
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import purpl.feign.core.system.SystemSettingsLinks
import purpl.feign.ui.AppRoot
import purpl.feign.ui.AppViewModel
import purpl.feign.ui.theme.FeignTheme
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: AppViewModel by viewModels()

    private val overlayPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (SystemSettingsLinks.canDrawOverlays(this)) viewModel.overlayPermissionGranted()
        }

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            viewModel.onNotificationPermissionResult(granted)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                launch {
                    viewModel.overlayRequest.collect {
                        overlayPermissionLauncher.launch(SystemSettingsLinks.overlayPermissionIntent(this@MainActivity))
                    }
                }
                launch {
                    viewModel.notifRequest.collect {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }
        }

        handleGeoIntent(intent)

        setContent {
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            val palette by viewModel.palette.collectAsStateWithLifecycle()
            FeignTheme(themeMode, palette) {
                AppRoot(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleGeoIntent(intent)
    }

    private fun handleGeoIntent(intent: Intent?) {
        val data = intent?.dataString
        if (!data.isNullOrBlank()) viewModel.onGeoIntent(data)
    }
}
