# 自用（GitHub）

一条订阅、一个 DEX JAR，同时加载 **哔哩哔哩仅音频、听友听书、书音FM、Audnext** 四个源。
适用于「我的听书」（`com.github.eprendre.tingshu`）。

## 唯一主订阅

在 App「源管理 → 添加」中填入：

```text
https://smdbhlll.github.io/tingshu-sources/external_sources.json
```

当前版本为 `2026123001`。App 中源包与分组显示名为 **自用（GitHub）**，入口包名为 `sources_by_m1ngzer`。

已经使用本仓库根订阅或原 `tingyou/` 订阅的，可以通过更新获取合并包。
此前单独添加的 `sources_by_bili` 订阅请在切换为统一订阅后移除，避免B站重复出现。
如果已经手动安装 `sources_by_audnext.jar`，请在更新后移除该独立包并重启 App，避免 Audnext 重复显示。

## 包含的源

| 站点 | 说明 |
|---|---|
| 哔哩哔哩仅音频 | 合入原 `20261123` DEX，保留预取下一集与 512MB LRU 等既有实现 |
| 听友听书 | 默认请求 `tingyouba.com`，支持保留 POST 跟随 301/302/307/308 迁移并自动通过 canonical 入口兜底，避免换域名导致 HTTP 500 |
| 书音FM | 保留原实现；当前环境出现 TLS 证书错误，未验证其完整链路 |
| Audnext | 连接自己的有声书服务器，按书库浏览、搜索并播放原音轨。首次使用请长按配置 |

## 验证范围

合并包通过 Kotlin 编译和 DEX 校验。统一入口此前在 Android 36 模拟器通过宿主接口测试程序核对四个源的 ID（本次仅改动听友源，未重复启动模拟器）。
Audnext 联调使用临时 v0.2.3 服务和两集测试音频，覆盖读者登录、令牌续期、书库浏览、搜索、原轨播放和退出。
听友通过 Kotlin/Fuel 的分类、搜索、旧收藏详情、目录、首集 `206 audio/mp4` 检查，以及旧域名 301 POST 保方法跟随和 canonical 兜底恢复检查。
尚未在「我的听书」App 内实测界面操作。

## Audnext 自建书库

### 在「我的听书」2.6.0 收听

1. 管理员在 Audnext 的「管理后台 → 插件中心」启用「Audiobookshelf 协议兼容层」，给普通读者分配书库的浏览和收听权限。
2. 在「我的听书」更新上方主订阅，在「自用（GitHub）」分组找到 Audnext。
3. 在书源首页长按「Audnext」，填写服务器地址（例如 `https://books.example.org/abs`）、普通读者用户名和密码，保存后打开书源。登录时插件清空密码设置，使用宿主偏好设置保存登录凭据。换站或换账号前可点「退出 Audnext 登录」。

书库支持按添加时间、书名和时长分页浏览，搜索每库最多 100 本。播放按原音轨分集，单文件多章节会显示为一集。收听进度保存在「我的听书」本地。使用需要极验的站点时，书源登录暂不支持完成该验证。

仅需 Audnext 的用户可单独安装 [sources_by_audnext.jar](audnext/sources_by_audnext.jar)。将文件按原名放到手机的
`/sdcard/Android/data/com.github.eprendre.tingshu/files/jars/`，重新启动 App 后按第 3 步配置。

### 在 Audnext 插件中心查询书目

需要 JSON 书目接口时，管理员可在插件中心上传 [听书书架](https://smdbhlll.github.io/tingshu-sources/audnext/tingshu-shelf.abplugin.json)，确认安装后启用。手机书源可独立使用。书目接口请求需携带普通读者的[原生访问令牌](https://github.com/hicocos/Audnext/blob/v0.2.3/docs/develop/api.md)，请求头为 `Authorization: Bearer <access_token>`。

路径前缀为 `/extensions/tingshu-shelf/`。`books` 按书名排序，`short` 和 `long` 按时长升序和降序排列，`pingshu`、`xiangsheng`、`history` 分别匹配评书、相声和历史。各接口可加 `q`、`library_id`、`limit`，最多返回 100 本。例如 `GET /extensions/tingshu-shelf/short?q=历史&limit=10` 返回匹配历史且时长最短的 10 本书。

## 维护与构建

在仓库根目录使用 JDK 17+：

```bash
python3 tools/operations.py run '编译统一源包' -- python3 tools/build.py
# 可选：仅构建 Audnext 独立包
python3 tools/operations.py run '编译 Audnext 独立书源' -- python3 tools/build.py --audnext
# 可选：运行真实听友 Kotlin/Fuel 的精简联网检查
python3 tools/operations.py run '编译并检查统一源包' -- python3 tools/build.py --smoke
# 可选：使用本地 API 36 x86_64 镜像检查 Android ART 加载，自动停止专用虚拟机和adb
python3 tools/operations.py run '检查ART统一入口' -- python3 tools/probe_merged_android.py --sdk /path/to/android-sdk
```

修改源后递增根目录 `external_sources.json` 的数字版本。构建会生成根目录合并 jar 与
`SHA256SUMS`，并同步 `tingyou/` 下的兼容包、订阅和校验文件。

B站源在旧仓库中只有编译包。构建对 `bilibili/sources_by_bili.jar` 核对固定 SHA256，
再直接合并其 DEX，不需要重建B站实现。`tools/compile-only/SourceEntry.java` 仅向 Kotlin
编译器声明原B站静态入口的签名，该 stub 不会进入最终包。统一入口依次加载书音、听友、B站和 Audnext。

| 路径 | 用途 |
|---|---|
| `external_sources.json`、`sources_by_m1ngzer.jar`、`SHA256SUMS` | 主订阅、合并包与校验值 |
| `src/` | 统一入口、听友与书音源码 |
| `bilibili/` | 原B站DEX、构建输入与旧独立订阅档案 |
| `tingyou/` | 先前发布目录的兼容入口，现在同样提供四源合并包 |
| `audnext/` | Audnext 书源源码、独立安装包与服务端书目插件 |
| `tools/` | 编译、联网检查、ART加载检查和操作记录工具 |

原 `smdbhlll/-` 的B站独立订阅保留作为旧版本兼容入口。要使用四源合包，请改用上方主订阅。

听友 / 书音基于 [m1ngzer/tingshu-sources](https://github.com/m1ngzer/tingshu-sources)；
B站编译包来自 [smdbhlll/-](https://github.com/smdbhlll/-)；
接口与构建参考 [eprendre/tingshu](https://github.com/eprendre/tingshu)。
