# PocketHub · Spectrum 设计系统

> 版本：Spectrum Prism（`design/v3-spectrum`）
> 技术栈：Jetpack Compose · Material 3 · Kotlin

## 1. 设计理念

**深夜天文台里的棱镜**：深靛蓝画布上漂浮着极光，卡片是带高光的玻璃石板，
交互有物理弹性。默认主题 `PrismDark` / `PrismLight` 是全新视觉基线；
旧的 6 套主题继续保留，可随时切换，所有组件都从 `MaterialTheme` 与
`StyleTokens` 取色，不写死颜色。

## 2. 色彩令牌

| 角色 | PrismDark | PrismLight |
|---|---|---|
| background | `#0A0C18` | `#F8F7FF` |
| surface | `#101327` | `#FFFFFF` |
| surfaceVariant | `#1A1E3A` | `#EFEDFB` |
| primary | `#8B7BFF` | `#5B4BE0` |
| secondary | `#22D3EE` | `#0097B2` |
| tertiary | `#FF5FA8` | `#D93C82` |

每套风格在 `StyleTokens` 里提供三色光谱：`accentA / accentB / accentC`。
极光背景、渐变按钮、分段控件、Tab 指示条、卡片高光都从这三色派生。

## 3. 形状与材质

- **圆角**：`Prism` 使用 10 / 14 / 18 / 24 / 30dp 的圆角阶梯，胶囊按钮全圆。
- **卡片**：`PhCard` = 双色阴影（ambient/spot 取光谱色）+ 白色顶部高光描边 +
  左上角光谱渐变薄雾 + 按压缩放 0.965。暗色主题下阴影透明度自动降低。
- **玻璃**：底栏和登录卡片使用高透明度表面 + 渐变白描边，模拟受光边缘。
- **渐变**：hero 渐变（三色线性）、流光扫过（骨架屏/刷新）、状态渐变（进度条）。

## 4. 字体

`spectrumTypography()`：粗重的标题字重（Black / ExtraBold），更紧的字距，
更大的显示字号，正文保持 15sp 与舒适行高。代码/等宽区域仍使用 Monospace。

## 5. 动效

### 曲线（`ui/theme/PhMotion.kt`）

| 令牌 | 贝塞尔 | 用途 |
|---|---|---|
| `PhEasing.Emphasized` | `(0.16, 0.84, 0.24, 1)` | 入场：快出、长减速 |
| `PhEasing.Exit` | `(0.4, 0, 0.6, 1)` | 退场：轻加速 |
| `PhEasing.Overshoot` | `(0.34, 1.56, 0.64, 1)` | 回弹/庆祝 |
| `PhEasing.Glide` | `(0.65, 0, 0.35, 1)` | 循环漂移（骨架/极光） |
| `PhEasing.Springy` | `(0.22, 1.2, 0.36, 1)` | 胶囊滑块 |

### 交互

- **按压**：`PhCard`、`SpectrumButton`、`SpectrumChip`、`SpectrumFab`、
  `QuickTile` 都使用 spring 缩放 + 触感反馈。
- **分段控件**：`SpectrumSegmented` 的渐变滑块用 `Animatable` 在
  `graphicsLayer.translationX` 上滑动，只触发重绘不重组。
- **页面转场**：`NavHost` 入场 = fade + 侧滑 1/3 + 0.94→1 缩放，
  退场 = fade + 0.97 缩放，全部走 `PhEasing`。
- **列表入场**：`StaggeredAppear` 45ms 级联、上浮 42px、0.94→1 缩放。
- **星标**：`CelebrationBurst` 12 颗彩色纸屑，720ms，仅点亮瞬间触发。
- **换肤**：`InkReveal` 以右上角为圆心的墨滴扩散 + 白色波前。
- **下拉刷新**：`RefreshContainer` 顶部绘制旋转光谱光环。
- **数字**：`AnimatedCount` 0→目标值的减速计数。
- **系统减弱动效**：`LocalReduceMotion` 读取 `TRANSITION_ANIMATION_SCALE`，
  动画时长统一收敛到 90–120ms 或直接禁用循环动效。

## 6. 组件清单（`ui/components/Spectrum.kt`）

`SpectrumBackdrop` · `SpectrumScaffold` · `SpectrumTopBar` · `SpectrumSegmented` ·
`SpectrumChip` · `SpectrumButton` · `SpectrumFab` · `SpectrumProgress` ·
`SpectrumMark` · `PulseDot` · `AnimatedCount` · `QuickTile` · `CelebrationBurst`

## 7. 页面改造

- **主页**：极光背景 + 超大渐变标题 + 玻璃圆形操作按钮 + 悬浮玻璃底栏（渐变胶囊选中态）。
- **探索**：语言色脊柱卡片、渐变排名徽章、渐变热度胶囊、圆角话题标签。
- **仓库 / 搜索 / 通知 / 用户详情**：渐变分段胶囊、圆角玻璃搜索框、渐变图标磁贴。
- **个人页**：光谱头像环、渐变统计卡、Bento 快捷磁贴、计数动画。
- **仓库详情**：英雄统计卡（渐变星标按钮 + 光谱头像环）、渐变 Tab 指示条、渐变 FAB。
- **登录页**：极光 + 渐变 Logo 磁贴 + 玻璃表单卡 + 渐变主按钮。
- **下载 / 离线 / 数据源**：统一立体卡片与渐变进度条。

## 8. 性能红线

- 动画只改 `graphicsLayer` 属性（scale/alpha/translation），不逐帧改布局。
- 列表卡片不使用 blur；阴影用 `Modifier.shadow` 单层实现。
- 极光背景只在 `Canvas` 里绘制，动画值在 draw 阶段读取。
- 粒子 ≤ 12 颗、≤ 720ms；`reduceMotion` 下全部降级。
