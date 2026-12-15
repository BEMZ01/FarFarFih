package info.bemz.farfarfih;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.Locale;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;

public final class FishingConfigScreen extends Screen {
    private static final String[] RARITIES = {"Common", "Uncommon", "Rare", "Epic", "Legendary"};

    private final Screen parent;
    private final Config.Settings settings;
    private final boolean configAvailable;
    private boolean rarityPage;
    private int selectedRarity;

    public FishingConfigScreen(Screen parent) {
        super(Component.literal("FarFarFih Settings"));
        this.parent = parent;
        configAvailable = Minecraft.getInstance().hasSingleplayerServer() && Config.SPEC.isLoaded();
        settings = configAvailable ? Config.settings() : null;
    }

    @Override
    protected void init() {
        int center = width / 2;
        if (!configAvailable) {
            addRenderableWidget(Button.builder(Component.literal("Back"), button -> onClose())
                    .bounds(center - 100, height - 30, 200, 20).build());
            return;
        }

        addRenderableWidget(Button.builder(Component.literal("Gameplay"), button -> {
            rarityPage = false;
            rebuildWidgets();
        }).bounds(center - 150, 30, 145, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Rarity"), button -> {
            rarityPage = true;
            rebuildWidgets();
        }).bounds(center + 5, 30, 145, 20).build());

        if (rarityPage) {
            addRarityWidgets(center);
        } else {
            addGameplayWidgets(center);
        }

        addRenderableWidget(Button.builder(Component.literal("Apply"), button -> {
            Config.apply(settings);
            onClose();
        }).bounds(center - 105, height - 30, 100, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Cancel"), button -> onClose())
                .bounds(center + 5, height - 30, 100, 20).build());
    }

    private void addGameplayWidgets(int center) {
        int left = center - 130;
        int y = 62;
        addSlider(left, y, "Starting progress", settings.startingProgress, 0.0, 0.95, 0.01,
                value -> settings.startingProgress = value, () -> settings.startingProgress, "%.2f");
        addSlider(left, y += 27, "Catch rate", settings.catchRate, 0.0001, 0.1, 0.0001,
                value -> settings.catchRate = value, () -> settings.catchRate, "%.4f");
        addSlider(left, y += 27, "Escape rate", settings.escapeRate, 0.0001, 0.1, 0.0001,
                value -> settings.escapeRate = value, () -> settings.escapeRate, "%.4f");
        addSlider(left, y += 27, "Sound volume", settings.soundVolume, 0.0, 1.0, 0.01,
                value -> settings.soundVolume = value, () -> settings.soundVolume, "%.2f");
        addRenderableWidget(CycleButton.onOffBuilder(settings.soundsEnabled)
                .create(left, y += 27, 260, 20, Component.literal("Sounds"),
                        (button, enabled) -> settings.soundsEnabled = enabled));
        addRenderableWidget(CycleButton.onOffBuilder(settings.debugPath)
                .create(left, y += 27, 260, 20, Component.literal("Waypoint debug markers"),
                        (button, enabled) -> settings.debugPath = enabled));
    }

    private void addRarityWidgets(int center) {
        addRenderableWidget(Button.builder(Component.literal("Loot tier: " + RARITIES[selectedRarity]),
                        button -> {
                            selectedRarity = (selectedRarity + 1) % RARITIES.length;
                            rebuildWidgets();
                        })
                .bounds(center - 130, 62, 260, 20).build());
        int y = 98;
        addSlider(center - 130, y, "Target radius", settings.radii[selectedRarity], 5, 80, 1,
                value -> settings.radii[selectedRarity] = (int) Math.round(value),
                () -> settings.radii[selectedRarity], "%.0f");
        addSlider(center - 130, y += 30, "Movement speed", settings.speeds[selectedRarity], 20, 1000, 5,
                value -> settings.speeds[selectedRarity] = value, () -> settings.speeds[selectedRarity], "%.0f");
        addSlider(center - 130, y += 30, "Direction change (seconds)",
                settings.directionChangeSeconds[selectedRarity], 0.1, 10.0, 0.05,
                value -> settings.directionChangeSeconds[selectedRarity] = value,
                () -> settings.directionChangeSeconds[selectedRarity], "%.2f");
        if (selectedRarity == 4) {
            addRenderableWidget(CycleButton.onOffBuilder(settings.legendarySpeedBursts)
                    .create(center - 130, y + 30, 260, 20, Component.literal("Legendary speed bursts"),
                            (button, enabled) -> settings.legendarySpeedBursts = enabled));
        }
    }

    private void addSlider(int x, int y, String label, double initial, double min, double max, double step,
                           DoubleConsumer setter, DoubleSupplier getter, String format) {
        addRenderableWidget(new SettingSlider(x, y, label, initial, min, max, step, setter, getter, format));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics, mouseX, mouseY, partialTick);
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, 12, 0xFFFFFF);
        if (!configAvailable) {
            Component message = Minecraft.getInstance().hasSingleplayerServer()
                    ? Component.literal("Settings are unavailable until the singleplayer world config has loaded.")
                    : Component.literal("Open these settings from a loaded singleplayer world. Multiplayer is server-controlled.");
            graphics.drawCenteredString(font, message, width / 2, height / 2 - 4, 0xFFFFFF);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 256) {
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private static final class SettingSlider extends AbstractSliderButton {
        private final String label;
        private final double min;
        private final double max;
        private final double step;
        private final DoubleConsumer setter;
        private final DoubleSupplier getter;
        private final String format;

        private SettingSlider(int x, int y, String label, double initial, double min, double max, double step,
                             DoubleConsumer setter, DoubleSupplier getter, String format) {
            super(x, y, 260, 20, Component.empty(), (initial - min) / (max - min));
            this.label = label;
            this.min = min;
            this.max = max;
            this.step = step;
            this.setter = setter;
            this.getter = getter;
            this.format = format;
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.literal(label + ": " + String.format(Locale.ROOT, format, getter.getAsDouble())));
        }

        @Override
        protected void applyValue() {
            double raw = min + value * (max - min);
            double adjusted = min + Math.round((raw - min) / step) * step;
            adjusted = Math.max(min, Math.min(max, adjusted));
            setter.accept(adjusted);
            value = (adjusted - min) / (max - min);
            updateMessage();
        }
    }
}
