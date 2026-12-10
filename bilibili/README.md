# 哔哩哔哩仅音频源

适用于「我的听书」（`com.github.eprendre.tingshu`），从
[smdbhlll/-](https://github.com/smdbhlll/-) 迁移的现有编译包。

## 订阅

App 内进入「源管理 → 添加」，填入：

```text
https://smdbhlll.github.io/tingshu-sources/bilibili/external_sources.json
```

已有旧仓库订阅的可以继续使用，无需重复添加：

```text
https://raw.githubusercontent.com/smdbhlll/-/refs/heads/main/external_sources.json
```

旧订阅仍使用 `sources_by_bili` 入口，下载地址已指向本目录。

## 版本与文件

- 订阅版本：`20261210`（迁移版）。
- 源包入口：`sources_by_bili`。
- 源包来自旧仓库 `20261123` 版本，本次未修改二进制内容。
- 原更新说明：当前集播放后由书源后台预取下一集，默认 1 集，可设 0 / 1 / 2；保留 512MB LRU。
- `sources_by_bili.jar` 与 `sources_by_bili.dex` 内容完全相同，`.dex` 是为分发兼容保留的副本。
- `SHA256SUMS` 用于核对文件内容。

旧仓库没有这套源的 Kotlin 源码，因此本次只迁移已有编译产物，未重新编译。
本次验证范围为 DEX 格式、迁移前后 SHA256 一致及订阅下载链路，未重新进行 App 内播放实测。
