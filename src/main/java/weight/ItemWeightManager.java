package weight;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSyntaxException;
import com.google.gson.reflect.TypeToken;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.neoforged.fml.loading.FMLPaths;
import net.minecraft.core.registries.BuiltInRegistries;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Type;
import java.util.HashMap;
import java.util.Map;

/**
 * 物品重量与背包折算比例配置管理器。
 * 数据分三层：
 *  1. 内置默认（assets/weight/defaults/*.json，只读）
 *  2. 用户覆盖（config/weight/custom_items_weight.json、backpack_ratios.json）
 *  3. 运行时合并表（ITEM_WEIGHTS / BACKPACK_RATIOS，供计算与网络同步）
 * 仅用户覆盖部分会被写回配置文件，保持配置文件简洁。
 * 除物品注册名外，也支持任意字符串键（如 TaCZ 的枪械/弹药/配件ID）。
 */
public class ItemWeightManager {
    private static final File CONFIG_DIR = new File(FMLPaths.CONFIGDIR.get().toFile(), "weight");
    private static final File CUSTOM_CONFIG = new File(CONFIG_DIR, "custom_items_weight.json");
    private static final File CUSTOM_RATIO_CONFIG = new File(CONFIG_DIR, "backpack_ratios.json");

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type OBJECT_MAP_TYPE = new TypeToken<Map<String, Object>>() {}.getType();
    private static final Type WEIGHT_MAP_TYPE = new TypeToken<Map<String, Double>>() {}.getType();
    private static final Type RATIO_MAP_TYPE = new TypeToken<Map<String, Float>>() {}.getType();

    /** 合并后的物品重量（默认 + 自定义），用于计算与网络同步 */
    private static final Map<String, Double> ITEM_WEIGHTS = new HashMap<>();
    /** 内置默认重量 */
    private static final Map<String, Double> DEFAULT_WEIGHTS = new HashMap<>();
    /** 用户自定义覆盖，仅这部分会写回文件 */
    private static final Map<String, Double> CUSTOM_WEIGHTS = new HashMap<>();

    /** 合并后的背包折算比例 */
    private static final Map<String, Float> BACKPACK_RATIOS = new HashMap<>();
    private static final Map<String, Float> DEFAULT_RATIOS = new HashMap<>();
    private static final Map<String, Float> CUSTOM_RATIOS = new HashMap<>();

    public static void loadAll() {
        WeightMod.LOGGER.info("========== 开始加载负重模组配置 ==========");

        clearAll();

        if (!CONFIG_DIR.exists() && !CONFIG_DIR.mkdirs()) {
            WeightMod.LOGGER.error("无法创建配置目录：{}", CONFIG_DIR.getAbsolutePath());
        }

        loadBuiltinDefaults();
        loadBuiltinRatios();
        loadCustomConfig();
        loadCustomRatios();

        if (!CUSTOM_CONFIG.exists()) {
            saveCustomWeights();
            WeightMod.LOGGER.info("已创建空的自定义物品重量配置文件");
        }
        if (!CUSTOM_RATIO_CONFIG.exists()) {
            saveCustomRatios();
            WeightMod.LOGGER.info("已创建空的自定义背包比例配置文件");
        }

        WeightMod.LOGGER.info("物品重量配置加载完成：{} 条（内置默认 {} 条，自定义 {} 条）",
                ITEM_WEIGHTS.size(), DEFAULT_WEIGHTS.size(), CUSTOM_WEIGHTS.size());
        WeightMod.LOGGER.info("背包折算比例配置加载完成：{} 条", BACKPACK_RATIOS.size());
        WeightMod.LOGGER.info("========== 负重模组配置加载完成 ==========");
    }

    /** 重新加载全部配置（命令 /weight reload 使用） */
    public static void reload() {
        loadAll();
    }

    private static void clearAll() {
        ITEM_WEIGHTS.clear();
        DEFAULT_WEIGHTS.clear();
        CUSTOM_WEIGHTS.clear();
        BACKPACK_RATIOS.clear();
        DEFAULT_RATIOS.clear();
        CUSTOM_RATIOS.clear();
    }

    /** 按物品获取重量，未配置时返回主配置中的兜底重量 */
    public static double getWeight(Item item) {
        if (item == null || item == Items.AIR) return 0.0;
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(item);
        return key == null ? WeightMainConfig.INSTANCE.getFallbackWeight()
                : ITEM_WEIGHTS.getOrDefault(key.toString(), WeightMainConfig.INSTANCE.getFallbackWeight());
    }

    /** 按任意键精确查询重量（物品注册名或 TaCZ 枪械/弹药/配件ID等），不存在返回 null */
    public static Double getWeightExact(String key) {
        if (key == null || key.isEmpty()) return null;
        return ITEM_WEIGHTS.get(key);
    }

    public static double getDefaultWeight(Item item) {
        if (item == null || item == Items.AIR) return 0.0;
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(item);
        return key == null ? WeightMainConfig.INSTANCE.getFallbackWeight()
                : DEFAULT_WEIGHTS.getOrDefault(key.toString(), WeightMainConfig.INSTANCE.getFallbackWeight());
    }

