package com.jvn.gracebound.client;

import com.jvn.gracebound.Gracebound;
import com.jvn.gracebound.client.compat.antiqueatlas.AntiqueAtlasCompatBridge;
import com.jvn.gracebound.client.compat.xaero.XaeroCompatBridge;
import com.jvn.gracebound.config.GraceboundConfig;
import com.jvn.gracebound.guidance.GuidanceMode;
import com.jvn.gracebound.guidance.GuidanceRenderState;
import com.jvn.gracebound.guidance.GuidanceTarget;
import com.jvn.gracebound.guidance.GuidanceTargetResolver;
import com.jvn.gracebound.guidance.PortalMemory;
import com.jvn.gracebound.guidance.RuntimeGuidanceState;
import com.jvn.gracebound.guidance.TargetResolution;
import com.jvn.gracebound.network.GraceboundConnectionState;
import com.jvn.gracebound.network.GraceboundNetwork;
import com.jvn.gracebound.network.GraceboundServerRuntimeSettings;
import com.jvn.gracebound.settings.GraceboundSettingsView;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.Optional;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.lwjgl.glfw.GLFW;

public final class GraceboundClientEvents {
    private static final String CATEGORY = "key.categories.gracebound";
    private static final int FALLBACK_MODE_LOG_DELAY_TICKS = 100;
    private static final double ARRIVAL_CHIME_RADIUS_SQUARED = 9.0D;
    private static boolean inWorldLastTick;
    private static int ticksInSession;
    private static boolean modeLoggedForSession;
    private static Optional<GlobalPos> chimedTargetThisCall = Optional.empty();

    private static final KeyMapping CALL_GRACE = new KeyMapping(
            "key.gracebound.call_grace",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_G,
            CATEGORY
    );

    private GraceboundClientEvents() {
    }

    @SuppressWarnings("removal")
    @EventBusSubscriber(modid = Gracebound.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModBusEvents {
        private ModBusEvents() {
        }

        @SubscribeEvent
        public static void registerKeys(RegisterKeyMappingsEvent event) {
            event.register(CALL_GRACE);
        }
    }

    @EventBusSubscriber(modid = Gracebound.MOD_ID, value = Dist.CLIENT)
    public static final class GameBusEvents {
        private GameBusEvents() {
        }

        @SubscribeEvent
        public static void onClientTick(ClientTickEvent.Post event) {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.player == null) {
                clearClientSession();
                return;
            }

            Player localPlayer = minecraft.player;
            if (!inWorldLastTick && minecraft.level != null) {
                ticksInSession = 0;
                modeLoggedForSession = false;
                RuntimeGuidanceState.resetToDefaultMode(GraceboundSettingsView.defaultGuidanceMode());
                GraceboundNetwork.syncLocalCallToServer();
            }
            inWorldLastTick = true;
            logConnectionModeWhenReady();
            ticksInSession++;

            if (minecraft.level != null) {
                GuidanceMode defaultMode = GraceboundSettingsView.defaultGuidanceMode();
                if (RuntimeGuidanceState.mode() != defaultMode) {
                    RuntimeGuidanceState.resetToDefaultMode(defaultMode);
                }
            }

            PortalMemory.clientTick(localPlayer);
            RuntimeGuidanceState.clientTick(localPlayer, localPlayer.getLastDeathLocation());

            while (CALL_GRACE.consumeClick()) {
                tryCallGrace(minecraft, false);
            }
            boolean automaticCallRequested = RuntimeGuidanceState.consumeAutomaticCallRequest();
            if (GraceboundConfig.autoCallAfterDeath && automaticCallRequested) {
                tryCallGrace(minecraft, true);
            }

            if (GraceboundConnectionState.serverHasGracebound() && RuntimeGuidanceState.consumeWipeDeathLocationRequest()) {
                GraceboundNetwork.requestWipeDeathLocationOnArrival();
            }

            boolean localCallActive = GuidanceRenderState.isLocalCallActive();
            TargetResolution resolution = localCallActive
                    ? GuidanceTargetResolver.resolve(localPlayer)
                    : TargetResolution.none();
            Optional<GuidanceTarget> target = resolution.target();
            updateArrivalChime(minecraft, target, localCallActive);
            GraceboundGuidanceVisuals.tick(localPlayer, target);
            AntiqueAtlasCompatBridge.clientTick(localPlayer, target);
            XaeroCompatBridge.clientTick(localPlayer, target);

            tickOtherPlayers(minecraft, localPlayer);

            if (GuidanceRenderState.tickLocalCall()) {
                GraceboundNetwork.syncLocalCallToServer();
                chimedTargetThisCall = Optional.empty();
            }
        }

        @SubscribeEvent
        public static void onRenderLevelStage(RenderLevelStageEvent event) {
            GraceboundGuidanceVisuals.renderWorld(event);
        }
    }

