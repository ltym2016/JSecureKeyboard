# 安全键盘业务逻辑规格（来自 XTQM 现实现）

> 用途：按此规格用 Compose 实现 `core` + `compose`；Demo 放在 `app` 模块。  
> 只含业务 / 安全 / 交互 / 键位 / 资源规则，不含 XTQM 业务耦合（如 `XTQM.VerifyPIN`、`CommonDialog`）。

---

## 0. 目标

自定义安全键盘 SDK，用于 PIN/密码输入：

1. 拦截系统软键盘，只用自定义键盘输入
2. **明文不进入输入框**，输入框只显示掩码
3. 提供防截屏、防悬浮窗点击劫持、禁粘贴/Autofill/读屏等加固
4. 数字键盘乱序；支持数字 / 字母 / 符号切换

**安全边界说明（现实现原话含义）**：会话映射加密是应用层混淆，不是商用密码机级别；内存 dump 难以直接看到连续明文 PIN，但不是硬件级保护。

---

## 1. 模块职责（现结构 → 新项目应对齐）

| 能力块 | 现类 | 新项目建议 |
|---|---|---|
| 对外门面：显示/隐藏、取 PIN、加固输入框、窗口安全 | `KeyBoardDialogUtils` | `SecureKeyboardController` / Compose State |
| 键盘状态机 + PIN 缓冲 + 乱序 | `IBKeyboardView` | `PinSession` + `KeyboardController` |
| 键位绘制 / 触摸安全 | `CustomKeyboardView` | Compose 键盘 UI + 可选 SecureTouch View |
| 输入框掩码展示 | `IBPasswordTransformationMethod` | Compose 直接画 `•`×length，可不迁移该类 |

建议模块拆分：

- `core`：无 UI。`PinSession`、`KeyAction`、三套键表字面量、乱序、会话映射
- `compose`：键盘 UI、Sheet/Dialog、安全窗口副作用、掩码字段
- `app`：验收用例对应的 Demo（数字/字母/切换目标/takePin/FLAG_SECURE），不打进 SDK

---

## 2. PIN 影子缓冲（核心业务）

### 2.1 常量

- `MAX_PIN_LEN = 16`
- `SESSION_KEY_LEN = 32`
- 掩码字符 `MASK = '•'`（U+2022）
- 内部缓冲：`char[] pinBuffer[MAX_PIN_LEN]`，`int pinLength`
- 会话密钥：`byte[] sessionKey[32]`，`SecureRandom` 填充

### 2.2 映射加解密（对称）

```text
mapEncrypt(plain, index):
  key = sessionKey[index % 32] & 0xFF
  pos = (index * 0x5B + 0x1F) & 0xFF
  return (char)(plain XOR key XOR pos)

mapDecrypt(encrypted, index) == mapEncrypt(encrypted, index)  // 同函数
```

规则：

- `append`：若 `pinLength >= 16` 则忽略；否则 `pinBuffer[pinLength] = mapEncrypt(c, pinLength)`，`pinLength++`，刷新掩码 UI
- `delete`：若 `pinLength <= 0` 忽略；否则 `pinLength--`，`pinBuffer[pinLength] = '\0'`，刷新掩码
- **EditText/输入框内容永远只是 `MASK` 重复 `pinLength` 次**，光标在末尾
- `getPin()`：解密到临时 `char[]`，转 `String` 返回；`finally` 里 `Arrays.fill(plain, '\0')`
- `takePin()`：`getPin()` 后立刻 `clearPin()`
- `clearPin()`：清空 `pinBuffer`、`pinLength=0`、清零并重新生成 `sessionKey`、输入框清空
- 构造时 / clear 后都要 `renewSessionKey()`（`SecureRandom.nextBytes`）

### 2.3 切换输入目标

- 若 `show(新输入框) != 当前输入框`：先 `clearPin()`，再绑定新输入框（防串 PIN）
- 同一输入框再次 show：不清空，同步当前掩码长度

---

## 3. 键盘模式与按键动作

### 3.1 状态

- `isNumber`：当前是否数字键盘（默认 true）
- `isUpper`：字母是否大写（默认 false）
- `isSymbol`：字母面板上是否显示符号键盘（默认 false）

可见性（现实现）：

