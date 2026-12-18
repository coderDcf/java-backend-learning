# 英雄联盟介绍助手

基于 Spring Boot、Spring AI 和 React 的英雄联盟介绍 Agent，提供流式智能对话、模型切换与本地工具调用功能。

## 技术栈

- JDK 21
- Spring Boot 3.5.16
- Spring AI 1.1.8（通过 OpenAI 兼容接口调用千问）
- React 19 + TypeScript + Vite
- MySQL 8.4
- H2（本地开发和测试）

数据库迁移包含 Agent、会话、消息、知识库、Skill、MCP Server 和工具执行记录的基础表。

当前内置四个只读工具：

- `get_league_of_legends_overview`：介绍基础玩法、地图和获胜条件。
- `get_lol_position_guide`：查询上路、打野、中路、下路或辅助的职责。
- `get_lol_match_phase_guide`：查询前期、中期或后期的主要目标和常见错误。
- `explain_lol_term`：解释补刀、Gank、视野、控线等常见术语。

工具请求、结果、状态、来源、开始时间和耗时会写入 `tool_execution`，并随历史消息接口返回。千问每轮回复的输入、输出和总 Token 用量会写入对应的助手消息，并在实时对话和历史会话中展示。

## 项目结构

```text
src/main/java/com/example/lesson01/
├── LearningAssistantApplication.java  Spring Boot 启动入口
├── agent/                             助手、模型选择和 HTTP 接口
└── web/                               通用 API 响应与异常处理

src/test/java/com/example/lesson01/
└── agent/                             助手接口测试

frontend/src/
├── api/                               对话与模型 API
└── components/                        对话和模型设置界面
```

## 本地运行

确认本地使用 JDK 21：

```bash
java -version
javac -version
mvn -version
```

使用本地 stub 启动后端，无需调用外部模型：

```bash
export DASHSCOPE_API_KEY=unused
mvn spring-boot:run -Dspring-boot.run.arguments=--app.ai.provider=stub
```

另开终端启动前端：

```bash
cd frontend
npm install
npm run dev
```

访问 <http://localhost:5173>。Vite 会把 `/api` 请求代理到 <http://localhost:8080>。

接入千问时设置：

```bash
export DASHSCOPE_API_KEY=你的百炼_API_Key
export QWEN_MODEL=qwen3.7-plus
mvn spring-boot:run
```

API Key 只放在环境变量或 IDE Run Configuration 中，不要写入配置文件或提交到 Git。

## MySQL

本地配置会从仓库根目录的 `.env` 自动加载。该文件已被 Git 忽略，仅用于保存本机数据库连接信息。

创建本地数据库和应用账号：

```sql
CREATE DATABASE java_learning_assistant
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_0900_ai_ci;

CREATE USER 'java_learning'@'localhost' IDENTIFIED BY '替换为本地密码';
GRANT ALL PRIVILEGES ON java_learning_assistant.* TO 'java_learning'@'localhost';
FLUSH PRIVILEGES;
```

使用 MySQL profile 启动：

```bash
mvn spring-boot:run -Dspring-boot.run.profiles=mysql
```

Flyway 会自动执行 `src/main/resources/db/migration` 中的迁移。未启用 `mysql` profile 时，数据保存在仓库的 `.data/` 目录中。

## 接口

- `GET /api/assistant/status`：查看当前模型 provider、模型名和配置状态。
- `POST /api/assistant/messages`：发送消息，返回 `text/event-stream`。
- `GET /api/assistant/models`：读取 Token Plan 可用的文本模型。
- `PUT /api/assistant/model`：切换当前模型，选择会保存在数据库中并立即生效。
- `GET /api/assistant/sessions`：读取历史会话列表。
- `GET /api/assistant/sessions/{sessionId}/messages`：读取指定会话的消息。
- `DELETE /api/assistant/sessions/{sessionId}`：物理删除会话、消息和关联工具执行记录。

每次会话使用一个 `sessionId`，每轮用户问题与助手回答共享一个 `taskId`。新 ID 使用 22 位 Base64URL 编码的 128-bit 随机值，并由数据库唯一索引最终防重。对话首页会展示历史会话，选择后可加载原消息并携带完整上下文继续对话。

流事件类型：

- `message.delta`：回答增量。
- `message.usage`：本轮累计 Token 用量。
- `tool.started`：工具开始执行。
- `tool.completed`：工具执行成功。
- `tool.failed`：工具执行失败。
- `message.completed`：回答结束。
- `error`：模型配置或调用失败。

可以发送“英雄联盟怎么玩，获胜条件是什么？”验证游戏概览工具，或发送“打野主要负责什么？”验证带参数的分路工具。`stub` 模式会执行真实工具并返回固定格式的本地回答；千问模式则由模型决定是否调用工具，并结合工具结果生成最终回答。对话页面会展示可展开的工具详情；重新打开历史会话时，工具参数、结果和耗时仍然可见。

## 验证

```bash
mvn test
cd frontend && npm run build
```
