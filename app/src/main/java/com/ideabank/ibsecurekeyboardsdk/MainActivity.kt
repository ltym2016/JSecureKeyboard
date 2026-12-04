package com.ideabank.ibsecurekeyboardsdk

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
import com.ideabank.ibsecurekeyboardsdk.ui.theme.IBSecureKeyboardSDKTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            IBSecureKeyboardSDKTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    SecureKeyboardSampleScreen(
                        rootModifier = Modifier.padding(innerPadding),
                    )
                }
            }
        }
    }
}