- 数字盘与字母/符号盘互斥显示
- Header（标题「安全键盘输入」+「完成」）在 show 时可见，hide 时隐藏
- Preview（气泡）一律关闭：`setPreviewEnabled(false)` / Compose 不做 preview

### 3.2 按键 code → 行为

| code | 常量名（现） | 含义 | 行为 |
|---:|---|---|---|
| 普通字符 code（ASCII 等） | — | 字符键 | `appendPinChar((char) code)` |
| `-5` | `Keyboard.KEYCODE_DELETE` | 字母/符号删除 | `deletePinChar()`，可长按重复 |
| `-35` | 自定义 | 数字盘删除 | 同上，可长按重复 |
| `-1` | `Keyboard.KEYCODE_SHIFT` | 大小写 | 切换 `isUpper`，字母 label/code ±32 |
| `-2` | `Keyboard.KEYCODE_MODE_CHANGE` | 数字 ↔ 字母 | 数字→字母；字母/符号→数字（并乱序） |
| `90001` | 自定义 | 字母 ↔ 符号 | 在字母面板内切换符号盘 |
| `32` | — | 空格 | 作为字符 append（字母盘空格键 `isRepeatable`） |
| `-3` | `Keyboard.KEYCODE_CANCEL` | 取消 | hide 键盘（现 listener 有，UI 主路径用「完成」） |

「完成」/遮罩关闭：`hideKeyboard()` + dismiss 弹层。

### 3.3 大小写切换规则

- 仅处理「纯字母」label（`a-z` / `A-Z`）
- 小写→大写：`label.toUpperCase()`，`codes[0] -= 32`
- 大写→小写：`label.toLowerCase()`，`codes[0] += 32`
- Shift 图标：未选中 / 选中两套资源（见 §4.6）

### 3.4 数字乱序

- **时机**：每次显示数字键盘时（`showNumberView`）
- **范围**：只打乱 code 在 `'0'..'9'` 的键的 `code` 与 `label`
- **不动**：`ABC`（-2）、删除（-35）的位置与功能
- 现实现：`Collections.shuffle`；新实现建议 `SecureRandom` 更稳妥

### 3.5 show 时初始模式

- 若输入框 `inputType == TYPE_CLASS_TEXT` → 字母键盘
- 否则 → 数字键盘（并乱序）

（Compose 新 SDK 用显式参数 `initialMode: Number | Letter` 替代读 InputType。）

---

## 4. 键位布局与资源细节（必须复刻）

> 宽度单位 `%p` = 相对**键盘 View 宽度**的百分比。  
> 水平 gap 写在键上时表示该键**左侧**额外间距。  
> 共用：`keyHeight = 48dp`，`verticalGap = 4dp`。三套键盘共用键高，切换时总高度尽量一致、不跳动。

### 4.1 数字键盘（4 行 × 3 列）

默认属性：`keyWidth=32%p`，`horizontalGap=1%p`，`keyHeight=48dp`，`verticalGap=4dp`

```text
[1] [2] [3]
[4] [5] [6]
[7] [8] [9]
[ABC] [0] [⌫]
```

| 行 | 键 | code | label/icon | width | gap | 其它 |
|---:|---|---:|---|---:|---:|---|
| 1 | 1 | 49 | `"1"` | 32% | 1%（默认） | |
| 1 | 2 | 50 | `"2"` | 32% | 1% | |
| 1 | 3 | 51 | `"3"` | 32% | 1% | |
| 2 | 4 | 52 | `"4"` | 32% | 1% | |
| 2 | 5 | 53 | `"5"` | 32% | 1% | |
| 2 | 6 | 54 | `"6"` | 32% | 1% | |
| 3 | 7 | 55 | `"7"` | 32% | 1% | |
| 3 | 8 | 56 | `"8"` | 32% | 1% | |
| 3 | 9 | 57 | `"9"` | 32% | 1% | |
| 4 | ABC | -2 | `"ABC"` | 32% | 1% | 切字母盘 |
| 4 | 0 | 48 | `"0"` | 32% | 1% | 参与乱序 |
| 4 | ⌫ | -35 | icon `keyboard_del_default_number` | 32% | 1% | `isRepeatable` |

绘制：

- 数字/ABC 文字：**白色、加粗、22sp**（`keyboard_number_key_text_size`）
- 键背景：`keyboard_number_selector_bg`（圆角 **4dp**）
- 删除：图标居中不变形（见 §4.6）

