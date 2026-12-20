# JM 接口协议（Android 实现）

本文件记录 Android 版复用的接口细节；对应代码位于 `app/src/main/java/com/jmcomic/android/core/protocol/`、`core/net/`、`core/parse/`。接口行为以桌面端 `JMComic-qt` 与 `JMComic-Api-Java` 为参考，并用真机实测校准。

## 1. 请求头

| Header | 值/说明 |
| --- | --- |
| `token` | `md5("{ts}" + "18comicAPP")`（内容接口使用另一套 secret，见 `JmConstants`） |
| `tokenparam` | `"{ts},2.1.14"`（版本取自远端配置/`JmConstants`） |
| `version` | `v1.3.8` |
| `user-agent` | 默认内置 UA，可由设置 `UerAgent` 覆盖；网页请求使用网页 UA |
| `authorization` | `Bearer <登录 token>`，仅在需要登录的接口附加（`JmApiSpec.withAuth = true`） |
| `Content-Type` | POST 表单请求为 `application/x-www-form-urlencoded` |

`ts` 为秒级时间戳字符串。响应通常是：

```json
{"code":200,"data":"<base64>","message":""}
```

`code != 200` 时读取 `message` 或 `errorMsg`；部分接口返回 HTTP 401、明文 JSON 或 HTML+toastr，由 `JmApiClient` 按 `JmApiSpec.web/contentToken` 等分别处理。

## 2. 响应解密

```
data(bytes) = base64_decode(data)
key         = md5("{ts}" + "185Hcomic3PAPP7R")      # 32 字节 ASCII
plain       = AES/ECB/NoPadding_decrypt(data, key)
json        = utf8(plain[0 .. len - last_byte])     # 最后字节为 padding 长度
```

域名服务器接口（`https://rup4a1.com` / `https://jpacg.cc/api.php`）使用固定密钥 `md5("diosfjckwpqpdfjkvnqQjsik")`，`ts` 为空串。

`JmCrypto.tryDecrypt()` 会尝试 `ts`、`ts±1` 与两套候选密钥，并校验结果像 JSON 才接受，用于容忍时钟偏差与 CDN 缓存时间差。

## 3. 图片分块（scramble）

图片被纵向切成 N 段后逆序排列。段数规则（`JmCrypto.segmentCount`）：

```
if epsId < scrambleId        -> 0（不切块）
if epsId < 268850            -> 10
if epsId > 421926            -> (md5(epsId + picName)[-1] % 8) * 2 + 2
else                         -> (md5(epsId + picName)[-1] % 10) * 2 + 2
```

- 关键细节：桌面 `ParseReadBook2` 中 `pictureName = name.split(".")[0]`，**不带扩展名**。Android 端早期误用带扩展名的文件名计算 `epsId > 421926` 章节的块数，会出现图片被切碎/顺序错乱；现与桌面一致。
- `scrambleId` 来自 `/chapter_view_template`（HTML 中的 `var scramble_id = ...`）或 `/chapter` 响应。
- 还原顺序：**先按块还原 → 再套用 EXIF 方向 → 再按目标宽度缩放**；实现见 `core/image/ImageDescrambler.kt`、`ImageRepository.kt`。对 1px 余数、动画 GIF/APNG 与 EXIF 旋转分别兜底。
- 动图：`ImageDecoder`（Android 9+）按目标宽度缩放播放；单边 >12000px 退回首帧；超大/无法动画解码时回退到静态采样位图。

## 4. 登录态、接口鉴权与失效判定（2026-12 真机实测）

- 登录 `POST /login` 返回用户信息（`token`、`uid`、金币、`photo` 等）以及 `s` 字段；`s` 会保存为 `AVS` Cookie，金币商店等会员接口需要它。`JmCookieJar` 持久化 Cookie；旧会话缺失时 `ensureAvsCookie()` 使用保存的密码静默补登。
- **失效响应识别**：`JmApiClient` 将 HTTP 401 以及业务消息中的 `請先登入會員` 识别为 `JmException.LoginRequired`。带登录态请求收到该异常时交给 `AuthRepository.handleAuthRequired`：开启自动登录则用保存的密码静默重登并重试原请求；否则清理失效会话并通知 UI。
- 校验 token 是否有效应使用 **`/tags_favorite`**（或 `/tasks` 等明确返回 401 的接口）：
  - `/tags_favorite` 对失效 token 返回 `HTTP 401`，body 含 `{"code":401,...,"errorMsg":"請先登入會員"}`；
  - `/useredit/{uid}`、`/daily`、`/notifications`、`/notifications/unreadCount` 对失效 token 仍返回 HTTP 200 + 空数据，**不能**用于判断登录态。
