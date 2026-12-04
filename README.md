# JSecureKeyboardSDK

Android **Compose 安全键盘 SDK**（模块：`libSBK`）。

- 不使用系统 `TextField` / IME，专用 `SecureField` / `SecurePinBoxes` 输入
- 同窗底部弹出安全键盘（非 Dialog），支持数字 / 字母 / 符号盘与乱序
- 多输入目标独立缓冲（按 `targetId` 隔离）
- 可配置主题、超时、FLAG_SECURE、环境检测等

最低 SDK：**minSdk 24** · 需要 **Jetpack Compose**。

---

## 目录

- [接入方式](#接入方式)
- [5 分钟上手](#5-分钟上手)
- [核心概念](#核心概念)
- [API 一览](#api-一览)
- [SecureKeyboardConfig](#securekeyboardconfig)
- [SecureKeyboardTheme](#securekeyboardtheme)
- [SecureField](#securefield)
- [SecurePinBoxes](#securepinboxes)
- [KeyboardController](#keyboardcontroller)
- [事件与错误](#事件与错误)
- [乱序策略](#乱序策略)
- [Demo](#demo)
- [注意事项](#注意事项)

---

## 接入方式

### JitPack（推荐）

**1. 使用方 `settings.gradle.kts`：**

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
    }
}
```

**2. 使用方 `app/build.gradle.kts`：**

```kotlin
dependencies {
    // Tag 示例：1.0.0 或 v1.0.0（与 GitHub Release / Tag 一致）
    implementation("com.github.ltym2016:JSecureKeyboard:1.0.0")
}
```

若按模块坐标拉取：

```kotlin
implementation("com.github.ltym2016:JSecureKeyboard:libSBK:1.0.0")
```

仓库：https://github.com/ltym2016/JSecureKeyboard · JitPack：https://jitpack.io/#ltym2016/JSecureKeyboard

### 本地 Module

```kotlin
// settings.gradle.kts
include(":libSBK")

// app/build.gradle.kts
dependencies {
    implementation(project(":libSBK"))
}
```

### 发布到 JitPack（维护者）

1. 确保 `libSBK` 已配置 `maven-publish`（本仓库已配好），根目录有 `jitpack.yml`（JDK 17）。
2. 本地自检：

```bash
./gradlew :libSBK:publishReleasePublicationToMavenLocal
```

3. 打 Tag 并推送（版本号自定）：

```bash
git tag 1.0.0
git push origin 1.0.0
```

也可在 GitHub → Releases → Draft a new release，填 Tag `1.0.0` 后 Publish。

4. 打开 https://jitpack.io/#ltym2016/JSecureKeyboard ，选中对应 Tag，等构建变绿。
5. 按页面提示复制依赖坐标即可。

> 首次构建可能要几分钟；失败可点 Log 查看。多模块时优先用 `com.github.ltym2016:JSecureKeyboard:libSBK:Tag`。

---

## 5 分钟上手

```kotlin
@Composable
fun LoginScreen() {
    val controller = rememberKeyboardController(
        SecureKeyboardConfig(
            minLength = 4,
            maxLength = 16,
            shuffleDigits = true,
            shuffleLetters = true,
            clearOnDismiss = false,
        ),
    )

    SecureKeyboardOverlay(controller = controller) {
        Column(Modifier = Modifier.padding(24.dp)) {
            // 普通安全输入框
            SecureField(
                controller = controller,
                targetId = "password",
                initialMode = KeyboardMode.Letter,
                label = "登录密码",
                hint = "请输入密码",
            )

            Spacer(Modifier.height(24.dp))

            // 分格式验证码（4～8 格）
            SecurePinBoxes(
                controller = controller,
                targetId = "code",
                boxCount = 6,
                onCompleted = { /* 已填满 */ },
            )

            Button(onClick = {
                val pwd = controller.takePin("password")
                val code = controller.takePin("code")
                // 提交业务…
            }) {
                Text("登录")
            }
        }
    }
}
```

---

## 核心概念

| 概念 | 说明 |
| --- | --- |
| `KeyboardController` | 键盘状态机 + PIN 缓冲门面，所有读写都经它 |
| `targetId` | 输入控件唯一标识；同一 Controller 下多控件互不覆盖 |
| `SecureKeyboardOverlay` | 业务内容 + 同窗安全键盘宿主 |
| `SecureField` | 单行安全输入框（掩码 / 明文） |
| `SecurePinBoxes` | 分格 PIN / 验证码（4～8） |
| 「完成」 | 只收起键盘，**不清空**缓冲；提交请用 `getPin` / `takePin` / `confirm` |

---

## API 一览

| 类型 | 名称 | 作用 |
| --- | --- | --- |
| Composable | `rememberKeyboardController(config)` | 创建并持有 Controller，监听前后台 |
| Composable | `SecureKeyboardOverlay` | 页面内容 + 键盘 Overlay |
| Composable | `SecureKeyboardHost` | 仅键盘宿主（可自行摆放） |
| Composable | `SecureField` | 安全输入框 |
| Composable | `SecurePinBoxes` | 分格输入 |
| Class | `KeyboardController` | show / dismiss / getPin / takePin… |
| Data | `SecureKeyboardConfig` | 行为配置 |
| Data | `SecureKeyboardTheme` | 键盘视觉主题 |

---

## SecureKeyboardConfig

```kotlin
SecureKeyboardConfig(
    minLength = 4,
    maxLength = 16,
    shuffleOnShow = true,
    shuffleDigits = true,
    shuffleLetters = false,
    clearOnDismiss = false,
    theme = SecureKeyboardTheme.Default,
)
```

### 长度

| 属性 | 类型 | 默认 | 说明 |
| --- | --- | --- | --- |
| `minLength` | `Int` | `0` | 确认（`confirm`）时的最小长度 |
| `maxLength` | `Int` | `16` | 全局默认最大长度（1～64）；`SecurePinBoxes` 会按格数覆盖对应 target |

### 乱序

| 属性 | 类型 | 默认 | 说明 |
| --- | --- | --- | --- |
| `shuffleOnShow` | `Boolean` | `true` | 打开键盘时是否乱序当前盘 |
| `shuffleOnComplete` | `Boolean` | `false` | `confirm` / `takePin` 后是否重排 |
| `shuffleOnEachKey` | `Boolean` | `false` | 每次按键后是否重排（一般保持 `false`） |
| `shuffleDigits` | `Boolean` | `true` | 数字键是否参与乱序 |
| `shuffleLetters` | `Boolean` | `false` | 字母键是否参与乱序 |
| `shuffleSymbols` | `Boolean` | `false` | 符号键是否参与乱序 |
| `shuffleFunctionKeys` | `Boolean` | `false` | 功能键位置是否也乱序；`false` 时仅字符键乱序 |

> 空格键**不参与**乱序。

### 生命周期 / 清理

| 属性 | 类型 | 默认 | 说明 |
| --- | --- | --- | --- |
| `clearOnDismiss` | `Boolean` | `false` | 点遮罩 / 返回关闭时是否清空**当前** target（「完成」本身不清空） |
| `hideOnBackground` | `Boolean` | `true` | App 进后台时隐藏键盘 |
| `clearOnBackground` | `Boolean` | `true` | App 进后台时清空**全部** target |

### 超时 / 锁定

| 属性 | 类型 | 默认 | 说明 |
| --- | --- | --- | --- |
| `inputTimeoutMs` | `Long` | `0` | 无操作超时自动清空（毫秒），`0` = 关闭 |
| `lockAfterTimeoutMs` | `Long` | `0` | 超时后锁定直至重新 `show`，`0` = 关闭 |
| `maxConfirmErrors` | `Int` | `0` | 连续确认失败达到上限后锁定，`0` = 关闭 |

### 安全 / 展示

| 属性 | 类型 | 默认 | 说明 |
| --- | --- | --- | --- |
| `showPlaintext` | `Boolean` | `false` | 输入框默认显示明文（仍建议业务用 `getPin`） |
| `enableFlagSecure` | `Boolean` | `true` | 键盘可见时启用 `FLAG_SECURE`（防截屏） |
| `blockWhenObscured` | `Boolean` | `true` | 窗口被遮挡时禁止 get / take / confirm |
| `enableEnvironmentCheck` | `Boolean` | `false` | 打开时做环境启发式检测 |
| `lockOnHighRisk` | `Boolean` | `false` | 高风险时直接锁定键盘 |
| `theme` | `SecureKeyboardTheme` | `Default` | 键盘视觉主题 |

---

## SecureKeyboardTheme

用于键盘面板外观（颜色为 `Long` ARGB，如 `0xFF474749`）。

| 属性 | 默认 | 说明 |
| --- | --- | --- |
| `panelBackground` | `0xFF7D7D7D` | 面板背景 |
| `keyBackground` | `0xFF474749` | 按键背景 |
| `keyPressed` | `0xFF868683` | 按下态 |
| `keyText` | `0xFFFFFFFF` | 键文字颜色 |
| `headerTitle` | `0xFFBFBFBF` | 标题颜色 |
| `headerDone` | `0xFFFFFFFF` | 「完成」颜色 |
| `keyHeightDp` | `48` | 键高 |
| `keyIconDp` | `24` | 删除 / Shift 图标边长 |
| `functionTextSp` | `15` | ABC / 123 等功能键字号 |
| `verticalGapDp` | `4` | 行间距 |
| `bottomPaddingDp` | `8` | 导航 inset 之上的额外底边距 |
| `numberCornerDp` | `4` | 数字键圆角 |
| `letterCornerDp` | `5` | 字母键圆角 |
| `numberTextSp` | `22` | 数字键字号 |
| `letterTextSp` | `16` | 字母键字号 |
| `headerTextSp` | `15` | 标题字号 |

```kotlin
SecureKeyboardConfig(
    theme = SecureKeyboardTheme(
        panelBackground = 0xFF2C2C2EL,
        keyBackground = 0xFF3A3A3CL,
        keyHeightDp = 50f,
        numberTextSp = 24f,
    ),
)
```

---

## SecureField

专用单行输入框，点击弹出安全键盘。

### 参数

| 参数 | 类型 | 默认 | 说明 |
| --- | --- | --- | --- |
| `controller` | `KeyboardController` | — | 控制器 |
| `targetId` | `Any` | — | 缓冲标识（如 `"pin"`） |
| `initialMode` | `KeyboardMode` | `Number` | 打开时的盘：`Number` / `Letter` / `Symbol` |
| `modifier` | `Modifier` | `Modifier` | 外层修饰 |
| `enabled` | `Boolean` | `true` | 是否可点 |
| `hint` | `String` | `"请输入"` | 占位文案 |
| `label` | `String?` | `null` | 上方标签 |
| `style` | `SecureFieldStyle` | `SecureFieldDefaults.style()` | 视觉样式 |
| `labelContent` | 槽位 | `null` | 自定义标签 |
| `leading` / `trailing` | 槽位 | `null` | 左右图标区 |
| `content` | 槽位 | `null` | 完全自定义内容区 |

### SecureFieldStyle（常用）

| 属性 | 默认 | 说明 |
| --- | --- | --- |
| `minHeight` | `48.dp` | 最小高度 |
| `shape` | `RoundedCornerShape(8.dp)` | 形状 |
| `borderWidth` / `focusedBorderWidth` | `1.dp` / `1.5.dp` | 边框宽度 |
| `borderColor` / `focusedBorderColor` | 灰 / 主色 | 边框颜色 |
| `containerColor` / `focusedContainerColor` | 白 | 背景 |
| `textStyle` / `textColor` | `16.sp` | 输入文字 |
| `hintTextStyle` / `hintColor` | `16.sp` | 占位 |
| `showCursor` | `true` | 是否显示光标 |
| `cursorColor` / `cursorWidth` / `cursorHeight` | — | 光标样式 |

```kotlin
SecureField(
    controller = controller,
    targetId = "pin",
    initialMode = KeyboardMode.Number,
    label = "支付密码",
    hint = "请输入支付密码",
    style = SecureFieldDefaults.style().copy(
        focusedBorderColor = Color(0xFF1565C0),
        cursorColor = Color(0xFF1565C0),
    ),
)
```

---

## SecurePinBoxes

分格式 PIN / 验证码输入，`boxCount` 限制在 **4～8**。

### 参数

| 参数 | 类型 | 默认 | 说明 |
| --- | --- | --- | --- |
| `controller` | `KeyboardController` | — | 控制器 |
| `targetId` | `Any` | — | 缓冲标识 |
| `boxCount` | `Int` | — | 方框个数（自动 clamp 到 4～8） |
| `modifier` | `Modifier` | `Modifier` | 外层修饰 |
| `enabled` | `Boolean` | `true` | 是否可点 |
| `initialMode` | `KeyboardMode` | `Number` | 打开盘类型 |
| `label` | `String?` | `null` | 标签 |
| `style` | `SecurePinBoxStyle` | `SecurePinBoxDefaults.style()` | 样式 |
| `labelContent` | 槽位 | `null` | 自定义标签 |
| `cellContent` | 槽位 | `null` | 完全自定义单格 |
| `onCompleted` | `(Int) -> Unit` | `null` | 填满时回调（参数为长度） |

### SecurePinBoxStyle（常用）

| 属性 | 默认 | 说明 |
| --- | --- | --- |
| `boxWidth` / `boxHeight` | `48.dp` | 单格尺寸 |
| `shape` | `RoundedCornerShape(8.dp)` | 圆角 |
| `rowArrangement` | `spacedBy(10.dp, Center)` | 排布与间距 |
| `borderWidth` / `focusedBorderWidth` / `filledBorderWidth` | `0` / `1.5` / `0` | 各态边框宽 |
| `borderColor` / `focusedBorderColor` / `filledBorderColor` | 透明 / 绿 / 透明 | 各态边框色 |
| `containerColor` / `focusedContainerColor` / `filledContainerColor` | `#F2F2F2` | 各态背景 |
| `textStyle` / `textColor` | `20.sp` | 格内文字 |
| `showCursor` | `false` | 是否在当前格显示光标 |

```kotlin
SecurePinBoxes(
    controller = controller,
    targetId = "code",
    boxCount = 6,
    style = SecurePinBoxDefaults.style().copy(
        focusedBorderColor = Color(0xFF2E7D32),
        boxWidth = 48.dp,
        boxHeight = 48.dp,
    ),
    onCompleted = { len ->
        val code = controller.getPin("code")
        // …
    },
)
```

常量：`SecurePinBoxDefaults.MinCount` = 4，`SecurePinBoxDefaults.MaxCount` = 8。

---

## KeyboardController

### 创建

```kotlin
val controller = rememberKeyboardController(SecureKeyboardConfig(/* … */))
```

配置变更时可通过 `updateConfig` 热更新（`rememberKeyboardController` 已自动对接）。

### 常用方法

| 方法 | 说明 |
| --- | --- |
| `show(targetId, mode, context?)` | 打开键盘并绑定 target |
| `dismiss()` / `hideKeyboard()` | 关闭键盘（受 `clearOnDismiss` 影响） |
| `onDonePressed()` | 「完成」：只关键盘，保留输入 |
| `getPin(targetId?)` | **读取**明文，不清空 |
| `takePin(targetId?)` | 读取明文并**清空**该 target |
| `clearPin(targetId?)` | `null` 清空全部；否则清空指定 target |
| `getPinLength(targetId?)` / `pinLengthFor(targetId)` | 当前长度 |
| `displayTextFor(targetId)` | 展示串（掩码或明文） |
| `setTargetMaxLength(targetId, maxLen)` | 覆盖该 target 最大长度 |
| `togglePlaintext(show)` | 切换明文 / 掩码展示 |
| `confirm(forceDismiss)` | 校验 `minLength` 后回调 `Completed` 并 take |
| `setListener { event -> … }` | 监听内容 / 状态 / 完成 / 错误 |
| `unlock()` | 解除锁定 |

### `getPin` vs `takePin`

| | `getPin` | `takePin` |
| --- | --- | --- |
| 返回明文 | ✅ | ✅ |
| 是否清空缓冲 | ❌ | ✅ |
| 典型场景 | 预览、二次校验 | 提交后立即从内存清除 |

```kotlin
// 仅查看
val preview = controller.getPin("password")

// 提交并清除
val pin = controller.takePin("password")
submit(pin)
```

### 可观察状态（Compose）

| 属性 | 说明 |
| --- | --- |
| `visible` | 键盘是否显示 |
| `mode` | 当前盘 |
| `displayText` | 当前活跃 target 展示文案 |
| `pinLengthState` | 当前活跃 target 长度 |
| `activeTargetId` | 当前绑定的 target |
| `inputState` | `Idle` / `Visible` / `Locked` / `Completed` |

---

## 事件与错误

```kotlin
LaunchedEffect(controller) {
    controller.setListener { event ->
        when (event) {
            is SecureKeyboardEvent.ContentChanged -> { /* length, displayText */ }
            is SecureKeyboardEvent.StateChanged -> { /* state */ }
            is SecureKeyboardEvent.Completed -> { /* pin */ }
            is SecureKeyboardEvent.Error -> { /* error */ }
        }
    }
}
```

| 事件 | 说明 |
| --- | --- |
| `ContentChanged(length, displayText)` | 内容变化 |
| `StateChanged(state)` | 状态机变化 |
| `Completed(pin)` | `confirm` 成功（已 take） |
| `Error(error)` | 见下表 |

| 错误 | 说明 |
| --- | --- |
| `TooShort(min, actual)` | 短于 `minLength` |
| `TooLong(max)` | 超过最大长度 |
| `Obscured` | 窗口被遮挡 |
| `Locked` | 已锁定 |
| `EnvironmentRisk(risks)` | 环境检测风险 |
| `DuplicateSubmit` | 重复提交 |

---

## 乱序策略

| 时机 | 相关配置 |
| --- | --- |
| 打开键盘 | `shuffleOnShow` + `shuffleDigits` / `Letters` / `Symbols` |
| 切换数字 / 字母 / 符号盘 | 进入目标盘时按对应开关乱序 |
| 每次按键 | 仅 `shuffleOnEachKey = true`（默认关闭） |
| `confirm` / `takePin` | `shuffleOnComplete` |

---

## Overlay / Host

```kotlin
// 推荐：内容 + 键盘
SecureKeyboardOverlay(
    controller = controller,
    dismissOnTouchOutside = true, // 点遮罩关闭
) {
    /* 页面内容 */
}

// 或仅挂 Host（自行决定布局）
SecureKeyboardHost(
    controller = controller,
    dismissOnTouchOutside = true,
)
```

| 参数 | 说明 |
| --- | --- |
| `dismissOnTouchOutside` | `true` 时点击键盘上方空白关闭 |

弹出 / 收起带接近系统 IME 的上下滑动动画；面板背景铺满至屏幕底（含导航区）。

---

## Demo

仓库内 `:app` 模块为示例页：

- 支付密码 / 登录密码（`SecureField`）
- 6 格验证码（`SecurePinBoxes`）
- 配置开关：数字乱序、字母乱序、明文、关闭时清空

运行：

```bash
./gradlew :app:installDebug
```

---

## 注意事项

1. **必须**用 SDK 提供的 `SecureField` / `SecurePinBoxes`，不要接系统 IME。
2. 多个输入框共用一个 `KeyboardController` 时，请保证 **`targetId` 唯一**。
3. 提交敏感数据优先 **`takePin`**，减少明文驻留。
4. 「完成」≠ 提交：只关键盘；业务提交请显式调用 API。
5. `enableFlagSecure` 开启后，键盘可见期间系统截屏可能被限制（符合安全预期）。
6. `SecurePinBoxes` 的 `boxCount` 会写入该 target 的最大长度，与全局 `maxLength` 独立。

---

## License

请按仓库实际许可证填写（上传 GitHub 时补充 `LICENSE` 文件）。
