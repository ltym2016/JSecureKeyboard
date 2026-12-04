package com.ltym.sbk.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ltym.sbk.core.KeyAction
import com.ltym.sbk.core.KeySpec
import com.ltym.sbk.core.KeyboardMode

@Composable
fun SecureKeyboardPanel(
    mode: KeyboardMode,
    isUpper: Boolean,
    numberRows: List<List<KeySpec>>,
    letterRows: List<List<KeySpec>>,
    symbolRows: List<List<KeySpec>>,
    onKey: (KeyAction) -> Unit,
    onDone: () -> Unit,
    rootModifier: Modifier = Modifier,
) {
    val rows = when (mode) {
        KeyboardMode.Number -> numberRows
        KeyboardMode.Letter -> letterRows
        KeyboardMode.Symbol -> symbolRows
    }

    // background 在 navigationBarsPadding 之前：底色铺满到屏幕底，避免底部漏出下层 UI
    Column(
        modifier = rootModifier
            .fillMaxWidth()
            .background(SecureKeyboardTokens.PanelBackground)
            .navigationBarsPadding()
            .clearAndSetSemantics { }
            .padding(bottom = SecureKeyboardTokens.BottomPadding),
    ) {
        Header(onDone = onDone)
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val totalWidth = maxWidth
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SecureKeyboardTokens.VerticalGap),
            ) {
                rows.forEach { row ->
                    KeyboardRow(
                        row = row,
                        mode = mode,
                        isUpper = isUpper,
                        totalWidth = totalWidth,
                        onKey = onKey,
                    )
                }
            }
        }
    }
}

@Composable
private fun Header(onDone: () -> Unit) {
    val latestOnDone = rememberUpdatedState(onDone)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.weight(1f))
        Text(
            text = "安全键盘输入",
            color = SecureKeyboardTokens.HeaderTitle,
            fontSize = SecureKeyboardTokens.HeaderTextSize,
        )
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Text(
                text = "完成",
                color = SecureKeyboardTokens.HeaderDone,
                fontSize = SecureKeyboardTokens.HeaderTextSize,
                modifier = Modifier
                    .pointerInput(Unit) {
                        // 与按键一致：按下即触发，避免抬起前布局变化导致 onClick 丢失
                        detectTapGestures(
                            onPress = { latestOnDone.value.invoke() },
                        )
                    }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
    }
}

@Composable
private fun KeyboardRow(
    row: List<KeySpec>,
    mode: KeyboardMode,
    isUpper: Boolean,
    totalWidth: Dp,
    onKey: (KeyAction) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(SecureKeyboardTokens.KeyHeight),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        row.forEach { spec ->
            val gapStart = totalWidth * (spec.gapStartPercent / 100f)
            val keyWidth = totalWidth * (spec.widthPercent / 100f)
            SecureKeyButton(
                spec = spec,
                mode = mode,
                isUpper = isUpper,
                keyWidth = keyWidth,
                gapStart = gapStart,
                onAction = onKey,
            )
        }
    }
}
