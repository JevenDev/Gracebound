package com.jvn.gracebound.network;

import com.jvn.gracebound.Gracebound;
import com.jvn.gracebound.guidance.GuidanceRenderState;
import com.jvn.gracebound.guidance.RuntimeGuidanceState;
import com.jvn.gracebound.world.GraceboundGameRules;
import com.jvn.toucanlib.neoforge.network.ToucanNetwork;
import com.jvn.toucanlib.util.ToucanIds;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class GraceboundNetwork {
    private static final String PROTOCOL_VERSION = "3";
    private static final double ARRIVAL_RADIUS_BLOCKS = 2.5D;
    private static final double ARRIVAL_RADIUS_SQUARED = ARRIVAL_RADIUS_BLOCKS * ARRIVAL_RADIUS_BLOCKS;
    private static final ToucanIds IDS = ToucanIds.create(Gracebound.MOD_ID);
    private static final Set<UUID> serverActiveCalls = new HashSet<>();

    private GraceboundNetwork() {
    }

    public static void register(IEventBus modEventBus) {
        modEventBus.addListener(GraceboundNetwork::onRegisterPayloadHandlers);
        NeoForge.EVENT_BUS.addListener(GraceboundNetwork::onPlayerLoggedIn);
        NeoForge.EVENT_BUS.addListener(GraceboundNetwork::onPlayerLoggedOut);
        NeoForge.EVENT_BUS.addListener(GraceboundNetwork::onStartTracking);
    }

    public static void syncLocalCallToServer() {
        if (!GraceboundConnectionState.serverHasGracebound()) {
            return;
        }
        PacketDistributor.sendToServer(new SetGraceCallC2SPayload(GuidanceRenderState.isLocalCallActive()));
    }

    public static void requestWipeDeathLocationOnArrival() {
        if (!GraceboundConnectionState.serverHasGracebound()) {
            return;
        }
        PacketDistributor.sendToServer(new WipeDeathLocationOnArrivalC2SPayload());
    }

    private static void onRegisterPayloadHandlers(RegisterPayloadHandlersEvent event) {
        ToucanNetwork network = ToucanNetwork.create(Gracebound.MOD_ID, PROTOCOL_VERSION, event);
        network.playToServer(SetGraceCallC2SPayload.TYPE, SetGraceCallC2SPayload.STREAM_CODEC, GraceboundNetwork::handleSetGraceCallC2S);
        network.playToServer(WipeDeathLocationOnArrivalC2SPayload.TYPE, WipeDeathLocationOnArrivalC2SPayload.STREAM_CODEC, GraceboundNetwork::handleWipeDeathLocationOnArrivalC2S);
        network.playToClient(ServerHelloS2CPayload.TYPE, ServerHelloS2CPayload.STREAM_CODEC, GraceboundNetwork::handleServerHelloS2C);
        network.playToClient(SetGraceCallS2CPayload.TYPE, SetGraceCallS2CPayload.STREAM_CODEC, GraceboundNetwork::handleSetGraceCallS2C);
    }

    private static void handleSetGraceCallC2S(SetGraceCallC2SPayload payload, IPayloadContext context) {
        ToucanNetwork.withServerPlayer(context, serverPlayer -> {
            setServerCallActive(serverPlayer.getUUID(), payload.active());
            PacketDistributor.sendToAllPlayers(new SetGraceCallS2CPayload(serverPlayer.getUUID(), payload.active()));
        });
    }

    private static void handleSetGraceCallS2C(SetGraceCallS2CPayload payload, IPayloadContext context) {
        if (!context.player().getUUID().equals(payload.playerId())) {
            GuidanceRenderState.setRemoteCallActive(payload.playerId(), payload.active());
        }
    }

    private static void handleServerHelloS2C(ServerHelloS2CPayload payload, IPayloadContext context) {
        GraceboundConnectionState.setServerHasGracebound(true);
        GraceboundServerRuntimeSettings.updateFromServerSync(
                payload.showOthersGuidance(),
                payload.defaultGuidanceMode(),
                payload.showDeathGuidanceWithoutRecoveryCompass(),
                payload.wipeDeathLocationOnArrival()
        );
        RuntimeGuidanceState.resetToDefaultMode(GraceboundServerRuntimeSettings.defaultGuidanceMode());
        syncLocalCallToServer();
    }

    private static void handleWipeDeathLocationOnArrivalC2S(WipeDeathLocationOnArrivalC2SPayload payload, IPayloadContext context) {
        ToucanNetwork.withServerPlayer(context, serverPlayer -> {
            if (!GraceboundGameRules.wipeDeathLocationOnArrivalEnabled(serverPlayer.level())) {
                return;
            }

            Optional<GlobalPos> deathLocation = serverPlayer.getLastDeathLocation();
            if (deathLocation.isEmpty()) {
                return;
            }

            GlobalPos target = deathLocation.get();
            if (target.dimension() != serverPlayer.level().dimension()) {
                return;
            }

            Vec3 playerPos = serverPlayer.position();
            Vec3 targetPos = Vec3.atCenterOf(target.pos());
            double dx = playerPos.x - targetPos.x;
            double dz = playerPos.z - targetPos.z;
            if (dx * dx + dz * dz > ARRIVAL_RADIUS_SQUARED) {
                return;
            }

            serverPlayer.setLastDeathLocation(Optional.empty());
        });
    }

    private static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer serverPlayer)) {
            return;
        }

        PacketDistributor.sendToPlayer(
                serverPlayer,
                new ServerHelloS2CPayload(
                        GraceboundGameRules.showOthersGuidanceEnabled(serverPlayer.level()),
                        GraceboundGameRules.encodeDefaultGuidanceMode(GraceboundGameRules.defaultGuidanceMode(serverPlayer.level())),
                        GraceboundGameRules.showDeathGuidanceWithoutRecoveryCompassEnabled(serverPlayer.level()),
                        GraceboundGameRules.wipeDeathLocationOnArrivalEnabled(serverPlayer.level())
                )
        );

        for (UUID activePlayerId : serverActiveCalls) {
            PacketDistributor.sendToPlayer(serverPlayer, new SetGraceCallS2CPayload(activePlayerId, true));
        }
    }

    private static void onStartTracking(PlayerEvent.StartTracking event) {
        if (!(event.getEntity() instanceof ServerPlayer observer)) {
            return;
        }
        if (!(event.getTarget() instanceof ServerPlayer targetPlayer)) {
            return;
        }
        PacketDistributor.sendToPlayer(
                observer,
                new SetGraceCallS2CPayload(targetPlayer.getUUID(), serverActiveCalls.contains(targetPlayer.getUUID()))
        );
    }

    private static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID playerId = event.getEntity().getUUID();
        if (serverActiveCalls.remove(playerId)) {
            PacketDistributor.sendToAllPlayers(new SetGraceCallS2CPayload(playerId, false));
        }
    }

    private static void setServerCallActive(UUID playerId, boolean active) {
        if (active) {
            serverActiveCalls.add(playerId);
        } else {
            serverActiveCalls.remove(playerId);
        }
    }

    public record SetGraceCallC2SPayload(boolean active) implements CustomPacketPayload {
        public static final Type<SetGraceCallC2SPayload> TYPE = new Type<>(IDS.id("set_grace_call_c2s"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SetGraceCallC2SPayload> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL,
                SetGraceCallC2SPayload::active,
                SetGraceCallC2SPayload::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record SetGraceCallS2CPayload(UUID playerId, boolean active) implements CustomPacketPayload {
        public static final Type<SetGraceCallS2CPayload> TYPE = new Type<>(IDS.id("set_grace_call_s2c"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SetGraceCallS2CPayload> STREAM_CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC,
                SetGraceCallS2CPayload::playerId,
                ByteBufCodecs.BOOL,
                SetGraceCallS2CPayload::active,
                SetGraceCallS2CPayload::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record ServerHelloS2CPayload(
            boolean showOthersGuidance,
            int defaultGuidanceMode,
            boolean showDeathGuidanceWithoutRecoveryCompass,
            boolean wipeDeathLocationOnArrival
    ) implements CustomPacketPayload {
        public static final Type<ServerHelloS2CPayload> TYPE = new Type<>(IDS.id("server_hello_s2c"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ServerHelloS2CPayload> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL,
                ServerHelloS2CPayload::showOthersGuidance,
                ByteBufCodecs.VAR_INT,
                ServerHelloS2CPayload::defaultGuidanceMode,
                ByteBufCodecs.BOOL,
                ServerHelloS2CPayload::showDeathGuidanceWithoutRecoveryCompass,
                ByteBufCodecs.BOOL,
                ServerHelloS2CPayload::wipeDeathLocationOnArrival,
                ServerHelloS2CPayload::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record WipeDeathLocationOnArrivalC2SPayload() implements CustomPacketPayload {
        public static final Type<WipeDeathLocationOnArrivalC2SPayload> TYPE = new Type<>(IDS.id("wipe_death_location_on_arrival_c2s"));
        public static final StreamCodec<RegistryFriendlyByteBuf, WipeDeathLocationOnArrivalC2SPayload> STREAM_CODEC =
                StreamCodec.unit(new WipeDeathLocationOnArrivalC2SPayload());

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
