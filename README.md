# Capy Reader · 定制版

<img src="./site/capy.png" width="100px">

_一个轻量的 RSS 阅读器，支持 Feedbin、FreshRSS、Miniflux 和本地订阅。_

[![APK](https://github.com/Sandman126/capyreader/actions/workflows/fork-apk.yml/badge.svg?branch=fork%2Fcustom)](https://github.com/Sandman126/capyreader/actions/workflows/fork-apk.yml)

这是 [jocmp/capyreader](https://github.com/jocmp/capyreader) 的个人定制分支（fork）。上游的全部功能都在，另外加了
**电子墨水翻页按键**、**AI 翻译** 和 **Obsidian 导出** 三块能力。适用于 Android 11 及以上。

---

## 分支说明

| 分支 | 用途 |
| --- | --- |
| `main` | 上游镜像，和 `jocmp/capyreader` 的 `main` 保持完全一致，不含任何修改 |
| `fork/custom` | 定制分支，所有改动都在这里；推送到该分支会自动触发 CI 打包 |

本 README 描述的是 `fork/custom` 的内容。

---

## 定制功能

### 一、电子墨水：文章列表翻页按键

> 设置 → 显示 → 电子墨水 → **文章列表翻页按键**（默认关闭）

开关打开后，在订阅源的文章列表里也可以用实体按键翻页：

- 音量键、外接翻页器（Page Up / Down）、方向键都能用
- 一次一屏（约 96% 可视高度），不含动画，适合墨水屏
- 双栏模式下打开文章时，按键自动交还给阅读页，不会两边抢事件
- 与阅读页原有的翻页按键共用同一套按键处理，不需要重复配置

### 二、AI 翻译

> 设置 → 翻译 → **AI 翻译**

- **开关**：打开后文章列表和阅读页右上角会出现翻译按钮
- **接口地址**：任何 OpenAI 兼容的 `chat/completions` 接口，填 `https://…/v1` 或直接贴完整的 `…/v1/chat/completions` 都可以
- **API 密钥**：以 `Authorization: Bearer` 发送，只存在本机
- **模型**：点「刷新模型」从接口的 `/models` 读取列表后选择
- **提示词**：每次请求都会作为 system 提示词发送，可改成任何目标语言或语气
- 右上角的翻译按钮用**反色方块**表示状态（实心 = 正在翻译），墨水屏上也能一眼分辨

翻译行为：

- **只翻译当前屏幕上出现的内容**，滚动到哪里翻到哪里，不会把整篇文章一次翻完
- **文章列表**：只翻译标题，并且直接显示译文（不显示原文标题）
- **阅读页**：标题下方显示标题译文，每个段落下方显示该段译文，原文与译文之间有细虚线分隔
- **中文文章不翻译**：标题或正文里出现任何汉字（且没有日文假名）就整篇跳过，按钮也不显示；中英混排的段落只跳过中文部分，英文照常翻译
- 「正在翻译内容…」与旋转图标在正文末尾，表示请求还在进行
- 快速滑动列表时会丢弃队列，只在**停下或慢速浏览**时翻译，避免一次刷出去几十个请求
- 请求失败后会进入 5 秒冷却再自动重试；译文缓存在内存中，重启应用后重新请求

### 三、选中文字的菜单

长按正文里的文字，弹出的菜单里现在有四件事：

**翻译 / 复制 / 搜索 / 全选**

这个菜单是应用自己画的，不再使用系统选区菜单——手机上那些「Google 翻译」「在 Edge 中搜索」之类的系统项不会再插到前面。

- 「翻译」先用有道词典查词（音标 / 释义 / 常用短语），查不到才用自定义 AI 接口，提示词是设置里单独的「选词翻译提示词」
- 结果窗口底部有「添加到 Obsidian」（见下一节）
- 「搜索」用系统浏览器搜索选中内容；翻译总开关关闭时，只显示复制 / 全选 / 搜索

### 四、Obsidian 导出

> 设置 → 翻译 → **Obsidian**

- **笔记库目录**：通过系统的文件夹选择器选一次你的 Vault 目录（读写权限会被持久化）
- **笔记路径**：相对于笔记库目录，默认 `Capy 翻译/{{date}}.md`，子目录会自动创建
- **Obsidian 提示词**：让模型把「原文 + 译文」整理成笔记正文（摘要 + 要点），结果填进模板的 `{{note}}`
- **笔记模板**：默认模板与 Gloss 完全一致——frontmatter（title / description / source / clipped / tags）、`## {{source}}`、`> {{translation}}`，最后是整段有道词条

模板可用占位符（与 Gloss 同名同义）：

| 占位符 | 含义 |
| --- | --- |
| `{{title}}` | 选中的词或短语（超过 120 字截断） |
| `{{source}}` | 选中的原文 |
| `{{translation}}` | 译文 |
| `{{dict}}` | 有道词条全文：音标、释义、词形变化、同近义词、常用短语、网络释义、双语 / 权威 / 媒体例句，缺哪段就跳过哪段 |
| `{{desc}}` | 一行摘要（音标 + 全部释义），已带双引号，可直接写进 frontmatter |
| `{{phonetic}}` | 只有音标行，如 `英 [həˈləʊ] 美 [həˈloʊ]`；中文词是 `拼音 nǐ hǎo` |
| `{{senses}}` | 释义，每行以 `- ` 开头 |
| `{{phrases}}` | 常用短语，每行以 `- ` 开头 |
| `{{url}}` | 这个词在有道的结果页，如 `https://www.youdao.com/result?word=hello&lang=en` |
| `{{youdao}}` | `{{url}}` 的别名 |
| `{{pageUrl}}` / `{{pageTitle}}` / `{{host}}` | 划词所在页面的地址、标题、域名 |
| `{{date}}` / `{{time}}` / `{{datetime}}` | `2026-12-03` / `11:30` / `2026-12-03 11:30` |
| `{{lang}}` | 源语言，`en` 或 `zh` |
| `{{slug}}` | 标题转成的安全文件名片段 |
| `{{note}}` | 模型按「Obsidian 提示词」生成的正文（模板里不写这个占位符就不会调用模型） |

未配置目录时点「添加到 Obsidian」只会提示去设置里选目录；提示词留空或模型调用失败时，笔记正文回退成译文本身，不会写出空笔记。重复添加同一条内容会被识别并跳过。

---

## 下载与安装

- CI 产物（每次推送到 `fork/custom` 自动构建）：[Actions → fork-apk](https://github.com/Sandman126/capyreader/actions/workflows/fork-apk.yml)
  - `capyreader-free-nightly-apk`：包名 `com.capyreader.app.nightly`，体积小（R8 混淆），日常试用装这个
  - `capyreader-free-debug-apk`：包名 `com.capyreader.app.debug`，可与 nightly 共存，方便对比

两个包都用仓库内的 `debug.keystore` 签名，因此**可以直接覆盖安装**之前的定制版本；但和 Google Play / F-Droid 的官方版签名不同，不能互相覆盖。上游的 Google Play 版不受影响，照常使用。

---

## 自己构建

环境：JDK 21、Android SDK（`compileSdk = 37`，`minSdk = 30`）。

```bash
# 调试包
./gradlew :app:assembleFreeDebug

# nightly 包（R8 混淆）
./gradlew :app:assembleFreeNightly

# 单元测试（Android 模块用 testFreeDebugUnitTest 变体任务）
./gradlew :app:testFreeDebugUnitTest :capy:test
```

产物在 `app/build/outputs/apk/free/{debug,nightly}/`。

两点注意：

1. 仓库里的 `gradle/gradle-daemon-jvm.properties` 会要求一个 JetBrains Runtime 21，离线或被代理拦截的环境会卡在工具链下载；本机构建时可临时移走该文件，构建完再放回（不要提交这次移动）。
2. 本仓库没有 `release.keystore` / `secrets.properties`，因此 nightly 类型会自动回退到 `debug.keystore` 签名，这正是 CI 的做法。

---

## 和上游同步

`main` 始终是上游镜像，`fork/custom` 只做定制：

```bash
git fetch upstream main
git checkout main
git merge --ff-only upstream/main        # 纯上游更新，不保留本地改动
git push origin main

git checkout fork/custom
git rebase main                          # 或 merge，视冲突情况而定
git push --no-verify origin fork/custom  # 推送即触发 CI 打包
```

首次需要添加远端：`git remote add upstream https://github.com/jocmp/capyreader.git`。

---

## 已知限制

- 翻译接口必须是 OpenAI 兼容格式（`/v1/chat/completions` + `/v1/models`）；只支持纯文本请求，不走流式返回
- 译文与笔记正文都在内存中缓存，应用重启后需要重新请求
- 「中文文章不跳过」是按汉字判定的启发式规则：整篇纯中文会被跳过，中日混排且带假名的内容会被当作日文处理
- 长按选词是自己实现的（按字符边界取词，中文按整段取），不依赖系统选区，所以图片和视频卡片的文字不会响应

---

## 致谢与许可

上游项目：[jocmp/capyreader](https://github.com/jocmp/capyreader)，作者 [jocmp](https://github.com/jocmp)，
翻译由 [Weblate](https://hosted.weblate.org/projects/capy-reader) 上的志愿者维护。

本仓库遵循上游的 [GNU General Public License v3.0](./LICENSE)。定制部分的问题请提到本 fork 的 Issues，不要打扰上游。
