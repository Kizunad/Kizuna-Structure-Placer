# Kizuna Structure Placer

拿着蓝图直接把原版结构方块存的 `.nbt` 放进世界的小模组。生存模式从玩家自己身上和附近容器里扣方块，创造模式不扣。

Fabric · Minecraft 26.2 · Java 25 · MIT · `0.1.0-SNAPSHOT`，尚未发布正式版本。

- **两种匹配模式。** 准确模式只认 NBT 里的那种方块；石头模式把同一形状的石头类（整块、楼梯、台阶、墙）、木头类互相顶替，
  朝向、半砖位置照抄。分组用方块标签 `structure_placer:stone/*`、`structure_placer:wood/*`，配置文件还能再加减。
- **料从哪来，按顺序扣：** 背包（主背包 → 快捷栏 → 副手）→ BS3D 身上的容器 → 身上的潜影盒和收纳袋 →
  附近容器 → 附近容器里的潜影盒和收纳袋。收纳袋套收纳袋也会往里找（最多 16 层、一次最多看 4096 个物品栈）。
- 只用玩家自己本来就能打开的容器：上锁的、被挡住开不了的、还没开过的战利品箱、出生点保护范围内的都不碰。
  BS3D 容器的改动一律走 BS3D 的 `InventoryAccess.rewriteStored`，容器 UUID 和格位不变。
- 已经放对的格跳过；被别的方块占着的格不拆、不扣料，列在结果里。料不够时先放能放的，缺的列在聊天里。
- 放置在服务端按 tick 分批做，每 tick 默认 16 格；玩家走远或区块卸载就暂停，回来接着放，下线就结束。
- 客户端：准星处的半透明虚影、被挡格红框、HUD 提示；选择页按名字搜结构，确认页列出每种料要多少、现有多少、
  从哪扣，缺的标红。

![选择页](docs/images/select_screen.png)

![虚影和被挡格](docs/images/ghost_lv2.png)

![确认页](docs/images/confirm_shortage.png)

![聊天里的结果](docs/images/report_chat.png)

![石头模式放好的 lv2](docs/images/placed_lv2.png)

截图来自真实 Fabric 客户端（`client/src/clienttest`），装着整套模组。

文档在 [docs/wiki](docs/wiki/Home.md)。

依赖 [Backpack and Storage 3D](https://github.com/Kizunad/backpack-and-storage-3D)（它又依赖
[Inventory UI Framework](https://github.com/Kizunad/Kizuna-Inventory-UI-Framework)），必须安装，不提供缺失时的退化分支。
