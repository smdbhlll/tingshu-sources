# 原B站编译包与合并输入

B站源现已合入根目录统一源包。日常使用请只添加这一条主订阅：

```text
https://smdbhlll.github.io/tingshu-sources/external_sources.json
```

统一包同时提供B站仅音频、听友听书、书音FM 和 Audnext。此前单独添加过B站订阅的，切换后移除旧独立订阅，避免重复。

本目录保留从 `smdbhlll/-` 迁入的原始 `20261123` 编译产物，供构建合并包使用。
源入口 `sources_by_bili` 与原始源 ID 保留；源包已有预取下一集（默认1集，可设0/1/2）与512MB LRU实现。
`jar` 和 `dex` 副本内容相同，SHA256 为：

```text
22b2e8a030e22f40977c03f5ff90c465b10c4c0beb471592cf1e7c4fcd34a63d
```

旧仓库没有相应 Kotlin 源码。本次直接合并既有DEX，未改写B站实现。
本目录的 `external_sources.json` 以及旧仓库根订阅仍是独立B站包的兼容入口，保留供旧客户端使用，
不会自动替换成不同入口包名。四源合并包统一使用上方根订阅。

本次仅检查B站二进制完整性及合并包的入口加载；未重新进行 App 内B站播放实测。