### 4.2 字母键盘

默认属性：`keyWidth=10%p`，`horizontalGap=1%p`，`keyHeight=48dp`，`verticalGap=4dp`  
默认小写；Shift 切换大小写。

```text
q w e r t y u i o p
  a s d f g h j k l
⇧  z x c v b n m  ⌫
[123]  [  空格  ]  [#+ =]
```

**第 1 行**（10 键，均 `8.9%p`）

| 键 | code | label | width | edge |
|---|---:|---|---:|---|
| q | 113 | q | 8.9% | left |
| w | 119 | w | 8.9% | |
| e | 101 | e | 8.9% | |
| r | 114 | r | 8.9% | |
| t | 116 | t | 8.9% | |
| y | 121 | y | 8.9% | |
| u | 117 | u | 8.9% | |
| i | 105 | i | 8.9% | |
| o | 111 | o | 8.9% | |
| p | 112 | p | 8.9% | right |

**第 2 行**（9 键，均 `9%p`；首键左 gap `5.5%p`）

| 键 | code | label | width | gap | edge |
|---|---:|---|---:|---:|---|
| a | 97 | a | 9% | **5.5%** | left |
| s | 115 | s | 9% | 1% | |
| d | 100 | d | 9% | 1% | |
| f | 102 | f | 9% | 1% | |
| g | 103 | g | 9% | 1% | |
| h | 104 | h | 9% | 1% | |
| j | 106 | j | 9% | 1% | |
| k | 107 | k | 9% | 1% | |
| l | 108 | l | 9% | 1% | right |

**第 3 行**

| 键 | code | label/icon | width | gap | 其它 |
|---|---:|---|---:|---:|---|
| ⇧ | -1 | `icon_keyboard_capital_default` / `_selected` | **13%** | 1% | `isModifier`+`isSticky`；按 `isUpper` 换图标 |
| z | 122 | z | 9% | **2%** | |
| x | 120 | x | 9% | 1% | |
| c | 99 | c | 9% | 1% | |
| v | 118 | v | 9% | 1% | |
| b | 98 | b | 9% | 1% | |
| n | 110 | n | 9% | 1% | |
| m | 109 | m | 9% | 1% | |
| ⌫ | -5 | `keyboard_del_word` | **13%** | **2%** | `isRepeatable` |

**第 4 行**（`rowEdgeFlags=bottom`）

| 键 | code | label | width | 其它 |
|---|---:|---|---:|---|
| 123 | -2 | `123` | **19%** | → 数字盘（并乱序） |
| 空格 | 32 | `空格` | **58%** | `isRepeatable`；append `' '` |
| #+= | 90001 | `#+=` | **19%** | → 符号盘；edge=right |

键背景：`keyboard_selector_bg`（圆角 **5dp**）；键文字默认白色。

### 4.3 符号键盘

默认属性：`keyWidth=10%p`，`horizontalGap=1%p`，`keyHeight=48dp`，`verticalGap=4dp`  
多数字符键宽 **9%p**。

**第 1 行：** `! @ # $ % ^ & * ( )`

| 键 | code | label | width | edge / 备注 |
|---|---:|---|---:|---|
| ! | 33 | `!` | 9% | left |
| @ | 64 | `@` | 9% | XML 用 `&#64;` |
| # | 35 | `#` | 9% | |
| $ | 36 | `$` | 9% | |
| % | 37 | `%` | 9% | |
| ^ | 94 | `^` | 9% | |
| & | 38 | `&` | 9% | XML 用 `&#38;` |
| * | 42 | `*` | 9% | |
| ( | 40 | `(` | 9% | |
| ) | 41 | `)` | 9% | right |

**第 2 行：** `' " = _ : ; ? ~ | ·`

| 键 | code | label | width | 备注 |
|---|---:|---|---:|---|
| ' | 39 | `'` | 9% | left |
| " | 34 | `"` | 9% | XML 转义 |
| = | 61 | `=` | 9% | |
| _ | 95 | `_` | 9% | |
| : | 58 | `:` | 9% | |
| ; | 59 | `;` | 9% | |
| ? | 63 | `?` | 9% | XML 写 `\?` |
| ~ | 126 | `~` | 9% | |
| \| | 124 | `\|` | 9% | |
| · | 183 | `·` | 9% | middle dot；right |

