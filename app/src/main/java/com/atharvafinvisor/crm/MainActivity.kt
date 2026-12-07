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
            CrmTheme { AppRoot(vm) }
        }
    }

    override fun onResume() {
        super.onResume()
        vm.onResume(this)
    }
}
