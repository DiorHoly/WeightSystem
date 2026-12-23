# 变更日志

## 1.3.0-neoforge（Minecraft 1.21.1 / NeoForge 21.1.176）——当前

将 1.20.1 Forge 的 1.3.0 功能移植到 **Minecraft 1.21.1 / NeoForge 21.1.x**。1.3.0 的全部功能仍然适用，以下是 1.21.1 移植相关的变化：

### 1.21.1 API 迁移
- 模组入口改用 NeoForge 的 `@Mod` 构造注入（`IEventBus`、`ModContainer`）；注册表使用 NeoForge `DeferredRegister`（`Registries.ATTRIBUTE`）；通过 `EntityAttributeModificationEvent` 为玩家附加 `weight:max_carry_weight` 属性。
- 注册表：`BuiltInRegistries.ITEM` 取代 `ForgeRegistries.ITEMS`；`net.neoforged.fml.ModList` 取代 Forge 的 `ModList`。
- 能力：`ItemStack.getCapability(Capabilities.ItemHandler.ITEM)` 取代 `ForgeCapabilities.ITEM_HANDLER` + `LazyOptional`（直接返回处理器或 `null`）。
- 移速惩罚：`AttributeModifier` 改用 `ResourceLocation` id 与 `ADD_MULTIPLIED_TOTAL`（1.21.1 操作符名）；用 `addTransientModifier` 施加、按 id 移除。
-  Tick：`PlayerTickEvent.Post` 取代 `LivingEvent.LivingTickEvent`；客户端按键用 `ClientTickEvent.Post`。
- 网络：`CustomPacketPayload` + `StreamCodec` + `RegisterPayloadHandlersEvent` / `PayloadRegistrar` 取代 `SimpleChannel` / `IMessage`。
- 附魔改为数据驱动：`weight_lifting`、`powerless`、`overwhelming_strength` 定义在 `data/weight/enchantment/` 的数据包 JSON 中；其附魔台可获取性 / 宝藏 / 诅咒属性通过 `data/minecraft/tags/enchantment/` 标签文件（non_treasure、treasure、curse、on_random_loot、tradeable）实现。
- 附魔等级通过 `ItemStack.getEnchantmentLevel(Holder<Enchantment>)` 读取（从所在维度的 `registryAccess()` 解析 Holder）。
- 客户端界面：`ExtendedSlider` 取代 `ForgeSlider`；`RenderGuiEvent.Post` / `ScreenEvent.Render.Post` / `RegisterKeyMappingsEvent` 迁至 NeoForge 包；`Screen.renderBackground` 现在需要 `(GuiGraphics, int, int, float)` 参数。
- TaCZ 1.21.1：枪械 / 弹药 / 配件的 ID 从 `minecraft:custom_data` 组件读取（`CustomData.copyTag()`），不再是旧版物品 NBT 标签。
- 1.21.1 背包兼容：Curios **9.x**（`CuriosApi.getCuriosInventory` → `Optional<ICuriosItemHandler>`，`getEquippedCurios()` → NeoForge `IItemHandlerModifiable`）；旅行者背包 10.x（`BackpackWrapper.fromStack` / `getStorage` / `getTools` / `getUpgrades`）；精妙背包 1.21.1 通过 `BackpackWrapper.fromStack(stack)` → `IStorageWrapper.getUpgradeHandler()` 读取升级槽（1.21.1 已无 `CapabilityBackpackWrapper`）。
- 元数据：`META-INF/neoforge.mods.toml`（`loaderVersion="[4,)"`，`neoforge` 依赖 `[21.1.0,)`，`minecraft` `[1.21.1, 1.22)`），`pack.mcmeta` pack_format 34，Java 21 工具链，ModDevGradle 2.0.91。
### 修复（1.21.1）
- **负重同步包编码修复**：完整权重表的 JSON（约 44 KB）超过 `FriendlyByteBuf.writeUtf` 的 32767 字符上限，客户端进服时会报 `Failed to encode packet 'clientbound/minecraft:custom_payload'` 并断开。`WeightPacket` 改为用带长度前缀的 UTF-8 字节数组（`writeByteArray` / `readByteArray`）发送；已用真实 1.21.1 `FriendlyByteBuf` 做过往返测试（1394 条、43964 字节，解码后完全一致）。
## 1.3.0（当前）
### 饰品栏（Curios）兼容深化
- 饰品栏全部装备槽（含隐藏槽）中的饰品计入负重（沿用 `count_curios_items` 开关，默认开启）
- `getEquippedCurios()` 不可用时自动回退到 `getCurios() → ICurioStacksHandler.getStacks()` 逐槽读取，兼容更广的 Curios 5.x 小版本
- 新增 `/weight compat` 自检命令：显示 Curios / 旅行者背包 / 精妙背包 / TaCZ 的启用状态与饰品/背包数量
- `/weight query` 升级为**负重分项明细**：物品栏 / 饰品栏（件数）/ 背包内容 / 附魔修正 / 是否穿戴旅行者背包

