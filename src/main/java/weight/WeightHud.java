package weight;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

@OnlyIn(Dist.CLIENT)
public class WeightHud {
    public static final WeightHud INSTANCE = new WeightHud();

    public float xRatio = 0.05f;
    public float yRatio = 0.05f;
    public float scale = 1.0f;
    public float alpha = 1.0f;
    public boolean enabled = true;
    public boolean showBar = true;

    private static final String KEY_TOTAL_WEIGHT = "hud.weight.total";

    /** 服务器同步的权威负重数据（客户端本地计算仅作回退） */
    private double serverCurrent = -1;
    private double serverMax = -1;
    private long serverStatusTick = Long.MIN_VALUE;
    private static final long STATUS_FRESH_TICKS = 60;

    private final Minecraft mc = Minecraft.getInstance();

    private WeightHud() {}

    /** 由 WeightStatusPacket 在客户端调用 */
    public void setServerStatus(double current, double max, long tick) {
        this.serverCurrent = current;
        this.serverMax = max;
        this.serverStatusTick = tick;
    }

    private boolean isServerStatusFresh() {
        return mc.level != null
                && serverStatusTick != Long.MIN_VALUE
                && mc.level.getGameTime() - serverStatusTick <= STATUS_FRESH_TICKS;
    }

    /** 优先取服务器权威数据，过期则回退到客户端本地计算 */
    private double[] getDisplayWeight(Player player) {
        if (isServerStatusFresh() && serverMax > 0) {
            return new double[]{serverCurrent, serverMax};
        }
        return new double[]{WeightCalculator.getCurrentWeight(player), WeightCalculator.getMaxWeight(player)};
    }

    @SubscribeEvent
    public void onRenderGui(RenderGuiEvent.Post event) {
        if (!enabled || mc.player == null || mc.options.hideGui || mc.screen != null) return;

        GuiGraphics g = event.getGuiGraphics();
        int screenWidth = mc.getWindow().getGuiScaledWidth();
        int screenHeight = mc.getWindow().getGuiScaledHeight();
        renderWeightDisplay(g, mc.player, xRatio * screenWidth, yRatio * screenHeight, scale);
    }

    /** 容器界面左上角显示负重（如打开箱子/背包时） */
    @SubscribeEvent
    public void onScreenRender(ScreenEvent.Render.Post event) {
        if (!enabled || mc.player == null || !(event.getScreen() instanceof AbstractContainerScreen<?>)) return;
        renderWeightDisplay(event.getGuiGraphics(), mc.player, 4, 4, 1.0f);
    }

    private void renderWeightDisplay(GuiGraphics g, Player player, float pixelX, float pixelY, float scale) {
        double[] weight = getDisplayWeight(player);
        double current = weight[0];
        double max = weight[1];
        float percent = max > 0 ? (float) (current / max) : 0.0f;

        Font font = mc.font;

        Component weightComponent = Component.translatable(
                KEY_TOTAL_WEIGHT,
                String.format("%.1f", current),
                String.format("%.1f", max),
                String.format("%.0f", percent * 100)
        );
        String text = weightComponent.getString();

        int textWidth = font.width(text);
        int textHeight = font.lineHeight;
        float scaledWidth = textWidth * scale;
        float scaledHeight = textHeight * scale;

        float clampedX = Math.max(0, Math.min(pixelX, mc.getWindow().getGuiScaledWidth() - scaledWidth));
        float clampedY = Math.max(0, Math.min(pixelY, mc.getWindow().getGuiScaledHeight() - scaledHeight));

        int color = percent > 1.0f ? 0xFFFF5555 :
                percent > 0.8f ? 0xFFFF5555 :
                        percent > 0.5f ? 0xFFFFFF55 : 0xFF55FF55;

        g.pose().pushPose();
        g.pose().translate(clampedX, clampedY, 0);
        g.pose().scale(scale, scale, 1);

        RenderSystem.enableBlend();
        RenderSystem.setShaderColor(1, 1, 1, alpha);

        g.drawString(font, text, 0, 0, color);

        if (showBar) {
            int barW = 60;
            int barH = 3;
            int barY = textHeight + 2;
            g.fill(0, barY, barW, barY + barH, 0x66000000);
            float clampedPercent = Math.max(0.0f, Math.min(percent, 1.0f));
            int fillW = Math.round(barW * clampedPercent);
            if (fillW > 0) {
                g.fill(0, barY, fillW, barY + barH, color);
            }
        }

        RenderSystem.setShaderColor(1, 1, 1, 1);
        g.pose().popPose();
    }
}
