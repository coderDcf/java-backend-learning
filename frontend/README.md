# Agent 工作台前端

基于 React、TypeScript 和 Vite 的多 Agent 对话与管理界面，对接仓库根目录中的 Spring Boot API。

## 本地运行

前端要求 Node.js 20.19 或更高版本：

```bash
nvm use
npm install
npm run dev
```

浏览器访问 <http://localhost:5173>。Vite 会把 `/api` 请求代理到 <http://localhost:8080>。

智能对话页面通过 `POST /api/agents/messages?agentId={agentId}` 读取 SSE 流。当前 Agent 在聊天顶部切换，模型与系统提示词在 Agent 管理页面维护。

## 构建

```bash
npm run build
```
