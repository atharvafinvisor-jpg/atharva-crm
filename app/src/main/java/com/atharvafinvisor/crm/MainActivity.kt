package com.atharvafinvisor.crm

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { CrmTheme { AppRoot(vm) } }
    }

    override fun onResume() {
        super.onResume()
        vm.onResume(this)
    }
}
