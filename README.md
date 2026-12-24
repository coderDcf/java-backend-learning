# 英雄联盟介绍助手

基于 Spring Boot、Spring AI 和 React 的多 Agent 对话应用，提供流式智能对话、Agent 配置与本地工具调用功能。

## 技术栈

- JDK 21
- Spring Boot 3.5.16
- Spring AI 1.1.8（通过 OpenAI 兼容接口调用千问）
- React 19 + TypeScript + Vite
- MySQL 8.4
- H2（本地开发和测试）
- Qdrant 1.20（知识库向量检索）

数据库迁移包含 Agent、会话、消息、知识库、Skill、MCP Server、工具执行记录，以及 Agent 与知识库、工具、Skill 的绑定表。

当前内置四个只读工具：

- `get_league_of_legends_overview`：介绍基础玩法、地图和获胜条件。
- `get_lol_position_guide`：查询上路、打野、中路、下路或辅助的职责。
- `get_lol_match_phase_guide`：查询前期、中期或后期的主要目标和常见错误。
- `explain_lol_term`：解释补刀、Gank、视野、控线等常见术语。

工具请求、结果、状态、来源、开始时间和耗时会写入 `tool_execution`，并随历史消息接口返回。千问每轮回复的输入、输出和总 Token 用量会写入对应的助手消息，并在实时对话和历史会话中展示。每轮回答还会保存不含原始 Chain-of-Thought 的回答依据摘要、模型、耗时、知识片段数和工具调用数。

知识库支持 PDF、Markdown、TXT 和 DOCX 文档。文档上传后会异步解析、分块、调用千问 Embedding 并写入 Qdrant；聊天命中知识库时会展示引用片段，引用随历史消息持久化。DOCX 预览显示 Tika 提取的正文，右上角可打开原文件。

## 项目结构

