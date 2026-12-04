# README / Markdown 语料调查

本轮 README 分支重做前，对 GitHub 高星开源项目做了可重复的语料调查。调查脚本位于工作区，不把第三方 README 原文提交到仓库；仓库内只保存统计结论，便于以后复查解析器覆盖范围。

## 样本

- GitHub Search 候选：6533 个非 fork、未归档仓库
- 实际抽取：按星标区间取最高星的 2000 个仓库
- 成功读取 README：1936 份；64 个仓库没有可访问的 README 或请求失败
- 总体规模：约 5400 万字符、85 万行
- README 字符数中位数：10811；90 分位：56488；最大：1784643
- 复杂度门槛参考：1513 份 README 超过 5000 字符，874 份同时使用至少 3 类结构特征

## 结构覆盖

| 结构 | 含该结构的 README | 占成功样本 | 处理策略 |
|---|---:|---:|---|
| HTML 混排标签 | 1614 | 83.4% | HTML 清理、图片/链接/强调/布局转换，围栏代码保护 |
| 围栏代码 | 1267 | 65.4% | 反引号/波浪线、不同围栏长度、语言标识、未闭合截断 |
| 图片 | 1287 | 66.5% | 相对路径、`<picture>`、尺寸提示、徽章墙、HTML 表格图片 |
| 管道表格 | 745 | 38.5% | 对齐、转义管道、代码/链接括号内管道、超长表格折叠 |
| HTML 表格 | 277 | 14.3% | `<th>/<td>`、无表头图片网格、对齐、`colspan` |
| `<details>` | 335 | 17.3% | summary 保留为可读段落，正文继续按 Markdown 解析 |
| GFM Alert | 291 | 15.0% | NOTE/TIP/IMPORTANT/WARNING/CAUTION |
| 引用式链接 | 248 | 12.8% | 普通、空标签、图片引用、围栏代码隔离 |
| Emoji shortcode | 480 | 24.8% | 白名单转换，未知 shortcode 保留 |
| 任务列表 | 58 | 3.0% | checked / unchecked 与嵌套缩进 |
| Mermaid 等图表围栏 | 32 | 1.7% | 保留代码块和语言标识，交由代码展示 |

## 代表性压力样本

- `punkpeye/awesome-mcp-servers`：约 1.78M 字符，5.5K 行
- `Evolink-AI/awesome-gpt-image-2-API-Prompts`：约 1.11M 字符，含 75 个 HTML 表格
- `free-nodes/clashfree`：约 1.03M 字符，23K 行
- `tc39/proposals`：引用式链接定义 321 个
- `bregman-arie/devops-exercises`：`<details>` 444 个
- `jwasham/coding-interview-university`：任务项 463 个
- `mermaid-js/mermaid`：图表围栏 10 个

这些样本说明 README 解析不能只针对“标题、段落、代码、图片”四种基础形态。高频真实文档把 HTML 布局、Markdown、链接和代码互相嵌套，并且常常超过数十万字符。

## 实现决策

- `cleanMarkdown` 先移除 YAML front matter，再用占位符保护 Markdown 围栏和 HTML `<pre><code>` 生成的围栏；清理 HTML 时不会改写代码样例。
- 块解析预编译热路径正则，并支持缩进代码、嵌套引用块、保留有序列表起始编号、HTML 表格 `colspan` 和无表头网格。
- 表格行使用状态扫描而不是 `split("|")`，代码 span、链接括号和 `\\|` 不会生成错误列。
- 超长文档仍保留首段内容，但如果截断点位于围栏内部，会先补齐同长度关闭围栏，再显示截断提示。
- 单元测试直接覆盖语料中最常见的 HTML/代码/表格/引用/超长组合，后续新增真实失败样本应先加入测试再改解析器。
