package com.jvn.gracebound.config;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class GraceboundConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    private static final ModConfigSpec.BooleanValue ENABLE_FADE = BUILDER
            .comment("Whether the guidance effect fades in and out.")
            .define("enableFade", true);

    private static final ModConfigSpec.IntValue FADE_IN_TICKS = BUILDER
            .comment("Ticks used to fade guidance in.")
            .defineInRange("fadeInTicks", 10, 0, 200);

    private static final ModConfigSpec.IntValue FADE_OUT_TICKS = BUILDER
            .comment("Ticks used to fade guidance out.")
            .defineInRange("fadeOutTicks", 20, 0, 200);

    private static final ModConfigSpec.DoubleValue BEAM_ORIGIN_OFFSET = BUILDER
            .comment("Forward offset from the player's chest where Grace is anchored.")
            .defineInRange("beamOriginOffset", 0.0D, 0.0D, 2.0D);

    private static final ModConfigSpec.DoubleValue BEAM_START_DISTANCE = BUILDER
            .comment("Extra distance from the anchor before the guidance begins rendering.")
            .defineInRange("beamStartDistance", 0.0D, 0.0D, 3.0D);

    private static final ModConfigSpec.DoubleValue GRACE_VERTICAL_OFFSET = BUILDER
            .comment("Vertical offset from the player's chest where Grace originates.")
            .defineInRange("graceVerticalOffset", 0.0D, -1.0D, 2.0D);

    private static final ModConfigSpec.DoubleValue MAX_BEAM_DISTANCE = BUILDER
            .comment("Maximum visual length of the guidance stream in blocks.")
            .defineInRange("maxBeamDistance", 10.0D, 4.0D, 96.0D);

    private static final ModConfigSpec.IntValue CALL_DURATION_TICKS = BUILDER
            .comment("How long a Call Grace invocation remains visible, in ticks.")
            .defineInRange("callDurationTicks", 100, 80, 120);

    private static final ModConfigSpec.IntValue CALL_PULSE_COUNT = BUILDER
            .comment("How many bright pulses travel through Grace when it is called.")
            .defineInRange("callPulseCount", 3, 2, 3);

    private static final ModConfigSpec.BooleanValue AUTO_CALL_AFTER_DEATH = BUILDER
            .comment("Whether Grace is called automatically once after the player dies.")
            .define("autoCallAfterDeath", true);

    private static final ModConfigSpec.BooleanValue USE_THIRD_PERSON_TRAIL_IN_FIRST_PERSON = BUILDER
            .comment("Whether first-person guidance uses the fuller third-person trail presentation instead of the unobtrusive first-person presentation.")
            .define("useThirdPersonTrailInFirstPerson", false);

    private static final ModConfigSpec.BooleanValue SHOW_MESSAGES = BUILDER
            .comment("Whether Gracebound shows small client-side guidance messages.")
            .define("showMessages", true);

    private static final ModConfigSpec.BooleanValue SHOW_LODESTONE_GUIDANCE = BUILDER
            .comment("Whether lodestone-compass guidance is rendered.")
            .define("showLodestoneGuidance", true);

    private static final ModConfigSpec.BooleanValue SHOW_RECOVERY_COMPASS_GUIDANCE = BUILDER
            .comment("Whether recovery-compass guidance is rendered.")
            .define("showRecoveryCompassGuidance", true);

    private static final ModConfigSpec.BooleanValue SHOW_REGULAR_COMPASS_GUIDANCE = BUILDER
            .comment("Whether regular-compass guidance (spawn guidance) is rendered.")
            .define("showRegularCompassGuidance", true);

    public static final ModConfigSpec SPEC = BUILDER.build();

    public static boolean enableFade = true;
    public static int fadeInTicks = 10;
    public static int fadeOutTicks = 20;
    public static double beamOriginOffset = 0.0D;
    public static double beamStartDistance = 0.0D;
    public static double graceVerticalOffset = 0.0D;
    public static double maxBeamDistance = 10.0D;
    public static int callDurationTicks = 100;
    public static int callPulseCount = 3;
    public static boolean autoCallAfterDeath = true;
    public static boolean useThirdPersonTrailInFirstPerson = false;
    public static boolean showMessages = true;
    public static boolean showLodestoneGuidance = true;
    public static boolean showRecoveryCompassGuidance = true;
    public static boolean showRegularCompassGuidance = true;

    private GraceboundConfig() {
    }

    public static void register(IEventBus modEventBus) {
        modEventBus.addListener(GraceboundConfig::onLoad);
    }

    private static void onLoad(ModConfigEvent event) {
        if (event.getConfig().getSpec() == SPEC) {
            bake();
        }
    }

    private static void bake() {
        enableFade = ENABLE_FADE.get();
        fadeInTicks = FADE_IN_TICKS.get();
        fadeOutTicks = FADE_OUT_TICKS.get();
        beamOriginOffset = BEAM_ORIGIN_OFFSET.get();
        beamStartDistance = BEAM_START_DISTANCE.get();
        graceVerticalOffset = GRACE_VERTICAL_OFFSET.get();
        maxBeamDistance = MAX_BEAM_DISTANCE.get();
        callDurationTicks = CALL_DURATION_TICKS.get();
        callPulseCount = CALL_PULSE_COUNT.get();
        autoCallAfterDeath = AUTO_CALL_AFTER_DEATH.get();
        useThirdPersonTrailInFirstPerson = USE_THIRD_PERSON_TRAIL_IN_FIRST_PERSON.get();
        showMessages = SHOW_MESSAGES.get();
        showLodestoneGuidance = SHOW_LODESTONE_GUIDANCE.get();
        showRecoveryCompassGuidance = SHOW_RECOVERY_COMPASS_GUIDANCE.get();
        showRegularCompassGuidance = SHOW_REGULAR_COMPASS_GUIDANCE.get();
    }

}
