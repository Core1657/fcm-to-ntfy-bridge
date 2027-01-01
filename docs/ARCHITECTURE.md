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