    private static void tryCallGrace(Minecraft minecraft, boolean automatic) {
        Player player = minecraft.player;
        if (player == null) {
            return;
        }

        TargetResolution resolution = GuidanceTargetResolver.resolve(player);
        if (resolution.target().isEmpty()) {
            if (resolution.crossDimensionTarget().isPresent()) {
                GraceboundClientMessages.updateCrossDimension(resolution);
            } else if (!automatic && GraceboundConfig.showMessages) {
                player.displayClientMessage(Component.translatable("message.gracebound.no_target"), true);
            }
            return;
        }

        GuidanceRenderState.beginLocalCall(GraceboundConfig.callDurationTicks);
        GraceboundGuidanceVisuals.restartCall(player);
        GraceboundClientMessages.updateCrossDimension(TargetResolution.none());
        chimedTargetThisCall = Optional.empty();
        playCallSound(minecraft, player);
        GraceboundNetwork.syncLocalCallToServer();
    }

    private static void updateArrivalChime(
            Minecraft minecraft,
            Optional<GuidanceTarget> target,
            boolean callActive) {
        if (!callActive || target.isEmpty() || minecraft.player == null || minecraft.level == null) {
            return;
        }

        GlobalPos targetPosition = target.get().pos();
        if (chimedTargetThisCall.filter(targetPosition::equals).isPresent()) {
            return;
        }

        Vec3 destination = Vec3.atCenterOf(targetPosition.pos());
        if (minecraft.player.position().distanceToSqr(destination) > ARRIVAL_CHIME_RADIUS_SQUARED) {
            return;
        }

        chimedTargetThisCall = Optional.of(targetPosition);
        minecraft.level.playLocalSound(
                minecraft.player.getX(),
                minecraft.player.getY(),
                minecraft.player.getZ(),
                SoundEvents.AMETHYST_BLOCK_CHIME,
                SoundSource.PLAYERS,
                0.32F,
                1.55F,
                false
        );
    }

    private static void playCallSound(Minecraft minecraft, Player player) {
        if (minecraft.level == null) {
            return;
        }
        minecraft.level.playLocalSound(
                player.getX(),
                player.getY(),
                player.getZ(),
                SoundEvents.AMETHYST_BLOCK_RESONATE,
                SoundSource.PLAYERS,
                0.28F,
                0.82F,
                false
        );
    }

    private static void tickOtherPlayers(Minecraft minecraft, Player localPlayer) {
        ClientLevel level = minecraft.level;
        if (level == null || !GraceboundSettingsView.showOthersGuidanceEnabled()) {
            GraceboundGuidanceVisuals.clearOtherPlayers(localPlayer);
            return;
        }

        for (Player player : level.players()) {
            if (player == localPlayer) {
                continue;
            }
            Optional<GuidanceTarget> target = GuidanceRenderState.isRemoteCallActive(player.getUUID())
                    ? GuidanceTargetResolver.resolveHeldOnly(player).target()
                    : Optional.empty();
            GraceboundGuidanceVisuals.tick(player, target);
        }
    }

    private static void logConnectionModeWhenReady() {
        if (modeLoggedForSession) {
            return;
        }
        if (GraceboundConnectionState.serverHasGracebound()) {
            Gracebound.LOGGER.info("Gracebound server support detected; enhanced mode enabled.");
            modeLoggedForSession = true;
        } else if (ticksInSession >= FALLBACK_MODE_LOG_DELAY_TICKS) {
            Gracebound.LOGGER.info("Gracebound running in client-only fallback mode.");
            modeLoggedForSession = true;
        }
    }

    private static void clearClientSession() {
        inWorldLastTick = false;
        GraceboundClientMessages.clearState();
        GraceboundGuidanceVisuals.clearAll();
        AntiqueAtlasCompatBridge.clear();
        XaeroCompatBridge.clear();
        GuidanceRenderState.resetClientState();
        RuntimeGuidanceState.clearClientSession();
        PortalMemory.clearClientSession();
        GraceboundConnectionState.clear();
        GraceboundServerRuntimeSettings.clear();
        ticksInSession = 0;
        modeLoggedForSession = false;
        chimedTargetThisCall = Optional.empty();
    }
}
