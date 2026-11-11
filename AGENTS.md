# 仓库协作约定

- 公共 MIT 小模组，只管把结构 `.nbt` 放进世界、从玩家能用的地方扣料；库存和容器树复用 BS3D。
- 硬依赖 BS3D 与 Inventory UI Framework，两端安装一致，不写缺失依赖分支。
- 简体中文交流、文档与方法内部意图注释；公开标识符使用英文。
- Java 代码形状遵守 `~/.codex/AGENTS.md`。
- 改 BS3D 容器只走 BS3D 公开接口（`InventoryAccess`），正式代码不直接写 BS3D 存档；测试夹具可以直接摆前置状态。
- 客户端只发请求，服务端重新检查后才放置、扣料。
- 原版命令优先；自定义命令都要能 Tab 补全；物品放在本模组自己的创造页。
- 测试夹具只放 `server/src/gametest` 与 `client/src/clienttest`，不进入生产 JAR；文档源为 `docs/wiki/`。
- Gradle 一律 `flock /tmp/kizuna-gradle.lock ./gradlew --no-daemon ...`。
- 保留已有修改，不提交、不推送；交付执行 test build、runGametest、runClientGametest 及 diff --check。
