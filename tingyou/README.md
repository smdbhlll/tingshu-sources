# 原听友目录 · 统一包兼容入口

本目录与仓库根目录同步，提供包含 **哔哩哔哩仅音频、听友听书、书音FM、Audnext** 的合并源包。
推荐统一使用根订阅：

```text
https://smdbhlll.github.io/tingshu-sources/external_sources.json
```

之前使用 `tingyou/external_sources.json` 的用户可以继续更新，它与根订阅使用相同的
`sources_by_m1ngzer` 入口、版本和下载地址。两个地址任选一个，无需重复添加。
此前单独添加过B站包的，切换为统一订阅后移除旧B站独立订阅，避免重复显示。

[仓库首页](../README.md) 提供完整说明、验证范围和构建命令。

听友已更新默认域名至 `tingyouba.com`，并改为禁用自动重定向、保留 POST 请求体跟随域名 301/302/307/308 跳转与 canonical 入口兜底，避免域名再次迁移时 POST 变 GET 返回 HTTP 500。听友的分类、搜索、旧收藏、目录、首集音频请求及迁移恢复均已通过 Kotlin/Fuel 检查。
书音FM在当前环境出现独立的 TLS 证书错误，未列入通过验证的播放范围。
