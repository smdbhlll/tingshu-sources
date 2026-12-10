# 自用（GitHub）

一条订阅、一个 dex jar，同时加载 **哔哩哔哩仅音频、听友听书、书音FM** 三个源。
适用于「我的听书」（`com.github.eprendre.tingshu`）。

## 唯一主订阅

在 App「源管理 → 添加」中填入：

```text
https://smdbhlll.github.io/tingshu-sources/external_sources.json
```

当前版本：`2026121002`；App 中源包与分组显示名：**自用（GitHub）**；入口包名：`sources_by_m1ngzer`。

已经使用本仓库根订阅或原 `tingyou/` 订阅的，可以通过更新获取合并包。
此前单独添加的 `sources_by_bili` 订阅请在切换为统一订阅后移除，避免B站重复出现。
App 内仍显示三个站点，统一由这一个订阅包提供；各站点原有源 ID 保留。

## 包含的源

| 站点 | 说明 |
|---|---|
| 哔哩哔哩仅音频 | 合入原 `20261123` DEX，保留预取下一集与 512MB LRU 等既有实现 |
| 听友听书 | 直接请求 `tingyoufm.com`，包含域名迁移导致 HTTP 500 的修复 |
| 书音FM | 保留原实现；当前环境出现 TLS 证书错误，未验证其完整链路 |

## 验证范围

合并包完成真实 Kotlin 编译、DEX 合并和结构校验。没有打入宿主 stub 或只供编译的签名类。
听友的实际 Kotlin/Fuel 检查通过分类、搜索、旧收藏详情、2785 集目录及首集 `206 audio/mp4`。
独立 Android 36 ART 加载检查也已通过：直接调用最终合并包的统一入口，返回三个源且原始源 ID 全部一致。
测试完成后专用虚拟机和 adb 已停止；尚未进行「我的听书」App 内界面、播放与切章实测。

## 维护与构建

在仓库根目录使用 JDK 17+：

```bash
python3 tools/operations.py run '编译统一源包' -- python3 tools/build.py
# 可选：运行真实听友 Kotlin/Fuel 的精简联网检查
python3 tools/operations.py run '编译并检查统一源包' -- python3 tools/build.py --smoke
# 可选：使用本地 API 36 x86_64 镜像检查 Android ART 加载，自动停止专用虚拟机和adb
python3 tools/operations.py run '检查ART统一入口' -- python3 tools/probe_merged_android.py --sdk /path/to/android-sdk
```

修改源后递增根目录 `external_sources.json` 的数字版本。构建会生成根目录合并 jar 与
`SHA256SUMS`，并同步 `tingyou/` 下的兼容包、订阅和校验文件。

B站源在旧仓库中只有编译包。构建对 `bilibili/sources_by_bili.jar` 核对固定 SHA256，
再直接合并其 DEX，不需要重建B站实现。`tools/compile-only/SourceEntry.java` 仅向 Kotlin
编译器声明原B站静态入口的签名，该 stub 不会进入最终包。新的统一入口调用原B站入口，
将它返回的源加入听友与书音列表。

| 路径 | 用途 |
|---|---|
| `external_sources.json`、`sources_by_m1ngzer.jar`、`SHA256SUMS` | 主订阅、合并包与校验值 |
| `src/` | 统一入口、听友与书音源码 |
| `bilibili/` | 原B站DEX、构建输入与旧独立订阅档案 |
| `tingyou/` | 先前发布目录的兼容入口，现在同样提供三源合并包 |
| `tools/` | 编译、联网检查、ART加载检查和操作记录工具 |

原 `smdbhlll/-` 的B站独立订阅保留作为旧版本兼容入口；要使用三源合包，请改用上方唯一主订阅。

听友 / 书音基于 [m1ngzer/tingshu-sources](https://github.com/m1ngzer/tingshu-sources)；
B站编译包来自 [smdbhlll/-](https://github.com/smdbhlll/-)；
接口与构建参考 [eprendre/tingshu](https://github.com/eprendre/tingshu)。
