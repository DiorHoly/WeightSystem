package weight;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;

/**
 * 模组主配置（config/weight/main.json）。
 * 控制默认重量兜底、背包折算比例兜底、基础最大负重与移速惩罚总开关。
 */
public class WeightMainConfig {
    public static final WeightMainConfig INSTANCE = new WeightMainConfig();
    private static final File CONFIG_FILE = new File(FMLPaths.CONFIGDIR.get().toFile(), "weight/main.json");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private double fallbackWeight = 0.1;
    private float fallbackBackpackRatio = 0.8f;
    private double baseMaxWeight = 100.0;
    private boolean enableSpeedPenalty = true;
    private boolean countCuriosItems = true;
    private boolean countBackpackUpgradeItems = true;

    public void load() {
        try {
            if (CONFIG_FILE.exists()) {
                try (FileReader reader = new FileReader(CONFIG_FILE)) {
                    ConfigData data = GSON.fromJson(reader, ConfigData.class);
                    if (data != null) {
                        this.fallbackWeight = data.fallback_weight > 0 ? data.fallback_weight : 0.1;
                        this.fallbackBackpackRatio = data.fallback_backpack_ratio > 0 && data.fallback_backpack_ratio <= 1
                                ? data.fallback_backpack_ratio : 0.8f;
                        this.baseMaxWeight = data.base_max_weight > 0 ? data.base_max_weight : 100.0;
                        this.enableSpeedPenalty = data.enable_speed_penalty;
                        this.countCuriosItems = data.count_curios_items;
                        this.countBackpackUpgradeItems = data.count_backpack_upgrade_items;
                    }
                }
                WeightMod.LOGGER.info("主配置已加载：兜底重量={}, 兜底背包比例={}, 基础最大负重={}, 移速惩罚={}, Curios计入={}, 背包升级件计入={}",
                        fallbackWeight, fallbackBackpackRatio, baseMaxWeight, enableSpeedPenalty ? "开" : "关",
                        countCuriosItems ? "是" : "否", countBackpackUpgradeItems ? "是" : "否");
            } else {
                save();
                WeightMod.LOGGER.info("主配置文件不存在，已创建默认配置：{}", CONFIG_FILE.getAbsolutePath());
            }
        } catch (Exception e) {
            WeightMod.LOGGER.error("加载主配置失败，使用默认值", e);
        }
    }

    public void save() {
        try {
            if (!CONFIG_FILE.getParentFile().exists() && !CONFIG_FILE.getParentFile().mkdirs()) {
                WeightMod.LOGGER.error("无法创建配置目录：{}", CONFIG_FILE.getParentFile().getAbsolutePath());
                return;
            }
            ConfigData data = new ConfigData();
            data.fallback_weight = this.fallbackWeight;
            data.fallback_backpack_ratio = this.fallbackBackpackRatio;
            data.base_max_weight = this.baseMaxWeight;
            data.enable_speed_penalty = this.enableSpeedPenalty;
            data.count_curios_items = this.countCuriosItems;
            data.count_backpack_upgrade_items = this.countBackpackUpgradeItems;
            try (FileWriter writer = new FileWriter(CONFIG_FILE)) {
                GSON.toJson(data, writer);
            }
            WeightMod.LOGGER.info("主配置已保存：{}", CONFIG_FILE.getAbsolutePath());
        } catch (Exception e) {
            WeightMod.LOGGER.error("保存主配置失败", e);
        }
    }

    public double getFallbackWeight() {
        return fallbackWeight;
    }

    public float getFallbackBackpackRatio() {
        return fallbackBackpackRatio;
    }

    public double getBaseMaxWeight() {
        return baseMaxWeight;
    }

    public boolean isEnableSpeedPenalty() {
        return enableSpeedPenalty;
    }

    /** 是否将 Curios 装备栏中的物品（含背槽背包）计入负重 */
    public boolean isCountCuriosItems() {
        return countCuriosItems;
    }

    /** 是否把背包内已安装的升级件（精妙背包升级槽 / 旅行者背包升级槽）计入背包内容物 */
    public boolean isCountBackpackUpgradeItems() {
        return countBackpackUpgradeItems;
    }

    public static class ConfigData {
        public double fallback_weight = 0.1;
        public float fallback_backpack_ratio = 0.8f;
        public double base_max_weight = 100.0;
        public boolean enable_speed_penalty = true;
        public boolean count_curios_items = true;
        public boolean count_backpack_upgrade_items = true;
    }
}