### 精妙背包（Sophisticated Backpacks）专用兼容
- 存储槽走通用 ITEM_HANDLER 能力（已核实 SB 的 ITEM_HANDLER 仅返回存储槽）
- 新增 `CapabilityBackpackWrapper → getUpgradeHandler()` 专用通道，把**已安装的升级件**也计入背包内容物（权重来自 backpacks.json，升级件 0.4 kg）
- 物品栏 / Curios 背槽穿戴两种情况均生效

### 旅行者背包（Traveler's Backpack）专用兼容
- 新增官方 `BackpackWrapper.fromStack(stack)` 专用通道：读取 **储物槽 + 工具槽 + 升级槽**（通用 ITEM_HANDLER 只能读到储物槽）
- 通道不可用时自动回退到通用 ITEM_HANDLER 读取
- 穿戴在 Curios 背槽与放在物品栏中均生效；嵌套背包继续递归计重

### 修复
- 修复 `isBackpack()` 按完整物品 ID 做子串匹配的误判：`travelersbackpack` 命名空间本身含 "backpack"，
  导致 TB 的软管、升级件、睡袋等非背包物品全部被当成背包（错误显示折算比例/内容物提示）。
  现改为按「物品路径名 + 容器能力」判断，并排除 sleeping_bag
- 工具提示：背包物品即使重量为 0 也会显示折算比例与内容物信息
- 主配置新增 `count_backpack_upgrade_items` 开关（默认 true）：是否把背包升级件计入内容物

## 1.2.0
### TaCZ 最新版适配（1.2.0-hotfix，兼容 1.1.x）
- 适配 TaCZ 1.2.0 新增内容：
  - 枪械 47 → **70 把**（新增 AK-12、AK-74M、H.C.A.R.、MCX Spear LT、MK18、QR-24、URGI、SVD、MRAD、HM50B、M1897、PKM、TEC-9、MP7A1、HK MK23、M9A4、Rhino 357、Taurus 500/943、LoneTrail、M1866、SCAR MK20、Kar98 等 23 把）
  - 弹药 21 → **25 种**（新增 .22 WMR、.300 BLK、.500 MAG、7.92×57）
  - 配件 96 → **128 种**（新增瞄具、枪托、枪口、握把、激光、OEM 外观件等 32 种）
  - 新增方块物品重量：枪架、发光枪架、弹药储存箱（普通/金/钻石）、枪械展示柜
  - 新增「精确射手步枪(DMR)」类别（按 20 计重）
- 泛化 TACZ 子ID 识别：除核心物品外，任何带 `GunId` 的 TaCZ 物品都会按枪械 ID 查表，兼容未来新增枪械物品
- 特判 `tacz:ammo_box`（带 AmmoId 的容器物品），避免误按单发弹药计重
- 全部数值可在 `config/weight/custom_items_weight.json` 中覆盖

