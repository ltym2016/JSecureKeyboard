package com.ideabank.ibsecurekeyboardsdk

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ltym.sbk.compose.SecureField
import com.ltym.sbk.compose.SecureKeyboardOverlay
import com.ltym.sbk.compose.SecurePinBoxDefaults
import com.ltym.sbk.compose.SecurePinBoxes
import com.ltym.sbk.compose.rememberKeyboardController
import com.ltym.sbk.core.KeyboardMode
import com.ltym.sbk.core.SecureKeyboardConfig

@Composable
fun SecureKeyboardSampleScreen(rootModifier: Modifier = Modifier) {
    var shuffleLetters by remember { mutableStateOf(true) }
    var shuffleDigits by remember { mutableStateOf(true) }
    var showPlain by remember { mutableStateOf(false) }
    var clearOnDismiss by remember { mutableStateOf(false) }

    val config = remember(shuffleLetters, shuffleDigits, showPlain, clearOnDismiss) {
        SecureKeyboardConfig(
            minLength = 4,
            maxLength = 16,
            shuffleOnShow = true,
            shuffleDigits = shuffleDigits,
            shuffleLetters = shuffleLetters,
            shuffleSymbols = shuffleLetters,
            clearOnDismiss = clearOnDismiss,
            clearOnBackground = true,
            hideOnBackground = true,
            showPlaintext = showPlain,
        )
    }
    val controller = rememberKeyboardController(config)

    SecureKeyboardOverlay(
        controller = controller,
        modifier = rootModifier.fillMaxSize(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            Text(
                text = "安全键盘",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
            )

            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                SecureField(
                    controller = controller,
                    targetId = "pin",
                    initialMode = KeyboardMode.Number,
                    label = "数字模式(KeyboardMode.Number)",
                    hint = "请输入支付密码",
                )
                SecureField(
                    controller = controller,
                    targetId = "password",
                    initialMode = KeyboardMode.Letter,
                    label = "字母模式(KeyboardMode.Letter)",
                    hint = "请输入登录密码",
                )
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "验证码",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SecurePinBoxes(
                    controller = controller,
                    targetId = "code",
                    boxCount = 6,
                    style = SecurePinBoxDefaults.style(),
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "配置",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                )
                ConfigSwitch(
                    title = "数字乱序",
                    checked = shuffleDigits,
                    onCheckedChange = { shuffleDigits = it },
                )
                ConfigSwitch(
                    title = "字母 / 符号乱序",
                    checked = shuffleLetters,
                    onCheckedChange = { shuffleLetters = it },
                )
                ConfigSwitch(
                    title = "明文显示",
                    checked = showPlain,
                    onCheckedChange = {
                        showPlain = it
                        controller.togglePlaintext(it)
                    },
                )
                ConfigSwitch(
                    title = "关闭时清空",
                    checked = clearOnDismiss,
                    onCheckedChange = { clearOnDismiss = it },
                )
            }

            TextButton(
                onClick = { controller.clearPin() },
                modifier = Modifier.align(Alignment.End),
            ) {
                Text("清空")
            }

            SecureField(
                controller = controller,
                targetId = "pin1",
                initialMode = KeyboardMode.Number,
                label = "数字模式(KeyboardMode.Number)",
                hint = "请输入支付密码",
            )
        }
    }
}

@Composable
private fun ConfigSwitch(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
