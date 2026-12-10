# 听友听书 / 书音FM

「我的听书」（`com.github.eprendre.tingshu`）的外置听书源，一个 dex jar 包含：

- [听友听书](https://tingyoufm.com/listening)：有声小说 / 评书。
- [书音FM](https://m.mekui.com)：有声小说 / 评书 / 广播剧等。

当前修复版本：`20261210`。

本目录存放发布包与订阅；Kotlin 源码在仓库根目录的 `src/`，构建及检查工具在 `tools/`。

基于 [m1ngzer/tingshu-sources](https://github.com/m1ngzer/tingshu-sources) 修复并发布，
保留原源 ID 与入口包名，以兼容已有收藏。

## 听友 HTTP 500 修复

旧站 `https://www.tingyou.fm` 现返回 **301**，跳转至 `https://tingyoufm.com`。
搜索和播放使用 POST，HTTP 客户端跟随 301 时会将其改为 GET，丢失 JSON 请求体，
新站返回 **500 / HTTP method is not allowed.**。浏览器在跳转后的新站直接发 POST，所以网页正常。

本版直接向新域名发请求，保留原 `sourceId`、入口包名和 ID 解析逻辑，兼容旧收藏与章节链接。

验证范围（2026-12-10）：编译 DEX 成功；Python 与实际编译后的 Kotlin/Fuel 均通过分类、搜索、
详情、2785 集目录、首集音频 `206 audio/mp4` 检查；Kotlin 另验证了旧域名收藏与章节链接。
**尚未进行 Android App 内导入、播放及切章实测。**
书音FM在本次环境请求时出现 TLS 自签名证书错误，本次没有修复或验证它的完整链路。

## 订阅方式

App 内：**源管理 → 右上角「添加」→ 填入下面这个地址**

```
https://smdbhlll.github.io/tingshu-sources/tingyou/external_sources.json
```

> 此订阅地址从本仓库 GitHub Pages 提供更新后的 JSON 和 jar。
> 历史 jsDelivr `@v2` 等 tag 固定在旧版本，不会随 main 更新；可改用以上 Pages 地址。
> 本地构建不会自动更新线上订阅。

本地安装编译后的 jar：先强行停止 App，再用已连接手机的 adb 执行以下命令，随后重新打开 App：

```bash
adb shell am force-stop com.github.eprendre.tingshu
adb push sources_by_m1ngzer.jar /sdcard/Android/data/com.github.eprendre.tingshu/files/jars/sources_by_m1ngzer.jar
adb shell chmod 444 /sdcard/Android/data/com.github.eprendre.tingshu/files/jars/sources_by_m1ngzer.jar
```

App 需已安装、启动过，并添加过这个外置源包，使其认识 `sources_by_m1ngzer` 入口。
如设备的 Android 版本限制 adb 写入 `Android/data`，应使用发布后的订阅更新方式。

## 目录

| 文件 | 说明 |
|---|---|
| `external_sources.json` | 订阅描述文件，App 读的就是它 |
| `sources_by_m1ngzer.jar` | 编译好的源包（已转 dex），`download_url` 走 GitHub Pages |
| `src/` | Kotlin 源码 |
| `tools/verify.py` | 全链路自检脚本，改版后定位哪一步挂了 |
| `tools/verify_tingyou.py` | 听友接口与音频 Range 检查，拒绝 API 重定向 |
| `tools/build.py` | JDK 17+ 编译与 DEX 校验，可选实际 Kotlin 源检查 |
| `tools/operations.py` | 操作记录、活动状态与空闲缓存清理 |

## 书音FM接口备忘

站点是 Next.js 前端 + 帝国CMS `/ecmsapi/index.php` JSON 后端，纯接口解析，不需要 WebView / 登录。

| 功能 | 接口 |
|---|---|
| 分类导航 | `mod=column&act=navigation&classid=0` |
| 子分类 | `mod=column&act=navigation&classid={父分类id}` |
| 分类列表 | `mod=movie&act=list&classid=x&page=n&pagesize=20[&sort=onclick desc]` |
| 搜索 | `mod=movie&act=search&keyword=xx&page=n&pagesize=20` |
| 书籍详情 | `mod=movie&act=detail&id=x` |
| 章节列表 | `mod=movie&act=movielist&id=x&page=n&pagesize=500` |
| 音频地址 | `act=wapseries&mod=movie&id=作品id&movieId=章节序号&t=时间戳&token=md5` |

两个坑：

1. **所有请求必须带 User-Agent**，否则 Tengine 直接 403。
2. 音频接口要签名：参数按 key 升序拼成
   `act=wapseries&id=..&mod=movie&movieId=..&t=..`，末尾追加
   `token=056a308c515e16b2fe5a5c631319339cbc60a8ee0e03d016` 后取 MD5。
   返回的 `data.SeriesUrl` 是 302 跳转，源码里手动跟随跳转拿到酷我真实 mp3 直链。

## 重新编译

以下命令在仓库根目录执行，推荐使用 Linux / JDK 17+：

```bash
python3 tools/operations.py run '编译源包' -- python3 tools/build.py
# 可选：运行实际 Kotlin/Fuel 源的精简联网检查
python3 tools/operations.py run '编译并检查听友源' -- python3 tools/build.py --smoke
```

首次获取固定提交的官方接口工程到 `.upstream/tingshu/`，Maven 依赖放在 `.task-cache/deps/`。
仅将本包源类转换并打入根目录 `sources_by_m1ngzer.jar`，不会打入宿主 stub 或依赖库。
原始工程保留，`.task-cache/` 为可再生成缓存。

也可以使用官方 Gradle 工程：

源 Kotlin 代码基于 [eprendre/tingshu](https://github.com/eprendre/tingshu) 的 `CustomSources` 工程。

```bash
git clone https://github.com/eprendre/tingshu.git
cd tingshu/CustomSources

# 把 src/main/kotlin/com/github/eprendre/sources_by_m1ngzer/ 整个目录复制进去
cp -r <本仓库>/src/main/kotlin/com/github/eprendre/sources_by_m1ngzer \
      src/main/kotlin/com/github/eprendre/

# 指定打包目录
echo "MY_SOURCES_PACKAGE=sources_by_m1ngzer" > gradle.properties

# 打包（JDK 18+）
./gradlew jar          # Windows: gradlew.bat jar
```

Gradle 产物在 `build/libs/sources_by_m1ngzer.jar`（官方仓库自带 `dx` / `dx_win`，会自动转成 dex）。

## 更新 / 新增站点

1. 改代码或新增源类（一个站点一个类，加进 `SourceEntry.getSources()`）
2. **`tingyou/external_sources.json` 里 `version` + 1**（编译后同步根目录兼容订阅）
3. 在仓库根目录重新编译，同时更新 `tingyou/` 发布目录和根目录兼容包
4. 提交推送 —— App 每次启动会自动检测更新，用户下拉刷新即可
5. 如使用 jsDelivr，另发新 tag 并更新订阅链接；旧 tag 不会自动更新

## 托管

GitHub Pages 使用 main 分支根目录：

- 订阅描述文件：`https://smdbhlll.github.io/tingshu-sources/tingyou/external_sources.json`
- jar 包：`https://smdbhlll.github.io/tingshu-sources/tingyou/sources_by_m1ngzer.jar`

> 注意：**jsDelivr 会拦截 `.jar` 后缀**（返回 403），所以 jar 不能放 jsdelivr。
> 真想走 jsdelivr 的话，把同一份文件改名成 `xxx.dex` 再上传（内容一样，App 照样能加载），
> 但默认还是用 Pages 的 `.jar` 直链。

## 自检

```bash
python3 tools/operations.py run '检查听友接口' -- python3 tools/verify_tingyou.py
python3 tools/operations.py run '检查书音接口' -- python3 tools/verify.py 三体
```

依次检查分类、搜索、详情、章节、音频 HTTP 响应；成功不等于已完成 App 内播放验证。