- 应用在启动、回前台（15 分钟节流）、进入「我的」页时调用 `/tags_favorite` 校验；页面展示的登录状态唯一来源为 `SessionStore.state`。
- `/coins` 等会员接口的 `AVS` Cookie 缺失时，金币商店会提示重新登录一次；`ensureAvsCookie()` 可在有保存密码时自动补齐。
- `/album_sertracking` 首次调用偶发 CDN 502，重试即可；`/logout`、某些 POST 返回空 body，客户端按 HTTP 成功处理。

## 5. 已校准的接口行为

| 接口 | 行为/注意点 |
| --- | --- |
| `POST /like` | 仅传 `id`（小说另有 `like_type=novel`）即切换点赞；响应解密后需校验 `status == "success"`；`/album` 返回 `likes` 与 `liked`（部分 CDN 的 `liked` 不即时刷新，客户端本地 `ratedBooks` 兜底）。候选 `/like_album`、`/album_like`、`/vote`、`/rate`、`/comment_*` 均返回 `Not legal`，不是有效接口。 |
| `POST /comment_vote` | 官方已停用（返回“评价已停用”），不实现。 |
| `GET /useredit/{uid}`、`POST /useredit/{uid}` | 读取/保存用户资料文本字段；官方 APP API 没有头像上传接口。 |
| `/notifications`、`/notifications/unreadCount` | 通知列表/未读数/标记已读；未登录时可能返回空数组而非 401。 |
| `/album_sertracking`、`/album_tracking` | 跟踪设置/列表；POST 空响应需容错。 |
| `/tags_favorite`、`/tags_favorite_update` | 收藏标签读取/增删；也可用来校验登录态。 |
| `/random_recommend` | 随机推荐，无需登录。 |
| `/categories/filter` | `c` 参数必须是分类 slug（桌面端 `CategoryView.GetSlug()`：大类 slug，子类为 `大类slug_子类slug`）；时间为 `order=""`、`o=排序_时间`（`a/t/w/m`）。传数字 CID 会被服务端忽略。 |
| `/daily`、`/daily_chk` | 签到状态从 `record` 中取当天 `signed`；客户端不再写死 `signedToday=false`。 |
| `/tasks`、`/coin`、`/coin_buy_charge`、`/ad_free` | 任务列表/领取、金币商店；`/tasks` 领取参数优先 `id`，失败回退 `task_id`；`/coin` 需要 `AVS` Cookie。 |
| 搜索/榜单/分类/章节等 | 参数与解析器见 `JmParser.kt`；搜索使用 `search_query`/过滤参数，JM 号与纯数字直接打开详情。 |

## 6. 域名、CDN 与分流

- `JmConfigRepository` 拉取远端配置（`config.txt` / API 域名列表）；`JmConstants` 固定主要域名、候选 CDN IP 与 DoH 地址，和桌面端一致。
- `JmApiClient` 在 DNS/连接失败时按候选域名轮换；`ProxyProvider` 应用 HTTP/SOCKS5 代理；`DohDns` 提供 DoH。
- IP 分流（`IpShunt`、`IpShuntManager`）：候选 IP 只取**目标域名自身**的 DNS 结果（及设置中的优选 IP 列表），避免指向无关 CDN IP 导致源站 403；API 方向使用带 token 的真实请求、图片方向使用真实封面图做延迟探测，再以 DNS 固定。API 与图片方向分别配置，切换后清理图片内存缓存/重拉章节。
- 环境网络直连 JM 域名可能 DNS 失败；设置页提供 DoH、代理与分流切换，并允许在首页标题栏「切换分流」中操作。

## 7. Android 与桌面端差异

- 不支持 ECH / HTTP/3（OkHttp 4 无对应能力）：设置项保留为说明/不生效。
- JXL 无系统解码器；AVIF 仅 Android 12+；动图在 Android 9+ 使用 `ImageDecoder`，低版本显示首帧。
- 图片超分（waifu2x/ncnn）整体移除，相关 23 个设置项与入口不再提供。
- 阅读页图片磁盘缓存（`cache/page_cache`）**始终启用**（不受 `IsOpenDiskCache` 开关影响），但上限仍取 `min(DiskCacheSize, 256MB)` 并按 7 天未访问清理；详见 [architecture.md](architecture.md)。
