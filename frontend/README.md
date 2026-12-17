# Taskflow 前端

基于 React、TypeScript 和 Vite 的任务管理前端，对接仓库根目录中的 Spring Boot API。

## 本地运行

先在仓库根目录启动后端：

```bash
mvn spring-boot:run
```

再打开另一个终端启动前端：

```bash
cd frontend
npm install
npm run dev
```

浏览器访问 <http://localhost:5173>。Vite 会把 `/api` 请求代理到 <http://localhost:8080>。

## 构建

```bash
npm run build
```
