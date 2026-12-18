# 英雄联盟介绍助手前端

基于 React、TypeScript 和 Vite 的英雄联盟内容对话界面，对接仓库根目录中的 Spring Boot API。

## 本地运行

前端要求 Node.js 20.19 或更高版本：

```bash
nvm use
npm install
npm run dev
```

浏览器访问 <http://localhost:5173>。Vite 会把 `/api` 请求代理到 <http://localhost:8080>。

智能对话页面通过 `POST /api/assistant/messages` 读取 SSE 流，模型设置页面用于查询和切换可用模型。

## 构建

```bash
npm run build
```
