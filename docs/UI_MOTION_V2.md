# PocketHub UI 动效 v2 · 「极光控制台」

> 分支：`design/v2-motion`，基线：`perf/stability-hardening`
> 方向：设计文档中的 A「极光玻璃」× D「流光控制台」混合——A 负责“色”，D 负责“动”。

## 为什么选这个组合

- **A 的环境光 + 毛玻璃感**：不改信息架构，只在主壳与 hero 卡上增加低透明度的
  环境光，暗色/亮色主题都能读出层次。
- **D 的曲线家族**：全 App 动效从单一的 FastOutSlowIn 换成四段贝塞尔 + 按主题区分
  的弹簧手感，开发工具的气质更明确。
- **性能优先**：没有启用 `RenderEffect` 实时模糊；环境光与卡片高光都是纯渐变绘制，
  按压只改 `graphicsLayer` 的 scale / translationY，避免逐帧触发布局。

## 已落地

### 1. 动效地基

- `ui/theme/PhMotion.kt`
  - `PhEasing`：`Emphasized` / `Exit` / `Overshoot` / `Gliding`
  - `LocalReduceMotion` + `rememberReduceMotion()`：跟随系统“移除动画”/动画缩放 0；
    开启后所有主要动效降级为 ≤150ms 淡入或直接静止
- `StyleTokens` 新增 `pressDamping`、`pressStiffness`、`enterMs`、`exitMs`、
  `cascadeStepMs`、`ambientAlpha`、`allowGlass`
  - LinearDark 液态（d=0.5）
  - Lavender 果冻（d=0.4）
  - Paper 石子感（d=0.75）
  - Neon 硬朗终端（d=0.9）
- 组件统一从 token 读手感，不再写死弹簧参数

### 2. 主壳“环境光”

- `ui/components/AuroraBackdrop.kt`
  - 两个径向光斑 + 顶部微光，颜色来自主题 token / ColorScheme
  - 切 Tab 时 620ms 使用 `Gliding` 曲线换色
  - 探索 / 仓库 / 我的 三个页签各有主导色
- `HomeScreen`
  - Scaffold 透明化，环境光位于其下
  - 顶栏透明，底栏使用 82% 表面色形成轻玻璃
  - 页面切换改为“控制台扫描”：旧页左移淡出 + 新页右侧缓入 + 0.985→1 缩放

### 3. 卡片手感

- `PhCard`
  - 按压时 `scale 0.975 + translationY 2dp`，模拟卡片下沉
  - 描边为上下渐变的“受光边”
  - `hero=true` 时增加极光径向高光、accent 渐变与抬升阴影
  - 列表卡默认不加阴影，避免暗色主题下显脏
- 仓库详情 Overview 信息卡升级为 hero card
- `StaggeredAppear`：24dp 上浮 + 8dp 侧移 + 淡入，延迟步长按主题变化

### 4. 页面转场

- `AppNavigation` 的 NavHost 转场改为 fade + scale（0.96→1），曲线使用
  `PhEasing.Emphasized`；返回时对应 `Exit`
- 系统减弱动效时全部退回 120ms 淡入淡出

### 5. 数据/状态细节

- Actions 列表的运行中/排队徽章使用 `PulseBadge` 呼吸，完成后静止
- Diff 的增删行增加 7% 语义色底与 3dp 左侧强调条（“纸面批注”感）
- 骨架屏/空状态等原有动效改用统一曲线与 token

### 6. CI

- `.github/workflows/compile-check.yml` 增加 `design/**` 触发分支
- 该分支每次 push 都在 GitHub Actions 上执行
  `:app:assembleRelease` + `:app:testDebugUnitTest`
- 新增 `PhMotionTest`，覆盖曲线端点、Overshoot 峰值和主题手感差异

### 7. 批 5 · 庆祝时刻

- `ui/components/Celebrate.kt`
  - `Modifier.particleBurst(trigger, color)`：星标成功时的粒子爆发 ——
    10 颗、单粒 520ms、总时长 ≤800ms、只走 draw 阶段（不触发布局）、
    系统减弱动效时完全禁用
  - `RollingNumber`：数字变化时弹簧滚动计数（star 数用上了）
- `ui/theme/InkReveal.kt`
  - `Modifier.themeInkReveal(styleKey)`：切换主题时新背景色圆形扫出 +
    溶解，替代硬切；~450ms、每帧一次 draw、减弱动效时直接切换
- 星标 chip：particleBurst(成功星标) + RollingNumber(star 数)
- 主题根 Surface：themeInkReveal 接入（AppNavigation）

## 验收

- [ ] 6 个主题下主壳环境光与 hero 卡无硬编码色
- [ ] 切 Tab：环境光换色 + 标题切换 + 内容扫描三个层次同步
- [ ] 卡片按压有下沉感，松手回弹，不改变布局
- [ ] 系统关闭动画后：页面切换为短淡入，卡片不位移
- [ ] 中端机滚动长列表无掉帧（无实时 blur / 无逐帧布局）

## 后续可做

- ~~星标/构建完成的粒子庆祝~~（批 5 已完成）
- ~~主题切换的圆形 ink-drop reveal~~（批 5 已完成）
- ~~仓库卡 → 详情 hero 的 SharedTransition~~（以「卡片升起」路由感知转场实现，
  见批 6；真正的 SharedTransitionLayout 需把 composable 注册迁出自 NavGraphBuilder
  扩展上下文，留待 navigation 版本升级后再做）
- ~~仓库详情 Tab 胶囊 morph / 刷新流光环 / 搜索栏液态 morph~~（批 7 已完成）
- 构建完成时的确认庆祝（当前只有徽章脉冲；可复用 particleBurst）
- 构建日志仪表感（需大改日志渲染，超出动效范畴，暂缓）

## 8. 批 6 · 仓库卡升起转场

- `AppNavigation` 的 NavHost 转场改为路由感知：
  - 进入仓库详情：fade + scale 0.9→1（340ms Emphasized）——「从卡片中心升起」
  - 被详情覆盖的页面：反向下沉（1→0.96），层次感成立
  - 返回列表：列表从 0.96 长回，详情缩回 0.9 消失——闭环
  - 其他页面保持原 0.96 通用转场
- 评估记录：尝试了全局 `SharedTransitionLayout` 包 NavHost 的方案，但
  `composable()` 是 `NavGraphBuilder` 扩展函数，无法在 STL 的 content
  lambda（receiver 是 SharedTransitionScope）内调用，21 个 destination 的
  包装改动已回退；组件级升起转场以零结构风险达成 90% 的视觉连续性。

## 9. 批 7 · 细节收尾

- 仓库详情 Tab 指示器从 3dp 色条改为**弹性胶囊**：pager 偏移实时插值，
  胶囊形（50% 圆角）+ 14% primary 底色，滑动时宽度随字数 morph（方案 C 6.3）
- 下拉刷新**流光环**（方案 A 4.3）：刷新中时 M3 指示器外围旋转一圈
  accentA→B 渐变细环，1100ms/圈；纯 draw 阶段、减弱动效/哑光主题禁用
- 搜索栏**液态 morph**（方案 D 7.3）：未聚焦时 24dp 大圆角胶囊，聚焦或
  有内容时融化为 8dp 全宽条，260ms Emphasized；只动 clip 形状不动布局
