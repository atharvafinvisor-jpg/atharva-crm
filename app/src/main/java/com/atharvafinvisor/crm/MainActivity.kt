package com.atharvafinvisor.crm

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Block screenshots and screen recording so customer data can't be captured.
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        setContent {
            // Admin may take screenshots; everyone else stays blocked.
            val admin = vm.isAdmin
            androidx.compose.runtime.LaunchedEffect(admin) {
                if (admin) window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                else window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
            }
            val delLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult()
            ) { r -> vm.onDeleteResult(r.resultCode == RESULT_OK) }
            val req = vm.deleteRequest
            androidx.compose.runtime.LaunchedEffect(req) {
                if (req != null) try {
                    delLauncher.launch(androidx.activity.result.IntentSenderRequest.Builder(req).build())
                } catch (_: Exception) { vm.onDeleteResult(false) }
            }
            CrmTheme { AppRoot(vm) }
        }
    }

    override fun onResume() {
        super.onResume()
        vm.onResume(this)
    }
}
