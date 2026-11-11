# 验证记录

## 2026-11-11：第一版

环境：Minecraft 26.2、Java 25、Fabric Loader 0.20.1、Fabric API 0.161.0+26.2，配套 BS3D 为同日加了
`InventoryAccess.rewriteStored` 的源码。

**JUnit 45 项**（`test build`）：用量表、匹配分组、分配器、扣料改写（收纳袋、潜影盒只减不增，顺序和选中项不变）、
网络消息与物品组件编解码、语言文件键齐全等。

**GameTest 18 项**（`:server:runGametest`，运行器报 19 个必需测试全过，多出的是原版自带的 `minecraft:always_pass`）。
测试用真正登录的 ServerPlayer，结构用用户的三个酿造台 NBT（lv1 5×5×5、lv2 11×7×11、lv3 15×15×14 共 588 块）：

| 测试类 | 测试 | 验证什么 |
| --- | --- | --- |
| `PlacementGameTest` | `exactLv1FromInventory` | 准确模式从背包扣料放 lv1，背包扣到正好空 |
| | `stoneLv1WithCobblestone` | 石头模式全用圆石系顶替，形状照抄，料正好扣完 |
| | `partialListsShortage` | 料不够先放能放的，缺的格数和种类对 |
| | `fourRotations` | 四个朝向放出来都和结构一致 |
| | `blockedCellsKept` | 被占格不拆、不扣料 |
| | `creativeConsumesNothing` | 创造模式不扣料 |
| | `resumeSkipsPlaced` | 补料后接着放，已放对的格不再扣 |
| `SourceGameTest` | `nearbyChestOnly` | 半径外、上锁、被挡、没开过的战利品箱都不碰 |
| | `bs3dWornContainer` | 从 BS3D 穿戴容器扣料，UUID 和格位不变 |
| | `shulkerInsideBs3d` | BS3D 容器里的潜影盒也能扣 |
| | `sourceOrder` | 按层扣：前三层正好扣完时附近容器不动 |
| | `bundleSources` | 收纳袋套收纳袋，在背包、BS3D、潜影盒、附近箱子里都能扣 |
| `JobGameTest` | `dropMaterialsMidJob` | lv3 放到一半把料丢地上，放下的格数等于剩下的料 |
| | `waterBuckets` | lv3 转 90° 多 tick 放置，8 桶水扣完还回 8 个空桶 |
| | `fireWearsFlintAndSteel` | 火扣打火石耐久，没有打火石扣火焰弹 |
| | `pauseAndLogout` | 走远暂停、回来接着放、下线结束 |
| | `boxDepthLimit` | 收纳袋套 16 层找得到，17 层找不到 |
| | `visitLimit` | 超过 4096 个物品栈停止查找并提示 |

**真实客户端截图**（`:client:runClientGametest`，1280×960，装整套模组含 Brewing）：选择页、虚影和被挡格、缺料确认页、
聊天结果、创造放 lv1（Brewing 的铜釜和营火是真方块）、石头模式放 lv1 和 lv2。截图暴露了两处正式代码问题，已修：

- 蓝图右键的连按判断用 `now - lastUse`，初值 `Long.MIN_VALUE` 让减法溢出，右键一直被当成连按吞掉；
- 选择页的结构列表晚于界面到达时，丢了蓝图里已选的结构。

WSLg 下客户端退出时 JVM 在本地库里崩溃（SIGSEGV），任务退出码为 1；截图在崩溃前已经写完，不受影响。

**BS3D 与相邻附属**：BS3D `test build` 通过（171 项，含 `rewriteStored` 的新测试）；Weights 39、Gear 5、Pocket 12、
Vanilla 5 项 `test` 通过。

已知限制：

- 结构超过 `max_template_blocks` 时，选择页一直显示「读取中」；
- 打火石直接扣耐久，不算耐久附魔；
- 放失败的格退料时，扣掉的打火石耐久退不回去。
