# 安装与构建

需要 Minecraft 26.2、Java 25、Fabric Loader 0.20.1、Fabric API 0.161.0+26.2，以及同一批源码构建的
Inventory UI Framework 与 BS3D。本模组用到 BS3D 的 `InventoryAccess.snapshot` 和 `InventoryAccess.rewriteStored`；
后者随本模组一起加进 BS3D，旧版 BS3D 没有。

构建要用相邻的 `Kizuna-Meridian-Mod-Framework`：`settings.gradle` 应用它的 `scripts/workspace.gradle`，版本号、
相邻仓库位置都从那里来，Inventory UI Framework 与 BS3D 以组合构建接入。在本仓库执行：

```bash
./gradlew -Dorg.gradle.java.home=/path/to/jdk25 test build
./gradlew :server:runGametest
./gradlew :client:runClientGametest
```

`runClientGametest` 开真实客户端截图，并按 Framework 的 `assembly.json` 把整套模组（含 Brewing）一起装上，
所以这些仓库要先各自构建出 JAR。截图在 `client/build/clienttest/<run>/screenshots/`，换一次目录名用
`-PplacerClientRun=<名字>`。

产物：

| 产物 | 用途 |
| --- | --- |
| `client/build/libs/kizuna-structure-placer-client-0.1.0-SNAPSHOT.jar` | 客户端、单机；含单机逻辑服务器 |
| `server/build/libs/kizuna-structure-placer-server-0.1.0-SNAPSHOT.jar` | 专用服务器；没有客户端渲染代码 |

同一个实例只装对应端的一份 JAR。服务器和客户端要同时安装：放置和扣料由服务器做，虚影和界面由客户端做。

## 卸载

模组不改存档结构。放置中的任务只在内存里，服务器关掉就结束；蓝图物品和合成表随模组一起消失，已经放下的方块留在世界里。
