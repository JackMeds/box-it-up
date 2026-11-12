# S0-SCAFFOLD 开工卡
- DoD: `./gradlew compileJava compileGametestJava compileCompatTestJava --no-daemon` 退出码 0；§3 目录骨架；git init（不 commit）
- 允许路径: .gitignore settings.gradle build.gradle gradle.properties gradlew* gradle/wrapper/** META-INF/neoforge.mods.toml pack.mcmeta FreezeFactory.java 空包目录 docs/IDEAS.md progress/S0-SCAFFOLD*
- 规格: PLAN §0.2, §3, §5.2 S0-SCAFFOLD
- 预算: 40m

## 结果（已完成，未 commit）
- ModDevGradle `net.neoforged.moddev` 2.0.148（Maven release，MDK-26.3-ModDevGradle 同款）；Gradle 9.2.1；NeoForge 26.3.0.102；Jade 26.3.5+neoforge（`maven.modrinth:jade:26.3.5+neoforge`，Modrinth version_id dVB8U7Td）
- 编译：`./gradlew compileJava compileGametestJava compileCompatTestJava --no-daemon` 退出码 0（首次 8m，含反编译；后续增量快）
- MC+NeoForge 合并反编译源码 jar（含 net.minecraft.* 与 net.neoforged.*）：`build/moddev/artifacts/minecraft-patched-26.3.0.102-sources.jar`
- NeoForge 源码 jar：`~/.gradle/caches/modules-2/files-2.1/net.neoforged/neoforge/26.3.0.102/5e295b7158b723fe9ef141ecde8384da47148396/neoforge-26.3.0.102-sources.jar`
- Jade 二进制 jar：`~/.gradle/caches/modules-2/files-2.1/maven.modrinth/jade/26.3.5+neoforge/add5199928930724adbe6f9dfaaf646bd1027294/jade-26.3.5+neoforge.jar`；Jade sources jar 未入缓存，Modrinth 版本 dVB8U7Td 文件列表含 `Jade-mc26.3-NeoForge-26.3.5-sources.jar`，anchors 需自行下载
- 备注：neoforge.mods.toml 为静态文件（无模板）；compatGameTestServer 仅骨架（外部 mods 目录注入方式留给 COMPAT-TESTS）；gametest/compatTest 源集目前无源码（NO-SOURCE）。