    public static float getBackpackRatio(Item backpackItem) {
        if (backpackItem == null || backpackItem == Items.AIR) return WeightMainConfig.INSTANCE.getFallbackBackpackRatio();
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(backpackItem);
        return key == null ? WeightMainConfig.INSTANCE.getFallbackBackpackRatio()
                : BACKPACK_RATIOS.getOrDefault(key.toString(), WeightMainConfig.INSTANCE.getFallbackBackpackRatio());
    }

    /** 按任意键精确查询背包折算比例，不存在返回 null */
    public static Float getBackpackRatioExact(String key) {
        if (key == null || key.isEmpty()) return null;
        return BACKPACK_RATIOS.get(key);
    }

    public static void setBackpackRatio(String backpackId, float ratio) {
        ratio = Math.max(0.0f, Math.min(1.0f, ratio));
        CUSTOM_RATIOS.put(backpackId, ratio);
        BACKPACK_RATIOS.put(backpackId, ratio);
    }

    public static void resetBackpackRatio(String backpackId) {
        CUSTOM_RATIOS.remove(backpackId);
        Float def = DEFAULT_RATIOS.get(backpackId);
        if (def != null) {
            BACKPACK_RATIOS.put(backpackId, def);
        } else {
            BACKPACK_RATIOS.remove(backpackId);
        }
    }

    public static void setItemWeight(String itemId, double weight) {
        if (weight < 0) weight = 0;
        CUSTOM_WEIGHTS.put(itemId, weight);
        ITEM_WEIGHTS.put(itemId, weight);
    }

    public static void resetItemWeight(String itemId) {
        CUSTOM_WEIGHTS.remove(itemId);
        Double def = DEFAULT_WEIGHTS.get(itemId);
        if (def != null) {
            ITEM_WEIGHTS.put(itemId, def);
        } else {
            ITEM_WEIGHTS.remove(itemId);
        }
    }

    public static void resetAllWeights() {
        CUSTOM_WEIGHTS.clear();
        ITEM_WEIGHTS.clear();
        ITEM_WEIGHTS.putAll(DEFAULT_WEIGHTS);
        WeightMod.LOGGER.info("已重置所有物品重量为内置默认值");
    }

    public static Map<String, Double> getAllWeights() {
        return new HashMap<>(ITEM_WEIGHTS);
    }

    /** 内置默认重量表（供命令校验键是否有效使用） */
    public static Map<String, Double> getDefaultWeights() {
        return new HashMap<>(DEFAULT_WEIGHTS);
    }

    /** 客户端接收服务器同步时整体替换（仅客户端路径使用） */
    public static void setAllWeights(Map<String, Double> weights) {
        ITEM_WEIGHTS.clear();
        if (weights != null) {
            ITEM_WEIGHTS.putAll(weights);
        }
    }

    public static Map<String, Float> getAllRatios() {
        return new HashMap<>(BACKPACK_RATIOS);
    }

    public static void saveCustomWeights() {
        try {
            if (!CONFIG_DIR.exists() && !CONFIG_DIR.mkdirs()) {
                WeightMod.LOGGER.error("无法创建配置目录：{}", CONFIG_DIR.getAbsolutePath());
                return;
            }
            try (FileWriter writer = new FileWriter(CUSTOM_CONFIG)) {
                GSON.toJson(CUSTOM_WEIGHTS, writer);
            }
            WeightMod.LOGGER.info("自定义配置已保存：{}（{} 条）", CUSTOM_CONFIG.getAbsolutePath(), CUSTOM_WEIGHTS.size());
        } catch (Exception e) {
            WeightMod.LOGGER.error("保存配置失败", e);
        }
    }

    public static void saveCustomRatios() {
        try {
            if (!CONFIG_DIR.exists() && !CONFIG_DIR.mkdirs()) {
                WeightMod.LOGGER.error("无法创建配置目录：{}", CONFIG_DIR.getAbsolutePath());
                return;
            }
            try (FileWriter writer = new FileWriter(CUSTOM_RATIO_CONFIG)) {
                GSON.toJson(CUSTOM_RATIOS, writer);
            }
            WeightMod.LOGGER.info("背包折算比例配置已保存：{}（{} 条）", CUSTOM_RATIO_CONFIG.getAbsolutePath(), CUSTOM_RATIOS.size());
        } catch (Exception e) {
            WeightMod.LOGGER.error("保存背包折算比例配置失败", e);
        }
    }

