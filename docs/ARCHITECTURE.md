# 架构设计

## 1. 目标

本项目用于验证“去 Google 化推送”的最小链路：

- 接收 FCM Legacy HTTP API 格式的请求；
- 转换为 ntfy 消息；
- 通过 SSE 下发到 Android 客户端；
- 保留 FCM 的 `notification`、`data`、`priority` 等基础语义。

当前为实验阶段，不保证生产环境稳定性，也不承诺兼容所有 FCM 客户端。

## 2. 链路

1. **App 后端 / 测试脚本**
   - 向网关发送 `POST /fcm/send`；
   - 请求体使用 FCM Legacy 格式，例如 `to`、`notification`、`data`、`priority`。

2. **Node.js 转换网关**
   - 解析 `to`；
   - 将 `to` 映射为 ntfy Topic；
   - 把 `notification.title`、`notification.body`、`data` 打包为 JSON；
   - 按 ntfy 请求格式发送到 `NTFY_BASE_URL/{topic}`。

3. **ntfy 节点**
   - 公共 `ntfy.sh` 或自建 ntfy；
   - 通过 SSE 或 HTTP 下发消息。

4. **Android 客户端 / 系统 Push Provider**
   - 订阅对应 Topic；
   - 解析 ntfy 消息；
   - 还原为 FCM 风格的回调或系统通知。

## 3. 映射规则

### Topic 映射

当前实验版：

```text
FCM to -> 去掉 /topics/ 前缀 -> Base64URL -> ntfy Topic
### 说明

- Base64URL 只是为了避开 ntfy Topic 中的非法字符；
- **它只是编码，不是加密**；
- 公共 `ntfy.sh` 下，Topic 可被猜测和订阅，不适合放敏感内容；
- 生产环境应改用随机 UUID / HMAC 生成的不可预测 Topic，并配合私有 ntfy 实例 + Bearer Token；
- 当前仓库仅为实验/MVP，不要直接用于真实生产推送。

### 优先级映射

| FCM priority | ntfy Priority |
| :--- | :--- |
| `high` | `4` |
| `urgent` | `5` |
| 其他 / 默认 | `3` |

### Payload 映射

服务端把 FCM 请求中的：

```json
{
  "notification": { "title": "...", "body": "..." },
  "data": { "key": "value" }
}

打包为统一 JSON：

```json
{
  "title": "...",
  "body": "...",
  "data": { "key": "value" }
}
´´´
该 JSON 字符串作为 ntfy 消息的 message 字段发送：

· ntfy Title header 使用 notification.title；
· ntfy message 使用上述 JSON 字符串；
· data 不再塞进 HTTP Header，避免 4KB Header 限制；
· 客户端收到 ntfy 消息后，自行解析 message 中的 JSON，并还原为 FCM 风格的 RemoteMessage。

4. 边界与已知问题

· 只兼容 FCM Legacy HTTP API；
· Google 已弃用 Legacy API，新后端使用 HTTP v1 / OAuth2，本项目未实现；
· data 走 JSON Body，未使用大 Header，避免 4KB Header 限制；
· 公共 ntfy.sh 无 SLA、无管理权限，不适合生产；
· Android 后台/Doze 下 SSE 可能被系统杀掉，需要 Foreground Service / 系统 Push Provider；
· 大厂 App 不会主动接入 ntfy/UnifiedPush，真实覆盖需要 microG/priv-app/LSPosed 等额外兼容层；
· microG Fork、priv-app 系统服务、LSPosed 模块属于后续阶段，不在当前 MVP 范围内。

5. 当前阶段

当前仓库仅用于验证：

```text
FCM 请求 -> 网关转换 -> ntfy -> SSE 客户端接收
```

6. 后续路线

1. 先验证网关和 SSE 链路；
2. 再补客户端通知渲染与系统级 Push Provider；
3. 最后再考虑 microG / priv-app / 系统 ROM 集成。
