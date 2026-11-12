# Track B — 稳态差分采样、守恒防作弊与 26.3 事务黑盒
- **DoD**: `JAVA_HOME=/home/jackmeds/.local/jdks/jdk-25 scripts/accept.sh B` 退出码 0（`profiling_*` 全绿）。
- **允许路径**: `src/main/java/dev/jackmeds/freezefactory/profiling/**`, `docs/API_ANCHORS.md`（仅末尾追加）, `docs/IDEAS.md`, `progress/B.md`, `progress/B-trace.md`
- **规格条目号**: `docs/PLAN.md` §2.5 (§2.5.1–§2.5.5), §5.2, §5.3, §7 | **预算**: 150m
- [04:28] §2.5.1 done → `profiling/PortBlockEntity.java:38-301`
- [04:33] §2.5.2-§2.5.3 done → `profiling/SamplingServiceImpl.java:32-153`
- [04:38] §2.5.4 done → `profiling/SamplingSessionImpl.java:60-226`
- [04:42] §2.5.5 done → `profiling/BlackBoxExecutorImpl.java:44-162`
- [04:44] §2.5 services done → `profiling/ProfilingBootstrap.java:13-35`