**第 3 行：** `+ - \ / [ ] { }` + 删除

| 键 | code | label/icon | width | gap | 其它 |
|---|---:|---|---:|---:|---|
| + | 43 | `+` | 9% | **3.5%** | |
| - | 45 | `-` | 9% | 1% | |
| \ | 92 | `\` | 9% | 1% | XML `\\` |
| / | 47 | `/` | 9% | 1% | |
| [ | 91 | `[` | 9% | 1% | |
| ] | 93 | `]` | 9% | 1% | |
| { | 123 | `{` | 9% | 1% | |
| } | 125 | `}` | 9% | 1% | |
| ⌫ | -5 | `keyboard_del_word` | **13%** | **3.5%** | `isRepeatable` |

**第 4 行：** `123` | `,` `.` `<` `>` `€` `￡` `¥` | `ABC`

| 键 | code | label | width | gap | 其它 |
|---|---:|---|---:|---:|---|
| 123 | -2 | `123` | **13%** | 1% | → 数字盘 |
| , | 44 | `,` | 9% | **2%** | |
| . | 46 | `.` | 9% | 1% | |
| < | 60 | `<` | 9% | 1% | XML `&#60;` |
| > | 62 | `>` | 9% | 1% | XML `&#62;` |
| € | 8364 | `€` | 9% | 1% | |
| ￡ | 163 | `￡` | 9% | 1% | |
| ¥ | 165 | `¥` | 9% | 1% | |
| ABC | 90001 | `ABC` | **13%** | **2%** | → 字母盘（`isSymbol=false`）；right |

特殊字符注意 XML/字符串转义：`@` `&` `"` `<` `>` `\` `?`。

### 4.4 UI 壳

| 项 | 现实现值 |
|---|---|
| 弹出位置 | 底部 Dialog / Sheet |
| 键盘区背景 | `#7d7d7d` |
| 壳根背景 | 透明 `#00000000` |
| 底部内边距 | `paddingBottom=40dp` |
| Header 标题 | 居中「安全键盘输入」，`#bfbfbf`，`15sp` |
| Header 完成 | 右对齐「完成」，`#ffffff`，`15sp`，右 margin `10dp`，padding `10dp` |
| 数字盘背景 selector | `keyboard_number_selector_bg` |
| 字母/符号盘背景 selector | `keyboard_selector_bg` |
| 键文字色 | `#ffffff` |
| Preview | 禁用（`keyPreviewLayout=@null` + `setPreviewEnabled(false)`） |
| 弹出动画 | 底部滑入/滑出，duration **200ms**（`keyboard_anim_start` / `keyboard_anim_dismiss`） |
| Dialog 主题 | 无标题、透明窗背景、`backgroundDimEnabled=false`、`windowIsFloating=true` |
| 键盘 Window | `FLAG_NOT_FOCUSABLE`（现实现为了不抢输入框焦点、保持光标）；Compose 可改为自绘光标/掩码，不必照搬 |
| SoftInput | `SOFT_INPUT_STATE_ALWAYS_HIDDEN` |
| 点击外部 | `setCanceledOnTouchOutside(true)`（现有遮罩 View `keyboard_back_hide` 也可关闭） |

图标绘制规则（`drawCenteredIcon`）：

1. 取 drawable 固有宽高
2. 若大于按键区域：`scale = min(1, keyW/iw, keyH/ih)` 等比缩小
3. 在按键矩形内居中绘制，**不拉伸变形**

### 4.5 颜色 / 尺寸 / 样式一览

| 资源名 | 值 | 用途 |
|---|---|---|
| 键盘面板背景 | `#7d7d7d` | layout 硬编码 |
| `keyboard_key_color` | `#474749` | 键默认背景 |
| `keyboard_key_select_color` | `#868683` | 键按下背景 |
| `keyboard_white` | `#ffffff` | 键文字 / 完成 |
| Header 标题色 | `#bfbfbf` | layout 硬编码 |
| `keyboard_transparent` | `#00000000` | Dialog 窗背景 |
| `keyboard_key_height` | `48dp` | 三盘共用键高 |
| `keyboard_verticalGap` | `4dp` | 行距 |
| `keyboard_horizontalGap` | `5dp` | 定义存在，XML 多用 `%p` |
| `keyboard_number_key_text_size` | `22sp` | 数字盘文字 |
| 数字键圆角 | `4dp` | number selector |
| 字母键圆角 | `5dp` | letter selector |