    private static void loadBuiltinDefaults() {
        String[] defaultFiles = {"minecraft.json", "backpacks.json", "tacz_defaults.json"};
        for (String fileName : defaultFiles) {
            String resourcePath = "assets/weight/defaults/" + fileName;
            try (InputStream inputStream = openResource(resourcePath)) {
                if (inputStream == null) {
                    WeightMod.LOGGER.warn("内置配置文件不存在，跳过：{}", resourcePath);
                    continue;
                }
                try (InputStreamReader reader = new InputStreamReader(inputStream)) {
                    Map<String, Object> rawData = GSON.fromJson(reader, OBJECT_MAP_TYPE);
                    if (rawData != null && !rawData.isEmpty()) {
                        int count = 0;
                        for (Map.Entry<String, Object> entry : rawData.entrySet()) {
                            String id = entry.getKey();
                            Object value = entry.getValue();
                            // 严格过滤：跳过注释行键、非数值、负值
                            if (id != null && !id.startsWith("=") && value instanceof Number) {
                                double weight = ((Number) value).doubleValue();
                                if (weight >= 0) {
                                    ITEM_WEIGHTS.putIfAbsent(id, weight);
                                    DEFAULT_WEIGHTS.putIfAbsent(id, weight);
                                    count++;
                                }
                            }
                        }
                        WeightMod.LOGGER.info("成功加载内置配置文件：{}（{} 条有效数据）", fileName, count);
                    } else {
                        WeightMod.LOGGER.error("内置配置文件解析结果为空：{}", fileName);
                    }
                }
            } catch (JsonSyntaxException e) {
                WeightMod.LOGGER.error("内置配置文件JSON格式错误：{}", fileName, e);
            } catch (Exception e) {
                WeightMod.LOGGER.error("加载内置配置失败：{}", fileName, e);
            }
        }
    }

    private static void loadBuiltinRatios() {
        String resourcePath = "assets/weight/defaults/backpack_ratios.json";
        try (InputStream inputStream = openResource(resourcePath)) {
            if (inputStream == null) {
                WeightMod.LOGGER.warn("内置背包比例配置文件不存在：{}", resourcePath);
                return;
            }
            try (InputStreamReader reader = new InputStreamReader(inputStream)) {
                Map<String, Float> defaults = GSON.fromJson(reader, RATIO_MAP_TYPE);
                if (defaults != null) {
                    int count = 0;
                    for (Map.Entry<String, Float> entry : defaults.entrySet()) {
                        String id = entry.getKey();
                        Float ratio = entry.getValue();
                        if (id != null && !id.startsWith("=") && ratio != null && ratio >= 0 && ratio <= 1) {
                            BACKPACK_RATIOS.putIfAbsent(id, ratio);
                            DEFAULT_RATIOS.putIfAbsent(id, ratio);
                            count++;
                        }
                    }
                    WeightMod.LOGGER.info("成功加载内置背包比例配置：{}（{} 条）", resourcePath, count);
                }
            }
        } catch (Exception e) {
            WeightMod.LOGGER.warn("加载内置背包折算比例配置失败", e);
        }
    }

    private static void loadCustomConfig() {
        if (!CUSTOM_CONFIG.exists()) {
            WeightMod.LOGGER.info("自定义配置文件不存在，跳过加载：{}", CUSTOM_CONFIG.getAbsolutePath());
            return;
        }
        try (FileReader reader = new FileReader(CUSTOM_CONFIG)) {
            Map<String, Double> custom = GSON.fromJson(reader, WEIGHT_MAP_TYPE);
            if (custom != null) {
                int count = 0;
                for (Map.Entry<String, Double> entry : custom.entrySet()) {
                    if (entry.getKey() != null && !entry.getKey().startsWith("=")
                            && entry.getValue() != null && entry.getValue() >= 0) {
                        CUSTOM_WEIGHTS.put(entry.getKey(), entry.getValue());
                        ITEM_WEIGHTS.put(entry.getKey(), entry.getValue());
                        count++;
                    }
                }
                WeightMod.LOGGER.info("加载用户自定义配置：{} 条", count);
            }
        } catch (Exception e) {
            WeightMod.LOGGER.error("加载自定义配置失败", e);
        }
    }

    private static void loadCustomRatios() {
        if (!CUSTOM_RATIO_CONFIG.exists()) {
            return;
        }
        try (FileReader reader = new FileReader(CUSTOM_RATIO_CONFIG)) {
            Map<String, Float> custom = GSON.fromJson(reader, RATIO_MAP_TYPE);
            if (custom != null) {
                int count = 0;
                for (Map.Entry<String, Float> entry : custom.entrySet()) {
                    if (entry.getKey() != null && !entry.getKey().startsWith("=")
                            && entry.getValue() != null && entry.getValue() >= 0 && entry.getValue() <= 1) {
                        CUSTOM_RATIOS.put(entry.getKey(), entry.getValue());
                        BACKPACK_RATIOS.put(entry.getKey(), entry.getValue());
                        count++;
                    }
                }
                WeightMod.LOGGER.info("加载用户自定义背包折算比例：{} 条", count);
            }
        } catch (Exception e) {
            WeightMod.LOGGER.error("加载自定义背包折算比例失败", e);
        }
    }

    /** 依次尝试多种类加载器读取内置资源，成功即返回 */
    private static InputStream openResource(String resourcePath) {
        InputStream inputStream = WeightMod.class.getClassLoader().getResourceAsStream(resourcePath);
        if (inputStream == null) {
            inputStream = ItemWeightManager.class.getResourceAsStream("/" + resourcePath);
        }
        if (inputStream == null) {
            inputStream = Thread.currentThread().getContextClassLoader().getResourceAsStream(resourcePath);
        }
        return inputStream;
    }
}
