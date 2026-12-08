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
