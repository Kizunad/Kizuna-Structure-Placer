# 配置与取料规则

## 配置文件

服务端配置在 `config/structure_placer.toml`，第一次启动生成，所有键都是注释掉的默认值。改完执行 `/reload` 生效。

| 键 | 默认 | 范围 | 作用 |
| --- | --- | --- | --- |
| `matching.default_mode` | `stone` | `exact` / `stone` | 新蓝图的匹配模式 |
| `matching.stone_groups.add` | 空 | 组名 → 方块列表 | 在标签之外往某组加方块 |
| `matching.stone_groups.remove` | 空 | 组名 → 方块列表 | 从某组去掉方块 |
| `sources.nearby_radius` | 8 | 0..16 | 从多远的附近容器取料；0 表示不找 |
| `placement.blocks_per_tick` | 16 | 1..256 | 每 tick 最多放几格 |
| `placement.max_distance` | 48 | 8..128 | 锚点和放置中玩家离结构的最远距离 |
| `placement.pause_timeout_seconds` | 60 | 10..600 | 暂停超过这么久就结束 |
| `placement.max_template_blocks` | 32768 | | 结构非空气方块数上限，超过的不读 |
| `client.ghost_alpha` | 0.45 | 0.1..1.0 | 虚影透明度，只在客户端本地生效 |
| `client.preview_reach` | 32 | 4..128 | 准星多远以内显示虚影，不超过服务端的 `max_distance` |

组名：`stone_full stone_stairs stone_slabs stone_walls wood_full wood_stairs wood_slabs wood_fences wood_fence_gates`。

## 匹配模式

- **准确**：只认结构里的那种方块。
- **石头**：同一组里的方块互相顶替，形状相关的方块状态（朝向、半砖位置、楼梯形状、含水）照抄。组由方块标签
  `structure_placer:stone/full|stairs|slabs|walls` 和 `structure_placer:wood/full|stairs|slabs|fences|fence_gates`
  定，再按上面的配置加减。先用结构里的原方块；不够时用这一处之前选过的替代品，保证同一面墙用同一种；再不够才重新挑：
  方块状态属性都对得上的优先，其次身上现有最多的，最后按注册 ID。

## 每格用多少料

大多数方块一格一个对应物品。特殊的：双层台阶两个；蜡烛、海龟蛋等按方块状态里的数量；门、床、高花的另一半不另扣；
水源和岩浆源扣一个对应的桶、还回空桶；装满的炼药锅扣炼药锅加一桶；作物按种子种下（长成的放成刚种的）；火扣打火石
一点耐久或一个火焰弹；流动的液体、活塞头这类不放。含水的方块另扣一桶水、还回空桶，没有水桶照样放方块，只是不含水；
格子里本来就是水源的不用扣。

生存模式不放 `structure_placer:survival_forbidden` 标签里的方块：基岩、屏障、光源方块、结构方块、命令方块、刷怪笼、
传送门、强化深板岩、虫蚀石等。

## 取料顺序

前一层不够才去下一层：

1. 玩家原版格：主背包 → 快捷栏 → 副手。
2. BS3D 随身容器，以及里面嵌套的子容器。
3. 前两层里的潜影盒和收纳袋，包括收纳袋套收纳袋。
4. 附近容器格子里直接放着的东西。
5. 附近容器里的潜影盒和收纳袋。

收纳袋套收纳袋最多往里找 16 层；一次清点最多看 4096 个物品栈，超过的不看，确认页会提示。地上的 BS3D 背包和末影箱
不当来源。潜影盒和收纳袋的内容只减不增：扣光的项删掉，其余项、顺序和收纳袋选中项都不变。

## 附近容器

只有 `structure_placer:source_containers` 标签里的方块算附近容器，默认是箱子、陷阱箱、铜箱子、木桶、潜影盒，
数据包可以改。一个容器要同时满足下面几条才用：

- 在 `nearby_radius` 以内，所在区块已加载；
- 玩家在这里能交互（出生点保护、其他模组的领地保护都算）；
- 没上锁，或者玩家拿着对的钥匙；
- 箱子上方没被挡住、潜影盒开口没被挡住，也就是玩家自己能打开；
- 不是还没开过的战利品箱。

BS3D 容器的改动一律通过 BS3D 的 `InventoryAccess.rewriteStored`：整笔检查过才生效，容器 UUID 和格位不变。
