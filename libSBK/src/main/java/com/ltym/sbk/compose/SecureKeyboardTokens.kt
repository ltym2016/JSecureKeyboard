package com.ltym.sbk.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ltym.sbk.core.SecureKeyboardTheme

internal val LocalSecureKeyboardTheme =
    staticCompositionLocalOf { SecureKeyboardTheme.Default }

@Composable
internal fun ProvideSecureKeyboardTheme(
    theme: SecureKeyboardTheme,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalSecureKeyboardTheme provides theme, content = content)
}

internal object SecureKeyboardTokens {
    val theme: SecureKeyboardTheme
        @Composable get() = LocalSecureKeyboardTheme.current

    val PanelBackground: Color
        @Composable get() = Color(theme.panelBackground)
    val KeyBackground: Color
        @Composable get() = Color(theme.keyBackground)
    val KeyPressed: Color
        @Composable get() = Color(theme.keyPressed)
    val KeyText: Color
        @Composable get() = Color(theme.keyText)
    val HeaderTitle: Color
        @Composable get() = Color(theme.headerTitle)
    val HeaderDone: Color
        @Composable get() = Color(theme.headerDone)

    val KeyHeight: Dp
        @Composable get() = theme.keyHeightDp.dp
    val VerticalGap: Dp
        @Composable get() = theme.verticalGapDp.dp
    val BottomPadding: Dp
        @Composable get() = theme.bottomPaddingDp.dp
    val NumberCorner: Dp
        @Composable get() = theme.numberCornerDp.dp
    val LetterCorner: Dp
        @Composable get() = theme.letterCornerDp.dp
    val NumberTextSize: TextUnit
        @Composable get() = theme.numberTextSp.sp
    val LetterTextSize: TextUnit
        @Composable get() = theme.letterTextSp.sp
    val FunctionTextSize: TextUnit
        @Composable get() = theme.functionTextSp.sp
    val KeyIconSize: Dp
        @Composable get() = theme.keyIconDp.dp
    val HeaderTextSize: TextUnit
        @Composable get() = theme.headerTextSp.sp
}