### 4.6 图标资源清单（需迁入新 SDK）

来源：`XTQM/library/src/main/res/drawable-xxhdpi/`

| 文件 | 像素 (xxhdpi) | 用途 |
|---|---|---|
| `keyboard_del_default_number.png` | 93×60 | 数字盘删除键 |
| `keyboard_del_word.png` | 75×48 | 字母/符号盘删除键 |
| `icon_keyboard_capital_default.png` | 54×51 | Shift 未选中（小写） |
| `icon_keyboard_capital_selected.png` | 54×51 | Shift 选中（大写） |

可选（现工程有但主路径未强依赖）：`keyboard_space.png`、`keyboard_shift.png`、`keyboard_delete.png`、`keyboard_backspace.png`、`keyboard_done.png`、`keyboard_enlarge.9.png` 等；新 SDK 可只迁上表 4 个。

Drawable XML（Compose 可用等价 Brush/Shape）：

- `keyboard_number_selector_bg.xml`：默认 `#474749` / 按下 `#868683`，圆角 4dp
- `keyboard_selector_bg.xml`：默认 `#474749` / 按下 `#868683`，圆角 5dp

Anim：

- `keyboard_anim_start.xml`：`fromYDelta=100%` → `0`，200ms
- `keyboard_anim_dismiss.xml`：`0` → `100%`，200ms

---

## 5. 安全加固规则（必须实现）

### 5.1 窗口 FLAG_SECURE（禁截屏/录屏）

键盘显示期间对以下 Window 加 `FLAG_SECURE`：

1. Activity Window
2. 键盘自身 Dialog/Sheet Window
3. 输入框所在宿主 Window（若与 Activity/键盘不同，例如外层 PIN Dialog）

关闭时：

- 若弹出前该 Window **原本没有** `FLAG_SECURE` → 清除
- 若原本就有 → **不清除**（避免破坏业务侧已有设置）

用标志位记录：`secureApplied`、`activitySecureBefore`、`hostSecureBefore`。

### 5.2 防点击劫持

- 键盘根布局、数字/字母 KeyboardView、Header、输入框：`setFilterTouchesWhenObscured(true)`
- 自定义 View 覆写：若 `MotionEvent` 带
  - `FLAG_WINDOW_IS_OBSCURED` → 丢弃
  - API 29+ `FLAG_WINDOW_IS_PARTIALLY_OBSCURED` → 丢弃

Compose：可用 AndroidView 包装 SecureTouch 拦截，或在 Dialog Window 层设置同等过滤。

### 5.3 输入框加固（现 `hardenPinEditText`）

- 禁止长按 / 选择 / 复制粘贴菜单（ActionMode 直接 return false）
- API 23+：Insertion ActionMode 同样禁用
- API 26+：`IMPORTANT_FOR_AUTOFILL_NO`
- `IMPORTANT_FOR_ACCESSIBILITY_NO`（TalkBack 不读 PIN）
- `filterTouchesWhenObscured = true`
- 隐藏系统软键盘；禁止 focus 时弹出系统键盘

Compose 等价：只读掩码字段 + 禁用系统键盘 + 无上下文粘贴菜单 + 关闭 autofill semantics。

### 5.4 键盘区域无障碍

- 键盘根：`IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS`
- 单个 KeyboardView：`IMPORTANT_FOR_ACCESSIBILITY_NO`
- 目的：TalkBack **不朗读按键内容**

### 5.5 剪贴板

- show 时清一次剪贴板
- 键盘 Dialog dismiss 时再清一次
- API 28+：`clearPrimaryClip()`；更低：`setPrimaryClip(空)`

### 5.6 生命周期清理

- 宿主页面/PIN 弹窗 destroy 或 dismiss：`clearPin()` + 关闭键盘 + 恢复 FLAG_SECURE
- 避免 PIN 残留在缓冲或掩码框

---

## 6. 对外 API（现行为，新 SDK 应对齐语义）

