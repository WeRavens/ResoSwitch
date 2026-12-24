package com.weravens.resoswitch

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.weravens.resoswitch.ui.MainViewModel
import com.weravens.resoswitch.ui.ResoSwitchRoot
import com.weravens.resoswitch.ui.theme.ResoSwitchTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ResoSwitchTheme {
                val vm: MainViewModel = viewModel()
                ResoSwitchRoot(viewModel = vm)
            }
        }
    }
}
