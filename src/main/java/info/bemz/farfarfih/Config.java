package info.bemz.farfarfih;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    private static final ModConfigSpec.DoubleValue STARTING_PROGRESS;
    private static final ModConfigSpec.DoubleValue CATCH_RATE;
    private static final ModConfigSpec.DoubleValue ESCAPE_RATE;
    private static final ModConfigSpec.BooleanValue DEBUG_PATH;

    private static final ModConfigSpec.IntValue COMMON_RADIUS;
    private static final ModConfigSpec.DoubleValue COMMON_SPEED;
    private static final ModConfigSpec.DoubleValue COMMON_DIRECTION_CHANGE;
    private static final ModConfigSpec.IntValue UNCOMMON_RADIUS;
    private static final ModConfigSpec.DoubleValue UNCOMMON_SPEED;
    private static final ModConfigSpec.DoubleValue UNCOMMON_DIRECTION_CHANGE;
    private static final ModConfigSpec.IntValue RARE_RADIUS;
    private static final ModConfigSpec.DoubleValue RARE_SPEED;
    private static final ModConfigSpec.DoubleValue RARE_DIRECTION_CHANGE;
    private static final ModConfigSpec.IntValue EPIC_RADIUS;
    private static final ModConfigSpec.DoubleValue EPIC_SPEED;
    private static final ModConfigSpec.DoubleValue EPIC_DIRECTION_CHANGE;
    private static final ModConfigSpec.IntValue LEGENDARY_RADIUS;
    private static final ModConfigSpec.DoubleValue LEGENDARY_SPEED;
    private static final ModConfigSpec.DoubleValue LEGENDARY_DIRECTION_CHANGE;
    private static final ModConfigSpec.BooleanValue LEGENDARY_SPEED_BURSTS;

    private static final ModConfigSpec.BooleanValue SOUNDS_ENABLED;
    private static final ModConfigSpec.DoubleValue SOUND_VOLUME;

    public static final ModConfigSpec SPEC;

    static {
        BUILDER.push("gameplay");
        STARTING_PROGRESS = BUILDER.comment("Initial catch progress, from 0.0 to 1.0.")
                .defineInRange("startingProgress", 0.4, 0.0, 0.95);
        CATCH_RATE = BUILDER.comment("Progress gained per tick while the cursor is inside the target.")
                .defineInRange("catchRatePerTick", 0.0125, 0.0001, 0.1);
        ESCAPE_RATE = BUILDER.comment("Progress lost per tick while the cursor is outside the target.")
                .defineInRange("escapeRatePerTick", 0.0065, 0.0001, 0.1);
        DEBUG_PATH = BUILDER.comment("Render the target's three path waypoints in red.")
                .define("debugPath", false);
        BUILDER.pop();

        BUILDER.push("rarity").push("common");
        COMMON_RADIUS = BUILDER.defineInRange("radius", 38, 5, 80);
        COMMON_SPEED = BUILDER.defineInRange("speed", 140.0, 20.0, 1000.0);
        COMMON_DIRECTION_CHANGE = BUILDER.defineInRange("directionChangeSeconds", 1.2, 0.1, 10.0);
        BUILDER.pop().pop();
        BUILDER.push("rarity").push("uncommon");
        UNCOMMON_RADIUS = BUILDER.defineInRange("radius", 33, 5, 80);
        UNCOMMON_SPEED = BUILDER.defineInRange("speed", 190.0, 20.0, 1000.0);
        UNCOMMON_DIRECTION_CHANGE = BUILDER.defineInRange("directionChangeSeconds", 0.9, 0.1, 10.0);
        BUILDER.pop().pop();
        BUILDER.push("rarity").push("rare");
        RARE_RADIUS = BUILDER.defineInRange("radius", 28, 5, 80);
        RARE_SPEED = BUILDER.defineInRange("speed", 250.0, 20.0, 1000.0);
        RARE_DIRECTION_CHANGE = BUILDER.defineInRange("directionChangeSeconds", 0.7, 0.1, 10.0);
        BUILDER.pop().pop();
        BUILDER.push("rarity").push("epic");
        EPIC_RADIUS = BUILDER.defineInRange("radius", 24, 5, 80);
        EPIC_SPEED = BUILDER.defineInRange("speed", 310.0, 20.0, 1000.0);
        EPIC_DIRECTION_CHANGE = BUILDER.defineInRange("directionChangeSeconds", 0.5, 0.1, 10.0);
        BUILDER.pop().pop();
        BUILDER.push("rarity").push("legendary");
        LEGENDARY_RADIUS = BUILDER.defineInRange("radius", 21, 5, 80);
        LEGENDARY_SPEED = BUILDER.defineInRange("speed", 380.0, 20.0, 1000.0);
        LEGENDARY_DIRECTION_CHANGE = BUILDER.defineInRange("directionChangeSeconds", 0.35, 0.1, 10.0);
        LEGENDARY_SPEED_BURSTS = BUILDER.define("speedBursts", true);
        BUILDER.pop().pop();

        BUILDER.push("sounds");
        SOUNDS_ENABLED = BUILDER.define("enabled", true);
        SOUND_VOLUME = BUILDER.defineInRange("volume", 0.6, 0.0, 1.0);
        BUILDER.pop();
        SPEC = BUILDER.build();
    }

    private Config() {}

    public static double startingProgress() {
        return STARTING_PROGRESS.get();
    }

    public static double catchRate() {
        return CATCH_RATE.get();
    }

    public static double escapeRate() {
        return ESCAPE_RATE.get();
    }

    public static boolean debugPath() {
        return DEBUG_PATH.get();
    }

    public static Difficulty difficulty(int rarity) {
        return switch (Math.max(0, Math.min(4, rarity))) {
            case 1 -> new Difficulty(UNCOMMON_RADIUS.get(), UNCOMMON_SPEED.get(), UNCOMMON_DIRECTION_CHANGE.get(), false);
            case 2 -> new Difficulty(RARE_RADIUS.get(), RARE_SPEED.get(), RARE_DIRECTION_CHANGE.get(), false);
            case 3 -> new Difficulty(EPIC_RADIUS.get(), EPIC_SPEED.get(), EPIC_DIRECTION_CHANGE.get(), false);
            case 4 -> new Difficulty(LEGENDARY_RADIUS.get(), LEGENDARY_SPEED.get(),
                    LEGENDARY_DIRECTION_CHANGE.get(), LEGENDARY_SPEED_BURSTS.get());
            default -> new Difficulty(COMMON_RADIUS.get(), COMMON_SPEED.get(), COMMON_DIRECTION_CHANGE.get(), false);
        };
    }

    public static boolean soundsEnabled() {
        return SOUNDS_ENABLED.get();
    }

    public static float soundVolume() {
        return SOUND_VOLUME.get().floatValue();
    }

    public static long minimumWinTicks() {
        return (long) Math.ceil((1.0 - startingProgress()) / catchRate());
    }

    public static Settings settings() {
        Settings settings = new Settings();
        settings.startingProgress = STARTING_PROGRESS.get();
        settings.catchRate = CATCH_RATE.get();
        settings.escapeRate = ESCAPE_RATE.get();
        settings.debugPath = DEBUG_PATH.get();
        settings.radii = new int[] {
                COMMON_RADIUS.get(), UNCOMMON_RADIUS.get(), RARE_RADIUS.get(), EPIC_RADIUS.get(), LEGENDARY_RADIUS.get()
        };
        settings.speeds = new double[] {
                COMMON_SPEED.get(), UNCOMMON_SPEED.get(), RARE_SPEED.get(), EPIC_SPEED.get(), LEGENDARY_SPEED.get()
        };
        settings.directionChangeSeconds = new double[] {
                COMMON_DIRECTION_CHANGE.get(), UNCOMMON_DIRECTION_CHANGE.get(), RARE_DIRECTION_CHANGE.get(),
                EPIC_DIRECTION_CHANGE.get(), LEGENDARY_DIRECTION_CHANGE.get()
        };
        settings.legendarySpeedBursts = LEGENDARY_SPEED_BURSTS.get();
        settings.soundsEnabled = SOUNDS_ENABLED.get();
        settings.soundVolume = SOUND_VOLUME.get();
        return settings;
    }

    public static void apply(Settings settings) {
        STARTING_PROGRESS.set(settings.startingProgress);
        CATCH_RATE.set(settings.catchRate);
        ESCAPE_RATE.set(settings.escapeRate);
        DEBUG_PATH.set(settings.debugPath);
        COMMON_RADIUS.set(settings.radii[0]);
        UNCOMMON_RADIUS.set(settings.radii[1]);
        RARE_RADIUS.set(settings.radii[2]);
        EPIC_RADIUS.set(settings.radii[3]);
        LEGENDARY_RADIUS.set(settings.radii[4]);
        COMMON_SPEED.set(settings.speeds[0]);
        UNCOMMON_SPEED.set(settings.speeds[1]);
        RARE_SPEED.set(settings.speeds[2]);
        EPIC_SPEED.set(settings.speeds[3]);
        LEGENDARY_SPEED.set(settings.speeds[4]);
        COMMON_DIRECTION_CHANGE.set(settings.directionChangeSeconds[0]);
        UNCOMMON_DIRECTION_CHANGE.set(settings.directionChangeSeconds[1]);
        RARE_DIRECTION_CHANGE.set(settings.directionChangeSeconds[2]);
        EPIC_DIRECTION_CHANGE.set(settings.directionChangeSeconds[3]);
        LEGENDARY_DIRECTION_CHANGE.set(settings.directionChangeSeconds[4]);
        LEGENDARY_SPEED_BURSTS.set(settings.legendarySpeedBursts);
        SOUNDS_ENABLED.set(settings.soundsEnabled);
        SOUND_VOLUME.set(settings.soundVolume);
        SPEC.save();
    }

    public static final class Settings {
        double startingProgress;
        double catchRate;
        double escapeRate;
        boolean debugPath;
        int[] radii;
        double[] speeds;
        double[] directionChangeSeconds;
        boolean legendarySpeedBursts;
        boolean soundsEnabled;
        double soundVolume;
    }

    public record Difficulty(int radius, double speed, double directionChangeSeconds, boolean speedBursts) {}
}