```text
show(target, initialMode?)  // 绑定输入目标，弹键盘，应用安全策略
dismiss()                   // 关弹层；若未 showing 也要尝试 clearScreenSecure
hideSystemSoftKeyboard()    // 禁系统键盘 + harden 输入框
getPin(): String            // 解密明文，不清空（调用方尽快用完）
takePin(): String           // 取明文并 clearPin
clearPin()                  // 清缓冲 + 会话密钥轮换 + 清 UI 掩码
getPinLength(): Int
```

集成约定：

- 业务校验/登录 **必须用 `getPin()`/`takePin()`**，禁止读输入框文本（输入框只有 `••••`）
- PIN 用完应 `clearPin()` 或优先 `takePin()`

---

## 7. 输入框掩码展示（现 Transformation 行为）

现 `IBPasswordTransformationMethod`：基于系统 PasswordTransformation，最新输入字符会短暂可见后立刻变点（实现里 `postAtTime(..., 0)`，等于几乎不延迟）。

**Compose 建议简化（推荐）：**

- UI 只显示 `•`.repeat(pinLength)
- 不做「最后一位闪明文」（更安全，也更简单）
- 若产品要「末位短暂可见」，再做成可配置 `revealLastCharMillis`

---

## 8. 视觉/交互细节清单

- [ ] 数字键大号加粗白字（22sp Bold）
- [ ] Shift 两态图标（default / selected）
- [ ] 删除键两套图标（数字盘 / 字母符号盘）
- [ ] 删除键长按连续删
- [ ] 空格可输入（字母盘，且 isRepeatable）
- [ ] 键按下态背景变化（selector）
- [ ] 图标居中不变形
- [ ] Header「安全键盘输入」+「完成」收起
- [ ] 底部弹出，点击完成关闭；可点外部关闭
- [ ] 无 key preview 气泡
- [ ] 底部 padding 40dp；背景 `#7d7d7d`
- [ ] 切换数字/字母/符号时总高度不跳动

---

## 9. 明确不要迁到新 SDK 的东西

- `android.inputmethodservice.Keyboard` / `KeyboardView`（已废弃）
- 反射读 `mLabelTextSize`
- 静态 `IBKeyboardView.isUpper`
- 与 `XTQM.VerifyPIN`、`CommonDialog`、`ExpandUtils.inputPinCode` 的业务耦合
- 依赖 EditText `InputType` 才能切模式（改为 API 参数更清晰）
- 未使用的旧图标/preview layout（除非视觉需要）

---

## 10. 验收用例（重写后用这个测）

1. 弹出数字盘，0–9 顺序相对上次变化；ABC/删除位置不变
2. 输入超过 16 位被忽略
3. 输入框始终只有 `•`，`getPin()` 才是明文
4. 切换另一个输入目标后 PIN 被清空
5. `takePin()` 后长度为 0，再次 get 为空
6. 字母 Shift 后输入大写；再 Shift 回小写
7. 数字 ↔ 字母 ↔ 符号切换正确；符号 `ABC` 回字母，`123` 回数字
8. 键盘显示期间截屏/录屏应为黑屏或被系统禁止
9. 关闭键盘后，若业务未设 FLAG_SECURE，可恢复截屏
10. 悬浮窗遮挡时点击按键无效
11. 系统键盘不弹出；无法粘贴进 PIN 框
12. dismiss/页面销毁后缓冲与剪贴板被清理

---

## 附录 A. 可粘贴的键表数据（Kotlin 伪代码）

