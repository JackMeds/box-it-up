# S0-SCAFFOLD trace
- 版本锁 §0.2 → gradle.properties:10-13, build.gradle:2 (plugin), build.gradle:20 (Java 25)
- Jade compileOnly + localRuntime → build.gradle:repositories / dependencies
- gametest 源集 + gameTestServer run + FF_TEST_FILTER/ff.test.filter 转发 → build.gradle sourceSets / neoForge.runs.gameTestServer
- runClient 转发 FF_SMOKE/FF_EXPECT_JADE/freezefactory.smoke → build.gradle neoForge.runs.client
- compatTest 源集 + compatGameTestServer 骨架（FF_COMPAT_*）→ build.gradle
- §3 包目录骨架 → src/main/java/dev/jackmeds/freezefactory/**/.gitkeep, src/gametest, src/compatTest
- 入口类 → src/main/java/dev/jackmeds/freezefactory/FreezeFactory.java
- git init -b main，本地 user 已设，未 commit
