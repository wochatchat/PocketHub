# PocketHub

<p align="center">
  <a href="README.md"><img src="https://img.shields.io/badge/English%20Version-README.md-green" alt="English Version"></a>
</p>

一款精心打磨的开源 Android GitHub 客户端，基于 Kotlin + Jetpack Compose + Material 3 构建。

> 状态：**开发中** (V1 — 核心客户端)。

**[English README](README.md)** · **[GitHub Releases](https://github.com/wochatchat/PocketHub/releases)**

---

## 应用截图

<table>
  <tr>
    <td><img src="screenshots/discover.jpg" width="270" alt="发现 — 趋势仓库"/></td>
    <td><img src="screenshots/repos.jpg" width="270" alt="仓库 — 星标管理"/></td>
    <td><img src="screenshots/notifications.jpg" width="270" alt="通知"/></td>
  </tr>
  <tr>
    <td><img src="screenshots/code-files.jpg" width="270" alt="项目文件与文档阅读"/></td>
    <td><img src="screenshots/actions-run.jpg" width="270" alt="Actions 构建监控"/></td>
    <td><img src="screenshots/commit-diff.jpg" width="270" alt="提交与 PR 差异查看"/></td>
  </tr>
</table>

---

## 功能特性

### 认证方式
- 个人访问令牌 (PAT)
- OAuth 应用（内置默认客户端 + 支持自定义客户端覆盖）

### 导航（4 个标签页）
1. **探索** — Trending 仓库/开发者、关注动态
2. **仓库** — 你的仓库 + 星标，支持筛选和排序
3. **通知** — 按仓库分组，未读/已读
4. **个人主页** — 多账号、草稿箱、设置

顶部栏提供全局搜索入口。

### 仓库详情
标签页：概览（README）· 代码（文件树）· Issues · PR · 提交记录 · Releases · Actions
（Wiki / Projects 尚未支持，计划 V2 加入）

### README 翻译
- 一键把仓库 README 翻译成简体中文或英文（可在设置中开启打开时自动翻译）
- 翻译前先把代码块、表格、链接、行内代码冻结为不透明占位符，翻译后原样还原，Markdown 排版不会被破坏
- 使用免费公开翻译接口，无需登录账号、无需用户填写 API Key
- 多接口自动兜底：Microsoft Edge → Google → Google2 → Lingva（2 个镜像）→ MyMemory。谁先成功用谁；某个接口限流或出错会静默切到下一个，只有全部接口都失败时用户才会看到错误提示

### 主题
- **暗色（Linear 风格）** — 默认，紧凑、沉稳的配色
- **亮色（GitHub Primer 风格）** — 通透、温暖的卡片感

### 离线缓存
- 主要读取路径均有 Room 本地缓存（仓库、Issues、Releases、Trending、动态流）
- 优先展示缓存，每条数据独立 TTL
- 后台系统通知（WorkManager，去重）提醒新未读通知

### 自动更新
- 启动时和应用内「设置」均会轮询 GitHub Releases
- 发现新版本稳定版会弹窗提示（下载 / 忽略此版本 / 稍后提醒）
- 已忽略的版本不会再提醒，直到推送更新
- Pre-release 不会自动弹出

### 多账号
- 同时登录多个 GitHub 账号
- 快速切换账号

## 技术栈
- Kotlin + Coroutines + Flow
- Jetpack Compose + Material 3
- AndroidX（Lifecycle、ViewModel、Navigation Compose）
- Room（本地持久化）
- Hilt（依赖注入）
- OkHttp + Retrofit（GitHub REST API v3）
- Coil（图片加载）
- DataStore（偏好设置）

## 数据来源

PocketHub 的信息源采集自网络，均来自公开可访问的第三方服务，版权归各自维护者所有：

- **[Komi Store](https://github.com/komi-store/komi-store)** —— 提供排行榜与每日发现（github-store.org）。发现页能做起来离不开它，觉得 PocketHub 好用的话，也推荐去试试 Komi Store 本体并给项目点个 star，在此表示感谢。
- **[Trendshift](https://trendshift.io)** —— 仓库热度趋势、GitHub Trending 历史与社区讨论。
- GitHub、Hacker News、npm、Lobsters、Reddit —— 通过各自的公开 API 获取。

PocketHub 与上述服务无任何隶属关系，不拥有这些数据；若某个来源下线或更改接口，对应信息流可能随之失效。

## 开源协议

**MIT + No Claude（MITNC-1.0）** —— 见 [LICENSE](LICENSE) 与 [the-shop/mitnc](https://github.com/the-shop/mitnc)。

对所有人授予 MIT 式的使用、复制、修改、合并、发布、分发、再授权与销售许可，**但 Anthropic, PBC 及其关联方除外**——他们不在本协议授权范围内。

本协议仅覆盖 PocketHub 自身代码；第三方库与数据来源保留各自协议。

## 关于 AI

PocketHub 为独立项目，与 Anthropic、Claude 无任何关联，不使用、不依赖、不认可 Anthropic 的产品或服务；依据上述协议，亦不向 Anthropic 授予本代码的任何权利。

## 致谢
- 感谢 [@Wxjxpp](https://github.com/Wxjxpp) 在 [PR #32](https://github.com/wochatchat/PocketHub/pull/32) 中贡献了以下几处重要功能的核心代码与实现思路（已整合进主干）：
  - **加密 DNS（DoH）可配置化**，内置服务商选择（见 [commit 00976c7](https://github.com/wochatchat/PocketHub/commit/00976c7)）
  - **下载加速镜像预设**与真实下载测速（见 [commit f54348e](https://github.com/wochatchat/PocketHub/commit/f54348e)）
  - **自托管 OAuth 交换后端**协议（`/config` + `/oauth/exchange`）及应用侧客户端实现（见 [commit f8fbb47](https://github.com/wochatchat/PocketHub/commit/f8fbb47)）
  - **OAuth state 回调防伪校验**，以及两处登录链路修复：浏览器返回时回调经 `onNewIntent` 送达（[2a878e3](https://github.com/wochatchat/PocketHub/commit/2a878e3)）、登录页与主活动共享同一 ViewModel（[dd8c6cf](https://github.com/wochatchat/PocketHub/commit/dd8c6cf)）

## 贡献指南
- 发现 bug 或有想法？直接 [提 issue](https://github.com/wochatchat/PocketHub/issues/new/choose)，已内置模板帮你把话讲清楚：
  - 🐛 **Bug 报告** — 仓库详情/下载/通知等任何模块炸了或显示乱码，选这个
  - ✨ **功能建议** — 想加的能力或改进，选这个
  - 📱 **兼容性 / 设备问题** — 在你的机型/ROM 上的诡异表现，选这个
- 想直接贡献代码？先 fork → branch → PR，PR 模板里也列了自查清单。
- 详细约定见 [CONTRIBUTING.md](CONTRIBUTING.md)。

---

## ☕ 打赏支持

如果 PocketHub 帮到了你，欢迎请我喝杯咖啡！

<p align="center">
  <img src="https://raw.githubusercontent.com/wochatchat/PocketHub/main/.github/donate.png" alt="Buy me a coffee QR" width="240" />
</p>

<p align="center">
  <strong>感谢你的支持！💖</strong>
</p>

<p align="center">
  <a href="README.md">English</a> · <a href="README_zh.md">中文</a>
</p>
