# Java 后端学习项目

这是贯穿整个学习路线的练习项目。第一课暂时不使用 Spring Boot，只关注 Java、编译、运行和测试。

## 第一课结构

```text
src/main/java/com/example/lesson01/
├── Main.java        程序入口
├── Task.java        任务类
└── TaskStatus.java  任务状态枚举

src/test/java/com/example/lesson01/
└── TaskTest.java    单元测试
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

```bash
mvn test
mvn compile exec:java
```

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
