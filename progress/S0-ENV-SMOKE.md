# S0-ENV-SMOKE (已完成)
- JDK21 -> ~/.local/jdks/jdk-21；gradle.properties 追加 installations.paths
- smoke-client.sh: setsid + </dev/null、mesa/lavapipe 环境、xvfb GLX、options.txt onboardAccessibility:false
- compat-mods.conf 8 项；run/compat-jars 13 jar 均 unzip -tq 通过
- downloadAssets 已预拉取；smoke-client OK；selftest 80/80