```kotlin
/** 按键语义（UI 与 core 共用） */
sealed class KeyAction {
    data class CharKey(val code: Int, val label: String) : KeyAction()
    data object Delete : KeyAction()          // -5 或 -35，由面板区分图标
    data object Shift : KeyAction()           // -1
    data object ModeNumberLetter : KeyAction() // -2
    data object ModeLetterSymbol : KeyAction() // 90001
}

data class KeySpec(
    val action: KeyAction,
    val widthPercent: Float,
    val gapStartPercent: Float = 1f,
    val repeatable: Boolean = false,
    val icon: KeyIcon? = null,
    val edge: KeyEdge? = null,
)

enum class KeyIcon { DeleteNumber, DeleteWord, ShiftDefault, ShiftSelected }
enum class KeyEdge { Left, Right }
enum class KeyboardMode { Number, Letter, Symbol }

object KeyLayouts {
    val numberRows: List<List<KeySpec>> = listOf(
        listOf(
            KeySpec(KeyAction.CharKey(49, "1"), 32f),
            KeySpec(KeyAction.CharKey(50, "2"), 32f),
            KeySpec(KeyAction.CharKey(51, "3"), 32f),
        ),
        listOf(
            KeySpec(KeyAction.CharKey(52, "4"), 32f),
            KeySpec(KeyAction.CharKey(53, "5"), 32f),
            KeySpec(KeyAction.CharKey(54, "6"), 32f),
        ),
        listOf(
            KeySpec(KeyAction.CharKey(55, "7"), 32f),
            KeySpec(KeyAction.CharKey(56, "8"), 32f),
            KeySpec(KeyAction.CharKey(57, "9"), 32f),
        ),
        listOf(
            KeySpec(KeyAction.ModeNumberLetter, 32f), // label "ABC"
            KeySpec(KeyAction.CharKey(48, "0"), 32f),
            KeySpec(KeyAction.Delete, 32f, repeatable = true, icon = KeyIcon.DeleteNumber),
        ),
    )

    val letterRows: List<List<KeySpec>> = listOf(
        "qwertyuiop".mapIndexed { i, c ->
            KeySpec(
                KeyAction.CharKey(c.code, c.toString()),
                8.9f,
                edge = when (i) { 0 -> KeyEdge.Left; 9 -> KeyEdge.Right; else -> null },
            )
        },
        "asdfghjkl".mapIndexed { i, c ->
            KeySpec(
                KeyAction.CharKey(c.code, c.toString()),
                9f,
                gapStartPercent = if (i == 0) 5.5f else 1f,
                edge = when (i) { 0 -> KeyEdge.Left; 8 -> KeyEdge.Right; else -> null },
            )
        },
        listOf(
            KeySpec(KeyAction.Shift, 13f, icon = KeyIcon.ShiftDefault),
            *("zxcvbnm".mapIndexed { i, c ->
                KeySpec(
                    KeyAction.CharKey(c.code, c.toString()),
                    9f,
                    gapStartPercent = if (i == 0) 2f else 1f,
                )
            }.toTypedArray()),
            KeySpec(
                KeyAction.Delete, 13f,
                gapStartPercent = 2f,
                repeatable = true,
                icon = KeyIcon.DeleteWord,
            ),
        ),
        listOf(
            KeySpec(KeyAction.ModeNumberLetter, 19f), // "123"
            KeySpec(KeyAction.CharKey(32, "空格"), 58f, repeatable = true),
            KeySpec(KeyAction.ModeLetterSymbol, 19f, edge = KeyEdge.Right), // "#+="
        ),
    )

    val symbolRows: List<List<KeySpec>> = listOf(
        listOf('!', '@', '#', '$', '%', '^', '&', '*', '(', ')').mapIndexed { i, c ->
            KeySpec(
                KeyAction.CharKey(c.code, c.toString()),
                9f,
                edge = when (i) { 0 -> KeyEdge.Left; 9 -> KeyEdge.Right; else -> null },
            )
        },
        listOf('\'', '"', '=', '_', ':', ';', '?', '~', '|', '·').mapIndexed { i, c ->
            KeySpec(
                KeyAction.CharKey(if (c == '·') 183 else c.code, c.toString()),
                9f,
                edge = when (i) { 0 -> KeyEdge.Left; 9 -> KeyEdge.Right; else -> null },
            )
        },
        listOf(
            KeySpec(KeyAction.CharKey(43, "+"), 9f, gapStartPercent = 3.5f),
            KeySpec(KeyAction.CharKey(45, "-"), 9f),
            KeySpec(KeyAction.CharKey(92, "\\"), 9f),
            KeySpec(KeyAction.CharKey(47, "/"), 9f),
            KeySpec(KeyAction.CharKey(91, "["), 9f),
            KeySpec(KeyAction.CharKey(93, "]"), 9f),
            KeySpec(KeyAction.CharKey(123, "{"), 9f),
            KeySpec(KeyAction.CharKey(125, "}"), 9f),
            KeySpec(
                KeyAction.Delete, 13f,
                gapStartPercent = 3.5f,
                repeatable = true,
                icon = KeyIcon.DeleteWord,
            ),
        ),
        listOf(
            KeySpec(KeyAction.ModeNumberLetter, 13f), // "123"
            KeySpec(KeyAction.CharKey(44, ","), 9f, gapStartPercent = 2f),
            KeySpec(KeyAction.CharKey(46, "."), 9f),
            KeySpec(KeyAction.CharKey(60, "<"), 9f),
            KeySpec(KeyAction.CharKey(62, ">"), 9f),
            KeySpec(KeyAction.CharKey(8364, "€"), 9f),
            KeySpec(KeyAction.CharKey(163, "￡"), 9f),
            KeySpec(KeyAction.CharKey(165, "¥"), 9f),
            KeySpec(
                KeyAction.ModeLetterSymbol, 13f,
                gapStartPercent = 2f,
                edge = KeyEdge.Right,
            ), // "ABC"
        ),
    )
}

/**
 * PIN 会话：明文不进 UI，只进映射缓冲。
 */
class PinSession(
    private val maxLen: Int = 16,
    private val sessionKeyLen: Int = 32,
) {
    private val sessionKey = ByteArray(sessionKeyLen)
    private val pinBuffer = CharArray(maxLen)
    private var pinLength = 0
    private val random = java.security.SecureRandom()

    init { renewSessionKey() }

    private fun mapEncrypt(plain: Char, index: Int): Char {
        val key = sessionKey[index % sessionKeyLen].toInt() and 0xFF
        val pos = (index * 0x5B + 0x1F) and 0xFF
        return (plain.code xor key xor pos).toChar()
    }

    fun append(c: Char) {
        if (pinLength >= maxLen) return
        pinBuffer[pinLength] = mapEncrypt(c, pinLength)
        pinLength++
    }

    fun delete() {
        if (pinLength <= 0) return
        pinLength--
        pinBuffer[pinLength] = '\u0000'
    }

    fun getPin(): String {
        if (pinLength <= 0) return ""
        val plain = CharArray(pinLength)
        try {
            for (i in 0 until pinLength) plain[i] = mapEncrypt(pinBuffer[i], i)
            return String(plain)
        } finally {
            plain.fill('\u0000')
        }
    }

    fun takePin(): String = getPin().also { clear() }

    fun clear() {
        pinBuffer.fill('\u0000')
        pinLength = 0
        sessionKey.fill(0)
        renewSessionKey()
    }

    fun length(): Int = pinLength
    fun mask(): String = "•".repeat(pinLength)

    private fun renewSessionKey() = random.nextBytes(sessionKey)
}

/** 仅打乱数字键的 code/label；ABC/Delete 槽位不动 */
fun shuffleDigitLabels(
    digitSlots: MutableList<Pair<Int, String>>,
    random: java.security.SecureRandom = java.security.SecureRandom(),
) {
    val codes = digitSlots.map { it.first }.toMutableList()
    // Fisher–Yates with SecureRandom
    for (i in codes.lastIndex downTo 1) {
        val j = random.nextInt(i + 1)
        codes[i] = codes[j].also { codes[j] = codes[i] }
    }
    for (i in digitSlots.indices) {
        val code = codes[i]
        digitSlots[i] = code to code.toChar().toString()
    }
}
```

---

## 附录 B. 现源文件对照（便于核对）

| 能力 | 路径 |
|---|---|
| 门面 | `XTQM/library/.../keyboard/KeyBoardDialogUtils.java` |
| 状态机/PIN | `XTQM/library/.../keyboard/IBKeyboardView.java` |
| 绘制/触摸 | `XTQM/library/.../keyboard/CustomKeyboardView.java` |
| 掩码 | `XTQM/library/.../keyboard/IBPasswordTransformationMethod.java` |
| 布局壳 | `.../res/layout/keyboard_key_board_popu.xml` |
| 数字键表 | `.../res/xml/keyboard_numbers.xml` |
| 字母键表 | `.../res/xml/keyboard_word.xml` |
| 符号键表 | `.../res/xml/keyboard_symbol.xml` |
| 尺寸 | `.../res/values/keyboard_dimens.xml` |
| 颜色 | `.../res/values/keyboard_colors.xml` |
| 样式/动画 | `.../res/values/keyboard_styles.xml`，`anim/keyboard_anim_*.xml` |

---

**实现入口说明**：按本规格用 Compose 实现 `core` + `compose`，Demo 放 `app`；键表以 §4 + 附录 A 为准，资源以 §4.5–4.6 为准。
