package com.jvn.gracebound.client;

import com.jvn.gracebound.config.GraceboundConfig;
import com.jvn.gracebound.guidance.GuidanceTarget;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

public final class GraceboundGuidanceVisuals {
    private static final double MAX_STREAM_DISTANCE = 12.0D;
    private static final double FIRST_PERSON_DISTANCE = 8.0D;
    private static final double FULL_REACH_DISTANCE = 16.0D;
    private static final double FULL_REACH_BLEND_DISTANCE = 6.0D;
    private static final Vec3 UP = new Vec3(0.0D, 1.0D, 0.0D);
    private static final RenderType GRACE_GLOW_RENDER_TYPE = RenderType.create(
            "gracebound_guidance_glow",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,
            32768,
            false,
            true,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderType.RENDERTYPE_LIGHTNING_SHADER)
                    .setTransparencyState(RenderType.LIGHTNING_TRANSPARENCY)
                    .setCullState(RenderType.NO_CULL)
                    .setDepthTestState(RenderType.LEQUAL_DEPTH_TEST)
                    .setWriteMaskState(RenderType.COLOR_WRITE)
                    .createCompositeState(false)
    );
    private static final Map<UUID, TrailState> trailStates = new HashMap<>();

    private static final class TrailState {
        Optional<GuidanceTarget> lastTarget = Optional.empty();
        Optional<GuidanceTarget> pendingTarget = Optional.empty();
        float visibility;
        boolean trailInitialized;
        Vec3 delayedOrigin = Vec3.ZERO;
        Vec3 delayedForward = new Vec3(0.0D, 0.0D, 1.0D);
        int callAgeTicks;
    }

    private GraceboundGuidanceVisuals() {
    }

    public static void restartCall(Player player) {
        TrailState state = trailStates.computeIfAbsent(player.getUUID(), ignored -> new TrailState());
        state.callAgeTicks = 0;
        state.visibility = 0.0F;
        state.trailInitialized = false;
    }

    public static void tick(Player player, Optional<GuidanceTarget> target) {
        TrailState state = trailStates.computeIfAbsent(player.getUUID(), ignored -> new TrailState());
        if (target.isPresent()) {
            state.callAgeTicks = Math.min(10_000, state.callAgeTicks + 1);
        }

        if (state.lastTarget.isEmpty()) {
            if (target.isPresent()) {
                state.lastTarget = target;
                state.pendingTarget = Optional.empty();
                updateVisibility(state, true);
            } else {
                updateVisibility(state, false);
                if (state.visibility <= 0.01F) {
                    state.trailInitialized = false;
                }
            }
            pruneInactiveState(player, state);
            return;
        }

        if (target.isPresent() && target.get().equals(state.lastTarget.get())) {
            state.pendingTarget = Optional.empty();
            updateVisibility(state, true);
            return;
        }

        state.pendingTarget = target;
        updateVisibility(state, false);
        if (state.visibility <= 0.01F) {
            if (state.pendingTarget.isPresent()) {
                state.lastTarget = state.pendingTarget;
                state.pendingTarget = Optional.empty();
                updateVisibility(state, true);
            } else {
                state.lastTarget = Optional.empty();
                state.trailInitialized = false;
            }
        }
        pruneInactiveState(player, state);
    }

    public static void clearOtherPlayers(Player localPlayer) {
        UUID localId = localPlayer.getUUID();
        trailStates.keySet().removeIf(playerId -> !playerId.equals(localId));
    }

    public static void clearAll() {
        trailStates.clear();
    }

    public static void renderWorld(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || trailStates.isEmpty()) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }

        Iterator<Map.Entry<UUID, TrailState>> iterator = trailStates.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, TrailState> entry = iterator.next();
            Player player = minecraft.level.getPlayerByUUID(entry.getKey());
            TrailState state = entry.getValue();
            if (player == null) {
                iterator.remove();
                continue;
            }
            if (state.visibility <= 0.01F || state.lastTarget.isEmpty()) {
                continue;
            }

            GuidanceTarget target = state.lastTarget.get();
            if (target.pos().dimension().equals(player.level().dimension())) {
                renderGuidance(event, player, target, state);
            }
        }
    }

    private static void updateVisibility(TrailState state, boolean hasTarget) {
        if (!GraceboundConfig.enableFade) {
            state.visibility = hasTarget ? 1.0F : 0.0F;
            return;
        }

        if (hasTarget) {
            int fadeIn = Math.max(1, GraceboundConfig.fadeInTicks);
            state.visibility = Math.min(1.0F, state.visibility + 1.0F / fadeIn);
        } else {
            int fadeOut = Math.max(1, GraceboundConfig.fadeOutTicks);
            state.visibility = Math.max(0.0F, state.visibility - 1.0F / fadeOut);
        }
    }

    private static void pruneInactiveState(Player player, TrailState state) {
        if (state.visibility <= 0.01F && state.lastTarget.isEmpty() && state.pendingTarget.isEmpty()) {
            trailStates.remove(player.getUUID());
        }
    }

    private static void renderGuidance(
            RenderLevelStageEvent event,
            Player player,
            GuidanceTarget target,
            TrailState state) {
        if (!(player.level() instanceof ClientLevel level)) {
            return;
        }

        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 eye = player.getEyePosition(partialTick);
        Vec3 destination = Vec3.atCenterOf(target.pos().pos());
        Vec3 direction = destination.subtract(eye);
        if (direction.lengthSqr() < 0.0001D) {
            return;
        }

        double rawDistance = direction.length();
        Vec3 forward = direction.normalize();
        double maxDistance = Math.min(GraceboundConfig.maxBeamDistance, MAX_STREAM_DISTANCE);
        double distance;
        if (rawDistance <= FULL_REACH_DISTANCE) {
            distance = rawDistance;
        } else if (rawDistance >= FULL_REACH_DISTANCE + FULL_REACH_BLEND_DISTANCE) {
            distance = Math.min(maxDistance, rawDistance);
        } else {
            double blend = 1.0D - ((rawDistance - FULL_REACH_DISTANCE) / FULL_REACH_BLEND_DISTANCE);
            distance = Math.min(rawDistance, maxDistance + (rawDistance - maxDistance) * blend);
        }

        Minecraft minecraft = Minecraft.getInstance();
        boolean cameraFirstPerson = minecraft.getCameraEntity() == player
                && minecraft.options.getCameraType().isFirstPerson();
        boolean firstPerson = cameraFirstPerson && !GraceboundConfig.useThirdPersonTrailInFirstPerson;
        double streamLength = Math.max(
                0.6D,
                Math.min(distance, firstPerson ? FIRST_PERSON_DISTANCE : MAX_STREAM_DISTANCE)
        );

        Vec3 right = forward.cross(UP);
        if (right.lengthSqr() < 0.0001D) {
            right = new Vec3(1.0D, 0.0D, 0.0D);
        } else {
            right = right.normalize();
        }
        Vec3 lift = right.cross(forward).normalize();
        Vec3 groundForward = new Vec3(forward.x, 0.0D, forward.z);
        if (groundForward.lengthSqr() < 0.0001D) {
            groundForward = new Vec3(0.0D, 0.0D, 1.0D);
        } else {
            groundForward = groundForward.normalize();
        }

        Vec3 bodyPosition = player.getPosition(partialTick);
        Vec3 origin = new Vec3(
                bodyPosition.x,
                bodyPosition.y + 0.055D + GraceboundConfig.graceVerticalOffset,
                bodyPosition.z
        ).add(groundForward.scale(0.42D + GraceboundConfig.beamOriginOffset))
                .add(right.scale(firstPerson ? -0.12D : 0.0D));
        Vec3 start = origin.add(forward.scale(GraceboundConfig.beamStartDistance));

        if (!state.trailInitialized) {
            state.delayedOrigin = start;
            state.delayedForward = forward;
            state.trailInitialized = true;
        } else if (state.delayedOrigin.distanceToSqr(start) > 6.25D) {
            state.delayedOrigin = start;
            state.delayedForward = forward;
        }

        Vec3 previousDelayedOrigin = state.delayedOrigin;
        Vec3 previousDelayedForward = state.delayedForward;
        state.delayedOrigin = state.delayedOrigin.lerp(start, 0.08D);
        Vec3 mixedForward = state.delayedForward.scale(0.92D).add(forward.scale(0.08D));
        state.delayedForward = mixedForward.lengthSqr() > 0.0001D ? mixedForward.normalize() : forward;
        Vec3 lagOffset = previousDelayedOrigin.subtract(start);
        Vec3 lagLateral = lagOffset.subtract(forward.scale(lagOffset.dot(forward)));
        Vec3 forwardDelta = previousDelayedForward.subtract(forward);
        Vec3 turnLateral = forwardDelta.subtract(forward.scale(forwardDelta.dot(forward))).scale(streamLength * 0.35D);
        Vec3 bendVector = lagLateral.add(turnLateral);
        double baseBendStrength = Mth.clamp(
                player.getDeltaMovement().length() * 4.0D + lagLateral.length() * 2.8D,
                0.0D,
                1.0D
        );
        double bendStrength = firstPerson ? baseBendStrength * 0.75D : baseBendStrength;
        double arrivalStrength = 1.0D - smoothStep(3.0D, 7.0D, rawDistance);
        double verticalCue = Mth.clamp((destination.y - start.y) / 6.0D, -1.0D, 1.0D);
        double callAge = state.callAgeTicks + partialTick;
        double time = level.getGameTime() + partialTick;

        PoseStack poseStack = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        poseStack.pushPose();
        poseStack.translate(-camera.x, -camera.y, -camera.z);
        Matrix4f matrix = poseStack.last().pose();
        VertexConsumer consumer = minecraft.renderBuffers().bufferSource().getBuffer(GRACE_GLOW_RENDER_TYPE);
        renderClassicGrace(
                consumer,
                matrix,
                start,
                destination,
                forward,
                right,
                lift,
                bendVector,
                bendStrength,
                streamLength,
                arrivalStrength,
                verticalCue,
                time,
                callAge,
                state.visibility,
                firstPerson,
                camera
        );
        minecraft.renderBuffers().bufferSource().endBatch(GRACE_GLOW_RENDER_TYPE);
        poseStack.popPose();
    }

    private static void renderClassicGrace(
            VertexConsumer consumer,
            Matrix4f matrix,
            Vec3 start,
            Vec3 destination,
            Vec3 forward,
            Vec3 right,
            Vec3 lift,
            Vec3 bendVector,
            double bendStrength,
            double streamLength,
            double arrivalStrength,
            double verticalCue,
            double time,
            double callAge,
            float intensity,
            boolean firstPerson,
            Vec3 camera) {
        int segments = Math.max(56, (int)Math.ceil(streamLength * 9.0D));
        double revealProgress = smoothStep(0.0D, 14.0D, callAge);
        renderOriginFragments(consumer, matrix, start, forward, right, time, intensity, firstPerson, camera);

        for (int strand = 0; strand < 3; strand++) {
            float strandStrength = switch (strand) {
                case 0 -> 1.0F;
                case 1 -> 0.52F;
                default -> 0.3F;
            };
            float strandWidth = switch (strand) {
                case 0 -> 1.0F;
                case 1 -> 0.8F;
                default -> 0.64F;
            };

            for (int segment = 0; segment < segments; segment++) {
                float progress0 = (float)segment / segments;
                float progress1 = (float)(segment + 1) / segments;
                Vec3 center0 = gracePoint(
                        start, forward, right, lift, bendVector, bendStrength, streamLength,
                        arrivalStrength, verticalCue, time, progress0, strand, firstPerson
                );
                Vec3 center1 = gracePoint(
                        start, forward, right, lift, bendVector, bendStrength, streamLength,
                        arrivalStrength, verticalCue, time, progress1, strand, firstPerson
                );
                Vec3 segmentDirection = center1.subtract(center0);
                segmentDirection = segmentDirection.lengthSqr() > 0.0001D ? segmentDirection.normalize() : forward;
                Vec3 side0 = ribbonSide(segmentDirection, right, center0, camera);
                Vec3 side1 = ribbonSide(segmentDirection, right, center1, camera);

                float reveal0 = (float)(1.0D - smoothStep(revealProgress - 0.045D, revealProgress + 0.015D, progress0));
                float reveal1 = (float)(1.0D - smoothStep(revealProgress - 0.045D, revealProgress + 0.015D, progress1));
                float fade0 = graceFade(progress0) * intensity * reveal0;
                float fade1 = graceFade(progress1) * intensity * reveal1;
                float width0 = graceWidth(progress0) * strandWidth;
                float width1 = graceWidth(progress1) * strandWidth;
                float shimmer0 = 0.88F + 0.12F * (float)(smoothNoise(progress0 * 18.0D - time * 0.012D, strand * 31.0D + 9.0D) * 0.5D + 0.5D);
                float shimmer1 = 0.88F + 0.12F * (float)(smoothNoise(progress1 * 18.0D - time * 0.012D, strand * 31.0D + 9.0D) * 0.5D + 0.5D);

                addRibbonQuad(
                        consumer, matrix, center0, center1, side0, side1,
                        0.072F * width0, 0.072F * width1,
                        255, 142, 24,
                        fade0 * strandStrength * 0.055F,
                        fade1 * strandStrength * 0.055F
                );
                addRibbonQuad(
                        consumer, matrix, center0, center1, side0, side1,
                        0.024F * width0, 0.024F * width1,
                        255, 190, 62,
                        fade0 * strandStrength * 0.28F * shimmer0,
                        fade1 * strandStrength * 0.28F * shimmer1
                );
                addRibbonQuad(
                        consumer, matrix, center0, center1, side0, side1,
                        0.0062F * width0, 0.0062F * width1,
                        255, 249, 218,
                        fade0 * strandStrength * 0.96F * shimmer0,
                        fade1 * strandStrength * 0.96F * shimmer1
                );
            }
        }

        renderMovingSparks(
                consumer, matrix, start, forward, right, lift, bendVector, bendStrength,
                streamLength, arrivalStrength, verticalCue, time, callAge, revealProgress,
                intensity, firstPerson, camera
        );
        renderCallPulses(
                consumer, matrix, start, forward, right, lift, bendVector, bendStrength,
                streamLength, arrivalStrength, verticalCue, time, callAge, revealProgress,
                intensity, firstPerson, camera
        );
        if (arrivalStrength > 0.01D && revealProgress > 0.8D) {
            renderArrivalBloom(
                    consumer, matrix, destination, forward, right,
                    arrivalStrength, time, intensity, camera
            );
        }
    }

    private static Vec3 gracePoint(
            Vec3 start,
            Vec3 forward,
            Vec3 right,
            Vec3 lift,
            Vec3 bendVector,
            double bendStrength,
            double streamLength,
            double arrivalStrength,
            double verticalCue,
            double time,
            float progress,
            int strand,
            boolean firstPerson) {
        double t = progress;
        double eased = t * t * (3.0D - 2.0D * t);
        double middle = Math.sin(Math.PI * t);
        double convergence = Math.pow(Math.max(0.0D, middle), 0.72D);
        double arcScale = firstPerson ? 0.88D : 1.0D;
        double normalEndRise = (0.72D + Math.min(0.7D, streamLength * 0.07D)) * arcScale;
        double endRise = Mth.lerp(arrivalStrength, normalEndRise, 0.02D);
        double crownRise = (0.16D + Math.min(0.32D, streamLength * 0.022D))
                * middle
                * arcScale
                * (1.0D + arrivalStrength * 0.75D);
        double tipProgress = smoothStep(0.52D, 1.0D, t);
        double verticalHook = verticalCue * tipProgress * tipProgress * 0.68D * (1.0D - arrivalStrength * 0.45D);
        Vec3 base = start
                .add(forward.scale(streamLength * t))
                .add(UP.scale(endRise * eased + crownRise + verticalHook))
                .add(bendVector.scale(middle * (0.16D + bendStrength * 0.48D) * arcScale));

        double seed = switch (strand) {
            case 0 -> 11.0D;
            case 1 -> 47.0D;
            default -> 89.0D;
        };
        double separation = switch (strand) {
            case 0 -> 0.22D;
            case 1 -> 1.0D;
            default -> 0.72D;
        };
        double coarseLateral = smoothNoise(t * 5.1D + time * 0.0045D, seed);
        double kinkLateral = smoothNoise(t * 14.0D - time * 0.008D, seed + 17.0D);
        double coarseVertical = smoothNoise(t * 5.8D - time * 0.0035D, seed + 41.0D);
        double kinkVertical = smoothNoise(t * 16.0D + time * 0.006D, seed + 73.0D);
        double lateralOffset = convergence * separation * (coarseLateral * 0.092D + kinkLateral * 0.028D);
        double verticalOffset = convergence * separation * (coarseVertical * 0.052D + kinkVertical * 0.018D);
        return base.add(right.scale(lateralOffset)).add(lift.scale(verticalOffset));
    }

    private static void renderCallPulses(
            VertexConsumer consumer,
            Matrix4f matrix,
            Vec3 start,
            Vec3 forward,
            Vec3 right,
            Vec3 lift,
            Vec3 bendVector,
            double bendStrength,
            double streamLength,
            double arrivalStrength,
            double verticalCue,
            double time,
            double callAge,
            double revealProgress,
            float intensity,
            boolean firstPerson,
            Vec3 camera) {
        for (int pulse = 0; pulse < GraceboundConfig.callPulseCount; pulse++) {
            double pulseAge = callAge - pulse * 14.0D;
            double progress = pulseAge / 34.0D;
            if (progress <= 0.0D || progress >= 1.0D || progress > revealProgress + 0.04D) {
                continue;
            }

            float pathProgress = (float)progress;
            Vec3 center = gracePoint(
                    start, forward, right, lift, bendVector, bendStrength, streamLength,
                    arrivalStrength, verticalCue, time, pathProgress, 0, firstPerson
            );
            Frame frame = graceFrame(
                    start, forward, right, lift, bendVector, bendStrength, streamLength,
                    arrivalStrength, verticalCue, time, pathProgress, center, firstPerson, camera
            );
            float pulseEnvelope = (float)Math.sin(Math.PI * progress) * intensity;
            float scale = firstPerson ? 0.84F : 1.0F;
            addKnotLayer(consumer, matrix, center, frame, 0.14F * scale, 255, 126, 14, pulseEnvelope * 0.08F);
            addKnotLayer(consumer, matrix, center, frame, 0.055F * scale, 255, 192, 58, pulseEnvelope * 0.42F);
            addKnotLayer(consumer, matrix, center, frame, 0.017F * scale, 255, 252, 228, pulseEnvelope);
        }
    }

    private static void renderMovingSparks(
            VertexConsumer consumer,
            Matrix4f matrix,
            Vec3 start,
            Vec3 forward,
            Vec3 right,
            Vec3 lift,
            Vec3 bendVector,
            double bendStrength,
            double streamLength,
            double arrivalStrength,
            double verticalCue,
            double time,
            double callAge,
            double revealProgress,
            float intensity,
            boolean firstPerson,
            Vec3 camera) {
        for (int sparkIndex = 0; sparkIndex < 5; sparkIndex++) {
            double speed = 0.0054D + sparkIndex * 0.00045D;
            float progress = (float)(0.05D + Mth.frac(time * speed + sparkIndex * 0.193D) * 0.88D);
            if (progress > revealProgress) {
                continue;
            }

            Vec3 center = gracePoint(
                    start, forward, right, lift, bendVector, bendStrength, streamLength,
                    arrivalStrength, verticalCue, time, progress, 0, firstPerson
            );
            Frame frame = graceFrame(
                    start, forward, right, lift, bendVector, bendStrength, streamLength,
                    arrivalStrength, verticalCue, time, progress, center, firstPerson, camera
            );
            float breathing = 0.75F + 0.25F * (float)(Math.sin(callAge * 0.12D + sparkIndex * 2.31D) * 0.5D + 0.5D);
            float alpha = graceFade(progress) * intensity * breathing;
            float scale = firstPerson ? 0.8F : 1.0F;
            addKnotLayer(consumer, matrix, center, frame, 0.045F * scale, 255, 174, 40, alpha * 0.13F);
            addKnotLayer(consumer, matrix, center, frame, 0.012F * scale, 255, 244, 194, alpha * 0.82F);

            double peel = 0.035D + sparkIndex * 0.006D;
            Vec3 mote = center
                    .add(frame.side().scale(Math.sin(time * 0.043D + sparkIndex * 1.9D) * peel))
                    .add(frame.up().scale(0.02D + Math.cos(time * 0.039D + sparkIndex) * peel * 0.42D));
            addKnotLayer(consumer, matrix, mote, frame, 0.0055F * scale, 255, 226, 138, alpha * 0.48F);
        }
    }

    private static Frame graceFrame(
            Vec3 start,
            Vec3 forward,
            Vec3 right,
            Vec3 lift,
            Vec3 bendVector,
            double bendStrength,
            double streamLength,
            double arrivalStrength,
            double verticalCue,
            double time,
            float progress,
            Vec3 center,
            boolean firstPerson,
            Vec3 camera) {
        float before = Math.max(0.0F, progress - 0.006F);
        float after = Math.min(1.0F, progress + 0.006F);
        Vec3 tangent = gracePoint(
                start, forward, right, lift, bendVector, bendStrength, streamLength,
                arrivalStrength, verticalCue, time, after, 0, firstPerson
        ).subtract(gracePoint(
                start, forward, right, lift, bendVector, bendStrength, streamLength,
                arrivalStrength, verticalCue, time, before, 0, firstPerson
        ));
        tangent = tangent.lengthSqr() > 0.0001D ? tangent.normalize() : forward;
        Vec3 side = ribbonSide(tangent, right, center, camera);
        Vec3 localUp = side.cross(tangent);
        localUp = localUp.lengthSqr() > 0.0001D ? localUp.normalize() : lift;
        return new Frame(tangent, side, localUp);
    }

    private static void renderArrivalBloom(
            VertexConsumer consumer,
            Matrix4f matrix,
            Vec3 destination,
            Vec3 forward,
            Vec3 fallbackRight,
            double arrivalStrength,
            double time,
            float intensity,
            Vec3 camera) {
        Vec3 center = new Vec3(destination.x, destination.y - 0.42D, destination.z);
        int segments = 34;
        for (int segment = 0; segment < segments; segment++) {
            float t0 = (float)segment / segments;
            float t1 = (float)(segment + 1) / segments;
            Vec3 point0 = arrivalSpiralPoint(center, t0, time);
            Vec3 point1 = arrivalSpiralPoint(center, t1, time);
            Vec3 tangent = point1.subtract(point0);
            tangent = tangent.lengthSqr() > 0.0001D ? tangent.normalize() : forward;
            Vec3 side0 = ribbonSide(tangent, fallbackRight, point0, camera);
            Vec3 side1 = ribbonSide(tangent, fallbackRight, point1, camera);
            float fade0 = (float)(Math.sin(Math.PI * t0) * arrivalStrength) * intensity;
            float fade1 = (float)(Math.sin(Math.PI * t1) * arrivalStrength) * intensity;
            addRibbonQuad(consumer, matrix, point0, point1, side0, side1, 0.045F, 0.045F, 255, 140, 24, fade0 * 0.05F, fade1 * 0.05F);
            addRibbonQuad(consumer, matrix, point0, point1, side0, side1, 0.015F, 0.015F, 255, 194, 70, fade0 * 0.3F, fade1 * 0.3F);
            addRibbonQuad(consumer, matrix, point0, point1, side0, side1, 0.004F, 0.004F, 255, 250, 220, fade0 * 0.86F, fade1 * 0.86F);
        }
    }

    private static Vec3 arrivalSpiralPoint(Vec3 center, float progress, double time) {
        double angle = progress * Math.PI * 3.5D + time * 0.018D;
        double radius = 0.34D * (1.0D - progress) + 0.025D;
        double height = 0.34D * (1.0D - progress);
        return center.add(Math.cos(angle) * radius, height, Math.sin(angle) * radius);
    }

    private static void renderOriginFragments(
            VertexConsumer consumer,
            Matrix4f matrix,
            Vec3 start,
            Vec3 forward,
            Vec3 fallbackRight,
            double time,
            float intensity,
            boolean firstPerson,
            Vec3 camera) {
        Vec3 groundForward = new Vec3(forward.x, 0.0D, forward.z);
        if (groundForward.lengthSqr() < 0.0001D) {
            groundForward = new Vec3(0.0D, 0.0D, 1.0D);
        } else {
            groundForward = groundForward.normalize();
        }
        Vec3 groundRight = new Vec3(-groundForward.z, 0.0D, groundForward.x);
        Vec3 originCenter = start.add(0.0D, 0.012D, 0.0D);

        for (int fragment = 0; fragment < 4; fragment++) {
            double angle = fragment * 2.17D + 0.4D;
            double fragmentRadius = 0.045D + fragment * 0.018D;
            Vec3 base = originCenter
                    .add(groundRight.scale(Math.cos(angle) * fragmentRadius))
                    .add(groundForward.scale(Math.sin(angle) * fragmentRadius));
            double height = (firstPerson ? 0.08D : 0.11D) + fragment * 0.026D;
            Vec3 top = base.add(UP.scale(height));
            Vec3 fragmentCenter = base.lerp(top, 0.5D);
            Vec3 side = ribbonSide(UP, fallbackRight, fragmentCenter, camera);
            float flicker = 0.7F + 0.3F * (float)(Math.sin(time * 0.09D + fragment * 1.83D) * 0.5D + 0.5D);
            addRibbonQuad(consumer, matrix, base, top, side, side, 0.018F, 0.003F, 255, 164, 42, intensity * flicker * 0.12F, 0.0F);
            addRibbonQuad(consumer, matrix, base, top, side, side, 0.0045F, 0.001F, 255, 244, 196, intensity * flicker * 0.72F, 0.0F);
        }
    }

    private static void addKnotLayer(
            VertexConsumer consumer,
            Matrix4f matrix,
            Vec3 center,
            Frame frame,
            float radius,
            int red,
            int green,
            int blue,
            float alpha) {
        addRibbonQuad(
                consumer,
                matrix,
                center.subtract(frame.tangent().scale(radius * 1.8F)),
                center.add(frame.tangent().scale(radius * 1.8F)),
                frame.side(),
                frame.side(),
                radius * 0.52F,
                radius * 0.52F,
                red,
                green,
                blue,
                alpha,
                alpha
        );
        addRibbonQuad(
                consumer,
                matrix,
                center.subtract(frame.up().scale(radius)),
                center.add(frame.up().scale(radius)),
                frame.side(),
                frame.side(),
                radius * 0.72F,
                radius * 0.72F,
                red,
                green,
                blue,
                alpha * 0.82F,
                alpha * 0.82F
        );
    }

    private static float graceFade(float progress) {
        double head = smoothStep(0.0D, 0.075D, progress);
        double tail = 1.0D - smoothStep(0.83D, 1.0D, progress);
        return (float)(head * tail);
    }

    private static float graceWidth(float progress) {
        double shifted = Math.sin(Math.PI * Math.pow(progress, 0.86D));
        return (float)(0.58D + Math.max(0.0D, shifted) * 0.62D);
    }

    private static Vec3 ribbonSide(Vec3 forward, Vec3 fallbackRight, Vec3 center, Vec3 camera) {
        Vec3 toCamera = camera.subtract(center);
        Vec3 side = forward.cross(toCamera);
        return side.lengthSqr() < 0.0001D ? fallbackRight : side.normalize();
    }

    private static void addRibbonQuad(
            VertexConsumer consumer,
            Matrix4f matrix,
            Vec3 start,
            Vec3 end,
            Vec3 sideStart,
            Vec3 sideEnd,
            float widthStart,
            float widthEnd,
            int red,
            int green,
            int blue,
            float alphaStart,
            float alphaEnd) {
        Vec3 startLeft = start.subtract(sideStart.scale(widthStart));
        Vec3 startRight = start.add(sideStart.scale(widthStart));
        Vec3 endLeft = end.subtract(sideEnd.scale(widthEnd));
        Vec3 endRight = end.add(sideEnd.scale(widthEnd));
        int startAlpha = Mth.clamp((int)(alphaStart * 255.0F), 0, 255);
        int endAlpha = Mth.clamp((int)(alphaEnd * 255.0F), 0, 255);

        addVertex(consumer, matrix, startLeft, red, green, blue, startAlpha);
        addVertex(consumer, matrix, endLeft, red, green, blue, endAlpha);
        addVertex(consumer, matrix, endRight, red, green, blue, endAlpha);
        addVertex(consumer, matrix, startRight, red, green, blue, startAlpha);
        addVertex(consumer, matrix, startRight, red, green, blue, startAlpha);
        addVertex(consumer, matrix, endRight, red, green, blue, endAlpha);
        addVertex(consumer, matrix, endLeft, red, green, blue, endAlpha);
        addVertex(consumer, matrix, startLeft, red, green, blue, startAlpha);
    }

    private static void addVertex(
            VertexConsumer consumer,
            Matrix4f matrix,
            Vec3 point,
            int red,
            int green,
            int blue,
            int alpha) {
        consumer.addVertex(matrix, (float)point.x, (float)point.y, (float)point.z)
                .setColor(red, green, blue, alpha);
    }

    private static double smoothNoise(double coordinate, double seed) {
        double cell = Math.floor(coordinate);
        double local = coordinate - cell;
        double blend = local * local * (3.0D - 2.0D * local);
        return Mth.lerp(blend, signedNoise(cell, seed), signedNoise(cell + 1.0D, seed));
    }

    private static double signedNoise(double cell, double seed) {
        return pseudoRandom(cell * 12.9898D + seed * 78.233D) * 2.0D - 1.0D;
    }

    private static double pseudoRandom(double value) {
        return Mth.frac(Math.sin(value) * 43758.5453123D);
    }

    private static double smoothStep(double edge0, double edge1, double value) {
        if (edge0 == edge1) {
            return value < edge0 ? 0.0D : 1.0D;
        }
        double t = Mth.clamp((value - edge0) / (edge1 - edge0), 0.0D, 1.0D);
        return t * t * (3.0D - 2.0D * t);
    }

    private record Frame(Vec3 tangent, Vec3 side, Vec3 up) {
    }
}
