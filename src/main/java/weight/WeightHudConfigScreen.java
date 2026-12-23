package weight;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.gui.widget.ExtendedSlider;

@OnlyIn(Dist.CLIENT)
public class WeightHudConfigScreen extends Screen {
    private final Screen parent;
    private final WeightHud hud = WeightHud.INSTANCE;

    private static final String KEY_TITLE = "screen.weight_hud_config.title";
    private static final String KEY_X_POS = "screen.weight_hud_config.x_pos";
    private static final String KEY_Y_POS = "screen.weight_hud_config.y_pos";
    private static final String KEY_SCALE = "screen.weight_hud_config.scale";
    private static final String KEY_ALPHA = "screen.weight_hud_config.alpha";
    private static final String KEY_SHOW_HUD = "screen.weight_hud_config.show_hud";
    private static final String KEY_HIDE_HUD = "screen.weight_hud_config.hide_hud";
    private static final String KEY_SHOW_BAR = "screen.weight_hud_config.show_bar";
    private static final String KEY_HIDE_BAR = "screen.weight_hud_config.hide_bar";
    private static final String KEY_BACK = "screen.weight_hud_config.back";

    public WeightHudConfigScreen(Screen parent) {
        super(Component.translatable(KEY_TITLE));
        this.parent = parent;
    }

    @Override
    protected void init() {
        super.init();
        int btnWidth = 200;
        int btnHeight = 20;
        int startY = height / 2 - 100;
        int spacing = 25;

        addRenderableWidget(new ExtendedSlider(
                width / 2 - btnWidth / 2, startY, btnWidth, btnHeight,
                Component.translatable(KEY_X_POS), Component.empty(),
                0.0, 100.0, hud.xRatio * 100, 0.1, 1, true
        ) {
            @Override
            protected void applyValue() {
                hud.xRatio = (float) (getValue() / 100.0);
                WeightHudConfig.save();
            }

            @Override
            protected void updateMessage() {
                int screenWidth = minecraft.getWindow().getGuiScaledWidth();
                float pixelX = (float) (getValue() / 100.0 * screenWidth);
                setMessage(Component.translatable(
                        KEY_X_POS + ".value",
                        String.format("%.1f", getValue()),
                        String.format("%.0f", pixelX)
                ));
            }
        });

        // Y位置滑块
        addRenderableWidget(new ExtendedSlider(
                width / 2 - btnWidth / 2, startY + spacing, btnWidth, btnHeight,
                Component.translatable(KEY_Y_POS), Component.empty(),
                0.0, 100.0, hud.yRatio * 100, 0.1, 1, true
        ) {
            @Override
            protected void applyValue() {
                hud.yRatio = (float) (getValue() / 100.0);
                WeightHudConfig.save();
            }

            @Override
            protected void updateMessage() {
                int screenHeight = minecraft.getWindow().getGuiScaledHeight();
                float pixelY = (float) (getValue() / 100.0 * screenHeight);
                setMessage(Component.translatable(
                        KEY_Y_POS + ".value",
                        String.format("%.1f", getValue()),
                        String.format("%.0f", pixelY)
                ));
            }
        });

        addRenderableWidget(new ExtendedSlider(
                width / 2 - btnWidth / 2, startY + spacing * 2, btnWidth, btnHeight,
                Component.translatable(KEY_SCALE), Component.empty(),
                0.5, 3.0, hud.scale, 0.05, 2, true
        ) {
            @Override
            protected void applyValue() {
                hud.scale = (float) getValue();
                WeightHudConfig.save();
            }

            @Override
            protected void updateMessage() {
                setMessage(Component.translatable(
                        KEY_SCALE + ".value",
                        String.format("%.2f", getValue())
                ));
            }
        });

        addRenderableWidget(new ExtendedSlider(
                width / 2 - btnWidth / 2, startY + spacing * 3, btnWidth, btnHeight,
                Component.translatable(KEY_ALPHA), Component.empty(),
                0.0, 100.0, hud.alpha * 100, 0.5, 1, true
        ) {
            @Override
            protected void applyValue() {
                hud.alpha = (float) (getValue() / 100.0);
                WeightHudConfig.save();
            }

            @Override
            protected void updateMessage() {
                setMessage(Component.translatable(
                        KEY_ALPHA + ".value",
                        String.format("%.1f", getValue())
                ));
            }
        });

        addRenderableWidget(Button.builder(
                        Component.translatable(hud.enabled ? KEY_SHOW_HUD : KEY_HIDE_HUD),
                        btn -> {
                            hud.enabled = !hud.enabled;
                            btn.setMessage(Component.translatable(hud.enabled ? KEY_SHOW_HUD : KEY_HIDE_HUD));
                            WeightHudConfig.save();
                        })
                .pos(width / 2 - btnWidth / 2, startY + spacing * 4)
                .size(btnWidth, btnHeight)
                .build());

        addRenderableWidget(Button.builder(
                        Component.translatable(hud.showBar ? KEY_SHOW_BAR : KEY_HIDE_BAR),
                        btn -> {
                            hud.showBar = !hud.showBar;
                            btn.setMessage(Component.translatable(hud.showBar ? KEY_SHOW_BAR : KEY_HIDE_BAR));
                            WeightHudConfig.save();
                        })
                .pos(width / 2 - btnWidth / 2, startY + spacing * 5)
                .size(btnWidth, btnHeight)
                .build());

        addRenderableWidget(Button.builder(
                        Component.translatable(KEY_BACK),
                        btn -> minecraft.setScreen(parent))
                .pos(width / 2 - btnWidth / 2, startY + spacing * 6 + 10)
                .size(btnWidth, btnHeight)
                .build());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(font, title, width / 2, 20, 0xFFFFFF);
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}