```text
src/main/java/com/example/lesson01/
├── LearningAssistantApplication.java  Spring Boot 启动入口
├── agent/                             助手、模型选择和 HTTP 接口
├── knowledge/                         文档入库、向量索引和语义检索
└── web/                               通用 API 响应与异常处理

src/test/java/com/example/lesson01/
└── agent/                             助手接口测试

frontend/src/
├── api/                               对话与模型 API
└── components/                        对话和 Agent 管理界面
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

### 登录账号

首次启动会创建两个本地账号：

- 管理员：`admin` / `change-me-admin`
- 普通用户：`user` / `change-me-user`

生产或共享环境启动前必须通过环境变量覆盖默认账号和密码：

```bash
export APP_ADMIN_USERNAME=admin
export APP_ADMIN_PASSWORD='replace-with-a-strong-password'
export APP_ADMIN_DISPLAY_NAME='系统管理员'
export APP_USER_USERNAME=user
export APP_USER_PASSWORD='replace-with-another-strong-password'
export APP_USER_DISPLAY_NAME='普通用户'
```

管理员可以修改 Agent、Skill、MCP、知识库和质量评测配置；普通用户可以查看共享配置、检索知识库并使用 Agent。对话记录按登录账号隔离。初始账号只在 `app_user` 为空时创建，修改环境变量不会覆盖已有密码。

接入千问时设置：

```bash
export DASHSCOPE_API_KEY=你的百炼_API_Key
export QWEN_MODEL=qwen3.7-plus
mvn spring-boot:run
```

API Key 只放在环境变量或 IDE Run Configuration 中，不要写入配置文件或提交到 Git。

## 知识库 RAG

启动本地容器运行环境和 Qdrant：

```bash
colima start
docker start java-learning-qdrant
```

`.env` 需要包含：

```properties
EMBEDDING_API_KEY=百炼业务空间Key
EMBEDDING_BASE_URL=https://你的WorkspaceId.cn-beijing.maas.aliyuncs.com/compatible-mode
EMBEDDING_MODEL=qwen3.7-text-embedding
QDRANT_HOST=localhost
QDRANT_GRPC_PORT=6334
QDRANT_REST_PORT=6333
QDRANT_COLLECTION=lol_knowledge
```

Qdrant 控制台：<http://localhost:6333/dashboard>。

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

运行状态与监控：

- `GET /livez`：进程存活探针。
- `GET /readyz`：数据库、AI 配置、Qdrant 和 MCP 配置就绪探针。
- `GET /actuator/prometheus`：Prometheus 指标。
- 所有 HTTP 响应返回 `X-Request-ID`；客户端传入合法值时会沿用，否则自动生成。
- Prometheus 告警规则位于 `ops/prometheus/alerts.yml`。

- `GET /api/agents`：读取 Agent 列表。
- `POST /api/agents`：创建 Agent。
- `GET /api/agents?agentId={agentId}`：读取 Agent 详情。
- `PUT /api/agents?agentId={agentId}`：更新 Agent 基础配置。
- `PATCH /api/agents/status?agentId={agentId}`：启用或停用 Agent。
- `DELETE /api/agents?agentId={agentId}`：删除无关联数据的非默认 Agent。
- `GET /api/assistant/models`：读取 Agent 编辑器可选择的文本模型目录。
- `GET /api/tools`：读取 Agent 编辑器可绑定的完整工具目录。
- `GET /api/skills`：读取可复用的 Skill 目录。
- `POST /api/skills`：创建 Skill。
- `GET /api/skills?skillId={skillId}`：读取 Skill 详情。
- `PUT /api/skills?skillId={skillId}`：更新 Skill。
- `PATCH /api/skills/status?skillId={skillId}`：启用或停用 Skill。
- `DELETE /api/skills?skillId={skillId}`：删除尚未绑定 Agent 的 Skill。
- `GET /api/skills/invocations?skillId={skillId}`：读取 Skill 最近 200 条调用记录。

Skill 以 `activate_skill_*` 工具按需暴露给模型，初始系统提示只包含激活规则，不包含完整 Skill 指令。模型实际激活后才加载指令并创建调用记录；Skill 可配置意图示例、必需本地工具和必需 MCP 服务，Agent 绑定时会校验依赖完整性。
- `GET /api/agents/status?agentId={agentId}`：查看 Agent 的 provider、模型名和配置状态。
- `POST /api/agents/messages?agentId={agentId}`：向指定 Agent 发送消息，返回 `text/event-stream`。
- `POST /api/agents/messages/cancel?agentId={agentId}&sessionId={sessionId}&taskId={taskId}`：终止指定回答及上游模型流。
- `GET /api/agents/sessions?agentId={agentId}&page={page}&pageSize=20`：分页读取指定 Agent 的历史会话标题。
- `GET /api/agents/sessions/messages?agentId={agentId}&sessionId={sessionId}`：读取指定 Agent 的会话消息。
- `DELETE /api/agents/sessions?agentId={agentId}&sessionId={sessionId}`：删除指定 Agent 的会话及关联记录。
- `GET /api/agents/tools?agentId={agentId}`：读取指定 Agent 当前可用的工具。
- `GET /api/evaluations/runs?agentId={agentId}&page=1&pageSize=20`：分页读取指定 Agent 的运行追踪记录。
- `GET /api/evaluations/runs?agentId={agentId}&runId={runId}`：读取指定 Agent 的运行追踪详情。
- `GET /api/quality-evaluations/datasets`：读取版本化质量评测测试集。
- `POST /api/quality-evaluations/datasets`：创建测试集及首个版本。
- `PUT /api/quality-evaluations/datasets?datasetId={id}`：基于编辑结果创建不可变的新版本。
- `POST /api/quality-evaluations/experiments`：提交 Agent 质量评测批次。
- `GET /api/quality-evaluations/experiments?agentId={agentId}`：读取指定 Agent 的评测批次。

质量评测批次使用提交时的 Agent 配置快照和固定测试集版本执行。确定性评分支持期望答案、参考事实、包含/禁止内容、正则、耗时、Token、必需/禁止工具、最少引用数和 JSON 有效性；每条用例会关联完整运行追踪。批次状态持久化在数据库中，应用重启后会恢复未完成任务。
- `GET /api/knowledge-bases`：读取知识库列表。
- `POST /api/knowledge-bases`：创建知识库。
- `GET /api/knowledge-bases/documents?knowledgeBaseId={id}`：读取知识文档及处理状态。
- `POST /api/knowledge-bases/documents?knowledgeBaseId={id}`：上传文档并异步建立索引。
- `GET /api/knowledge-bases/documents/content?knowledgeBaseId={id}&documentId={documentId}`：以内联方式预览原始文档。
- `GET /api/knowledge-bases/documents/preview-text?knowledgeBaseId={id}&documentId={documentId}`：读取 DOCX 提取后的正文预览。
- `POST /api/knowledge-bases/search?knowledgeBaseId={id}`：测试语义检索。
- `POST /api/knowledge-bases/documents/reindex?knowledgeBaseId={id}&documentId={documentId}`：重新索引文档。
- `DELETE /api/knowledge-bases/documents?knowledgeBaseId={id}&documentId={documentId}`：删除文档和向量。

每次会话使用一个 `sessionId`，每轮用户问题与助手回答共享一个 `taskId`。新 ID 使用 22 位 Base64URL 编码的 128-bit 随机值，并由数据库唯一索引最终防重。对话首页会展示历史会话，选择后可加载原消息并携带完整上下文继续对话。

流事件类型：

- `message.delta`：回答增量。
- `message.usage`：本轮累计 Token 用量。
- `message.reasoning`：安全的回答依据摘要与执行指标，不包含模型隐藏推理。
- `tool.started`：工具开始执行。
- `tool.completed`：工具执行成功。
- `tool.failed`：工具执行失败。
- `citation`：知识库命中片段与来源。
- `message.completed`：回答结束。
- `error`：模型配置或调用失败。

可以发送“英雄联盟怎么玩，获胜条件是什么？”验证游戏概览工具，或发送“打野主要负责什么？”验证带参数的分路工具。`stub` 模式会执行真实工具并返回固定格式的本地回答；千问模式则由模型决定是否调用工具，并结合工具结果生成最终回答。对话页面会展示可展开的工具详情；重新打开历史会话时，工具参数、结果和耗时仍然可见。

## 验证

```bash
mvn test
cd frontend && npm run build
```