### 背包类模组兼容
- **Curios 装备栏扫描**：玩家装备在 Curios 槽位（含背槽 back）中的物品现在计入负重；未安装 Curios 时完全无影响（纯反射按需访问，无硬依赖）
- 穿戴在 Curios 背槽中的 **Traveler's Backpack / Sophisticated Backpacks / Backpacked** 背包内容物通过物品堆 `ITEM_HANDLER` 能力读取并递归计重
- 新增内置 `backpacks.json` 默认重量表，覆盖：
  - Sophisticated Backpacks（6 种背包 + 升级件 + 睡袋）
  - Traveler's Backpack（45 种背包 + 16 种睡袋 + 升级件/软管等）
  - Useful Backpacks（小/中/大/末影箱背包 + 过滤件）
  - Backpacked（背包、解锁令牌）
  - Simply Backpacks（5 档背包）
- 修正 `backpack_ratios.json`：Sophisticated Backpacks 的背包 ID 从错误的 `basic_backpack` 改为真实的 `backpack`，并补齐铜背包；新增加 Traveler's Backpack / Useful Backpacks / Backpacked / Simply Backpacks 的折算比例
- 主配置新增 `count_curios_items` 开关（默认 true），可关闭 Curios 装备栏计重

## 1.1.0
### TaCZ 联动修复与完善
- 修复 TaCZ 重量配置键错误：旧配置使用翻译键（如 `tacz.gun.ak47.name`），永远无法匹配物品；现改为真实 ID 键：
  - 枪械按 NBT `GunId` 查表（如 `tacz:ak47`）
  - 弹药按 NBT `AmmoId` 查表（如 `tacz:556x45`）
  - 配件按 NBT `AttachmentId` 查表（如 `tacz:extended_mag_1`）
- 内置 `tacz_defaults.json` 重写，覆盖 TaCZ 1.1.7 全部 47 把枪、21 种弹药、96 种配件
- 修复 TaCZ 物品重量重复计算（物品基础重量 + 枪械重量叠加）的问题
- 未收录枪械/弹药/配件使用可配置的兜底重量

### 性能优化
- 负重计算按「玩家 + 游戏刻」缓存，同一 tick 内多次调用（移速惩罚、HUD、指令）只计算一次
- 移速惩罚仅在乘数实际变化时增删修饰符，不再每 tick 抖动属性（避免反复向客户端同步）
- 修饰符改为瞬时（addTransientModifier），不写入玩家存档
- 背包递归计算增加深度上限，防止异常结构导致死循环
- 移除每物品的 debug 日志输出

### 新功能
- 新增服务器 → 客户端负重状态同步包：HUD 优先显示服务器权威数据，与移速惩罚保持一致
- HUD 新增进度条（可在设置界面开关）
- 打开任意容器界面（箱子/背包等）时，左上角显示当前负重
- 新增 `/weight query [player]` 查询当前负重
- 新增 `/weight get <item>` 查询物品当前重量
- 新增 `/weight reload` 重载全部配置
- 新增 `/weight ratio list`、`/weight ratio reset`
- 新增 `/weight speed enable|disable` 开关移速惩罚
- `/weight set` 补全支持 TaCZ 枪械/弹药/配件 ID
- 新增主配置 `config/weight/main.json`：兜底重量、兜底背包比例、基础最大负重、移速惩罚总开关
- 移速惩罚配置新增 `enabled` 开关

### 修复
- 修复 HUD 翻译键缺少格式参数导致只显示「总负重」文字的问题
- 修复 HUD 最大负重为 0 时的除零问题
- 修复 `weight max` 指令参数上限与属性上限不一致（属性上限 1000 → 100000）
- 修复配置文件保存策略：仅保存用户自定义覆盖，不再全量导出
- 网络协议升级至 2.0（新增状态同步包）
