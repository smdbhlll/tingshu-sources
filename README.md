# 我的听书 · 个人书源仓库

适用于「我的听书」（`com.github.eprendre.tingshu`）。集中维护哔哩哔哩仅音频源、听友听书及书音FM。

## 订阅

App 内进入「源管理 → 添加」。每个源包添加一次；一个订阅对应一个 jar，以下两组可以同时使用。

| 源包 | 包含的源 | 订阅地址 | 当前版本 |
|---|---|---|---|
| 哔哩哔哩 | B站仅音频 | <https://smdbhlll.github.io/tingshu-sources/bilibili/external_sources.json> | 20261210（迁移版） |
| 听友 / 书音 | 听友听书、书音FM | <https://smdbhlll.github.io/tingshu-sources/tingyou/external_sources.json> | 20261210 |

## 目录

| 路径 | 内容 |
|---|---|
| [bilibili/](bilibili/) | 原 `smdbhlll/-` 仓库的B站源，含独立订阅、jar/dex、SHA256 与说明 |
| [tingyou/](tingyou/) | 已修复 HTTP 500 的听友源及书音FM，含独立订阅、jar、SHA256 与说明 |
| [src/](src/) | 听友 / 书音的 Kotlin 源码 |
| [tools/](tools/) | 编译、精简联网检查和操作记录工具 |
| `external_sources.json`、`sources_by_m1ngzer.jar` | 先前已发布的听友 / 书音根目录兼容入口 |

## 已有订阅

以下旧地址继续可用，不必重复添加同一个包：

- B站旧地址：<https://raw.githubusercontent.com/smdbhlll/-/refs/heads/main/external_sources.json>，下载已指向本仓库的 `bilibili/`。
- 听友 / 书音旧地址：<https://smdbhlll.github.io/tingshu-sources/external_sources.json>，与 `tingyou/` 使用相同入口和版本，下载已指向 `tingyou/`。

原源 ID 和入口包名保留，已有收藏仍使用相同源。旧仓库的 jar/dex 也保留供旧链接引用。

## 本次整理与验证

- B站：从旧仓库迁入 `20261123` 编译包，保持预取与 512MB LRU 功能；仅将订阅版本更新为 `20261210`。jar/dex 的字节和 SHA256 均与迁移前相同，已检查 DEX 格式；本次未重新测试 App 内播放。
- 听友：修复旧域名 `www.tingyou.fm` 的 301 跳转将 POST 改为 GET、导致 HTTP 500 的问题，直接请求 `tingyoufm.com`。此前实际 Kotlin/Fuel 已通过分类、搜索、旧收藏详情、2785 集目录及首集 `206 audio/mp4` 检查；本次只调整发布路径，源包内容不变。尚未进行 Android App 内播放实测。
- 书音FM：保留在原合包中；本次环境出现 TLS 证书错误，未列入通过验证的范围。

迁移后的订阅和源包另行检查线上 HTTP 状态与 SHA256。

## 维护

听友 / 书音的编译命令在仓库根目录执行，使用 JDK 17+：

```bash
python3 tools/operations.py run '编译源包' -- python3 tools/build.py
# 可选：执行实际 Kotlin/Fuel 的精简联网检查
python3 tools/operations.py run '编译并检查听友源' -- python3 tools/build.py --smoke
```

修改源后，递增 `tingyou/external_sources.json` 的数字版本；构建会同步发布包、SHA256 和根目录兼容入口。
B站源在旧仓库中只有编译包，没有 Kotlin 源码，后续修改功能需要先补齐对应源码。

听友 / 书音基于 [m1ngzer/tingshu-sources](https://github.com/m1ngzer/tingshu-sources)；
B站编译包来自 [smdbhlll/-](https://github.com/smdbhlll/-)。
接口与构建方式参考 [eprendre/tingshu](https://github.com/eprendre/tingshu)。
