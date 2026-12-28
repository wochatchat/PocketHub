# PocketHub

<p align="center">
  <a href="README_zh.md"><img src="https://img.shields.io/badge/%E4%B8%AD%E6%96%87%E7%89%88%E6%9C%AC-README_zh.md-blue" alt="Chinese Version"></a>
</p>

A well-crafted open-source GitHub client for Android, built with Kotlin + Jetpack Compose + Material 3.

> Status: **Work in progress** (V1 — core client).

**[中文文档](README_zh.md)** · **[GitHub Releases](https://github.com/wochatchat/PocketHub/releases)**

---

## Screenshots

<table>
  <tr>
    <td><img src="screenshots/discover.jpg" width="270" alt="Discover — trending repositories"/></td>
    <td><img src="screenshots/repos.jpg" width="270" alt="Repositories — starred management"/></td>
    <td><img src="screenshots/notifications.jpg" width="270" alt="Notifications"/></td>
  </tr>
  <tr>
    <td><img src="screenshots/code-files.jpg" width="270" alt="Browse project files and docs"/></td>
    <td><img src="screenshots/actions-run.jpg" width="270" alt="Actions build monitoring"/></td>
    <td><img src="screenshots/commit-diff.jpg" width="270" alt="Commit & PR diff view"/></td>
  </tr>
</table>

---

## Features

### Authentication
- Personal Access Token (PAT)
- OAuth App (built-in default client + custom client override)

### Navigation (4 Tabs)
1. **Explore** — Trending repos/developers, followed activity
2. **Repositories** — Your repos + Starred, with filters and sorting
3. **Notifications** — Grouped by repository, unread/read
4. **Profile** — Multi-account, drafts, settings

Global search is available from the top bar.

### Repository Detail
Tabs: Overview (README) · Code (file tree) · Issues · PRs · Commits · Releases · Actions
*(Wiki / Projects are not yet available — planned for V2.)*

### README Translation
- One tap translates a repository README to 简体中文 or English (auto-translate on open is optional, set in Settings)
- Code blocks, tables, links and inline code are frozen as opaque tokens before translation and restored byte-for-byte afterwards, so the Markdown layout survives
- Powered by free public translation endpoints — no account, no user API key
- Multi-provider fallback chain: Microsoft Edge → Google → Google2 → Lingva (2 mirrors) → MyMemory. Whichever answers first wins; a throttled or failing endpoint silently moves on to the next, so the user never sees a provider error unless *all* of them fail

### Theming
- **Dark (Linear-inspired)** — default, compact, calm accent
- **Light (GitHub Primer-inspired)** — airy, warm cards

### Offline
- Room local cache on the main read paths (repos, issues, releases, trending, feed)
- Cache-first display with per-entry TTL
- Background system alerts for new unread notifications (WorkManager, deduplicated)

### Self-Update
- On launch and in Settings, the app polls the project's GitHub Releases
- A newer stable release triggers an in-app dialog (download / ignore this version / remind later)
- Ignored versions won't prompt again until a newer one ships
- Pre-releases are never surfaced automatically

### Multi-account
- Sign in with multiple GitHub accounts simultaneously
- Quick switch between accounts

## Tech Stack
- Kotlin + Coroutines + Flow
- Jetpack Compose + Material 3
- AndroidX (Lifecycle, ViewModel, Navigation Compose)
- Room (local persistence)
- Hilt (DI)
- OkHttp + Retrofit (GitHub REST API v3)
- Coil (image loading)
- DataStore (preferences / settings)

## Data sources

PocketHub aggregates publicly available data from the internet. Explore feeds are provided by third-party services, each owned by their respective maintainers:

- **[Komi Store](https://github.com/komi-store/komi-store)** — trending charts and daily discover feed (github-store.org). PocketHub's Explore page would not exist without it; if you like what you see here, go try the app and give the project a star. Thank you.
- **[Trendshift](https://trendshift.io)** — repository momentum, GitHub Trending history and social mentions.
- GitHub, Hacker News, npm, Lobsters, Reddit — via their public APIs.

PocketHub is not affiliated with any of these services and does not own the data. If a source goes down or changes its API, the corresponding feed may stop working.

## License

**MIT + No Claude (MITNC-1.0)** — see [LICENSE](LICENSE) and [the-shop/mitnc](https://github.com/the-shop/mitnc).

MIT-style permission to use, copy, modify, merge, publish, distribute, sublicense and sell — for everyone **except Anthropic, PBC and its affiliates**, which are granted no rights under this license.

The license covers PocketHub's own code only; third-party libraries and data sources keep their own licenses.

## A note on AI

PocketHub is independent and has no affiliation with Anthropic or Claude. The project does not use, depend on, or endorse Anthropic's products or services — and, per the license above, does not grant Anthropic any right to the code.

## Acknowledgements
- [@Wxjxpp](https://github.com/Wxjxpp) contributed the core code and design ideas for several features, ported from [PR #32](https://github.com/wochatchat/PocketHub/pull/32):
  - Configurable **DNS over HTTPS** with a built-in provider picker (see [commit 00976c7](https://github.com/wochatchat/PocketHub/commit/00976c7))
  - Preset **download accelerator mirrors** with a real-throughput speed test (see [commit f54348e](https://github.com/wochatchat/PocketHub/commit/f54348e))
  - The **self-hosted OAuth exchange backend** protocol (`/config` + `/oauth/exchange`) and the app's backend client (see [commit f8fbb47](https://github.com/wochatchat/PocketHub/commit/f8fbb47))
  - The **OAuth `state` CSRF check**, plus two login-flow fixes: callback delivery via `onNewIntent` ([2a878e3](https://github.com/wochatchat/PocketHub/commit/2a878e3)) and a shared `LoginViewModel` between the activity and the login screen ([dd8c6cf](https://github.com/wochatchat/PocketHub/commit/dd8c6cf))

## Contributing
- Found a bug or have an idea? Open an [issue](https://github.com/wochatchat/PocketHub/issues/new/choose) — templates are built-in.
- Want to contribute code? Fork → branch → PR.
- See [CONTRIBUTING.md](CONTRIBUTING.md) for details.

---

## ☕ Support / 打赏支持

If PocketHub helps you, consider buying me a cup of coffee!

<p align="center">
  <img src="https://raw.githubusercontent.com/wochatchat/PocketHub/main/.github/donate.png" alt="Buy me a coffee QR" width="240" />
</p>

<p align="center">
  <strong>Thanks for your support!</strong> 💖
</p>

<p align="center">
  <a href="README.md">English</a> · <a href="README_zh.md">中文</a>
</p>
