# fcm-to-ntfy-bridge 

## 免责声明

本项目与Google llc无关联，未获得其许可。"FCM"仅用于描述所兼容的公开消息格式。
**FCM-to-ntfy Bridge** 是一个轻量级、可自托管的协议转换网关。它旨在拦截并解析某公开标准的Legacy HTTP API 请求，并将其无缝转换为 [ntfy](https://ntfy.sh/) 推送消息。

本项目不包含、不分发、不依赖 Google Play Services 或 Firebase SDK 的任何专有二进制文件。协议解析层基于公开文档独立实现。

## 项目简介

本项目专为“去中心化推送环境”的 Android 环境（如类原生 ROM、MicroG 替代方案、LSPosed 模块）设计，帮助开发者在去中心化的前提下，实现低功耗、高可达性的统一推送网关。

## ✨ 核心特性

- **协议无缝转换**：兼容 FCM Legacy HTTP API (`/fcm/send`) 的请求结构，后端业务代码无需修改即可接入。
- **Topic 映射**：将 FCM 的 Device Token / Topic 映射为 ntfy 可用的 Topic，避免特殊字符引发路由错误。
- **优先级与元数据保留**：映射 FCM `priority` 到 ntfy 优先级，并将 FCM `data` 负载序列化为 JSON 放入 HTTP Body，避开 Header 4KB 限制。
- **宽松协议依赖**：服务端与客户端依赖仅使用 MIT / Apache 2.0 / BSD 等宽松协议，避免 GPL 污染。
- **客户端 SSE 支持**：提供基于 Kotlin 协程与 OkHttp SSE 的客户端订阅示例，包含重连逻辑，适配 Android Doze 场景。

## 🏗️ 架构设计

- **App 后端 / 测试脚本**：POST `/fcm/send`
- **Node.js 转换网关**：解析 FCM Legacy 请求 → 映射 Topic → 重组 payload
- **ntfy 节点**：公共节点或自建实例，SSE / HTTP 下发
- **Android 客户端 / 系统 Push Provider**：订阅 Topic，还原 FCM 回调或系统通知

## 🚀 快速开始

### 1. 部署服务端网关

#### 方式 A：Docker Compose（推荐）

```yaml
version: '3.8'
services:
  fcm-ntfy-bridge:
    image: node:18-alpine
    working_dir: /app
    volumes:
      - ./server:/app
    ports:
      - "3000:3000"
    environment:
      - NTFY_BASE_URL=https://ntfy.sh
      - NTFY_TOKEN=your_private_token_if_self_hosted
      - PORT=3000
   command: sh -c "npm install && node src/index.js"    
 ```
 
#### 方式 B：Node.js 原生运行

**环境要求：**

- Node.js 18+
- npm

**启动步骤：**

1. 进入服务端目录

```bash
cd server
```

2. 复制环境变量模板

```bash
cp .env.example .env
```

3. 编辑 .env，配置你的 ntfy 节点地址、Token 和端口。

4. 安装依赖

```bash
npm install
```

5. 启动网关

```bash
npm start
```

启动后默认监听 http://localhost:3000，测试推送接口为：

```text
POST /fcm/send
```

### 2. 环境变量配置 (`server/.env`)

| 变量名 | 默认值 | 说明 |
| :--- | :--- | :--- |
| `NTFY_BASE_URL` | `https://ntfy.sh` | ntfy 服务器地址。建议自建实例以保证隐私与稳定性。 |
| `NTFY_TOKEN` | *(空)* | 若 ntfy 实例开启鉴权，填入 Bearer Token。 |
| `PORT` | `3000` | 网关监听的本地端口。 |

### 3. 测试推送

使用 curl 模拟 App 后端向网关发送标准 FCM 请求：

```bash
curl -X POST http://localhost:3000/fcm/send \
-H "Content-Type: application/json" \
-d '{
  "to": "your_device_token_or_topic",
  "priority": "high",
  "notification": {
    "title": "System Alert",
    "body": "De-Googled Push is working!"
  },
  "data": {
    "action": "sync",
    "timestamp": "1690000000"
  }
}'
```

预期响应（网关将返回兼容格式的响应以适配调用方）：

```json
{
  "multicast_id": 847291048,
  "success": 1,
  "failure": 0,
  "canonical_ids": 0,
  "results": [
    { "message_id": "0:1690000000%0000000000000000" }
  ]
}
```

## 📱 客户端接入指南 (Android / Kotlin)

客户端通过 SSE（Server-Sent Events）订阅由网关生成的 Topic。
核心逻辑请参阅 client/android/NtfyPushReceiver.kt。

关键实现点：

1. Topic 生成：客户端使用与服务端一致的映射算法，将本地生成的 Fake FCM Token 转换为 ntfy Topic。
2. SSE 挂起与重连：使用 suspendCancellableCoroutine 桥接 OkHttp EventSourceListener，并在 invokeOnCancellation 中强制切断 Socket，防止僵尸连接。
3. JSON Body 解析：ntfy 推送的 message 字段即为服务端打包的 JSON 字符串，客户端需自行解析以还原 FCM 的 data 键值对。

## ⚠️ 免责声明

1. 本项目仅供技术研究与学习交流使用，旨在探讨跨协议消息路由的可行性。
2. 请勿将本项目用于大规模恶意抓取、绕过厂商风控或任何违反相关服务条款（ToS）的商业行为。
3. 使用公共 ntfy 节点（ntfy.sh）时，请注意数据隐私。生产环境请务必使用 Docker 自建 ntfy 实例并开启 auth-default-access: deny-all。
4. 本项目采用 MIT 协议开源，作者不对因使用本代码导致的任何数据丢失、封号或法律纠纷承担责任。

## 编写

该项目使用AI进行主要编写
