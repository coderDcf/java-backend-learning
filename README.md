# Java 后端学习项目

这是贯穿整个学习路线的练习项目，包含 Java 基础练习和一个可通过 HTTP 调用的 Spring Boot 任务接口。

## 第一课结构

```text
src/main/java/com/example/lesson01/
├── TaskApplication.java  Spring Boot 启动入口
├── cli/                  命令行示例
├── domain/               任务、状态、优先级和统计模型
├── service/              任务业务逻辑
└── web/                  REST 接口、请求响应和异常处理

src/test/java/com/example/lesson01/
├── domain/               领域模型测试
├── service/              业务逻辑测试
└── web/                  REST 接口测试
```

## 使用 JDK 21

在当前终端执行：

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
export PATH="/opt/homebrew/opt/openjdk@21/bin:$PATH"
```

验证环境：

```bash
java -version
javac -version
mvn -version
```

## 运行

启动 HTTP 服务：

```bash
mvn spring-boot:run
```

启动 React + TypeScript 前端（另开一个终端）：

```bash
cd frontend
npm install
npm run dev
```

浏览器访问 `http://localhost:5173`。开发服务器会将 `/api` 请求代理到运行在 `8080` 端口的后端。

运行原来的命令行示例：

```bash
mvn compile exec:java
```

运行测试：

```bash
mvn test
```

## Postman 创建任务

- Method: `POST`
- URL: `http://localhost:8080/api/tasks`
- Header: `Content-Type: application/json`
- Body 选择 `raw` 和 `JSON`：

```json
{
  "title": "学习 Spring Boot",
  "description": "使用 Postman 调用创建任务接口"
}
```

创建成功返回 HTTP `201 Created`。任务目前保存在内存中，服务重启后会清空。

## 第一课练习

1. 给 `Task` 增加一个 `description` 字段。
2. 增加 `getDescription()` 方法。
3. 在 `Main` 中输出任务描述。
4. 增加测试，验证新任务的初始状态是 `TODO`。
5. 增加任务列表类
    - 新建 TaskManager
    - 支持添加任务
    - 支持根据标题查找任务
    - 不允许添加标题重复的任务

6. 按状态筛选任务
    - 在 TaskManager 中增加 findByStatus(TaskStatus status)
    - 返回所有符合状态的任务
    - 没有匹配任务时返回空列表，而不是 null

7. 生成任务统计信息
    - 统计任务总数、待办数、进行中数量和已完成数量
    - 可以先在 Main 中打印统计结果
