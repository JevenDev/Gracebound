package com.jvn.gracebound.guidance;

import com.jvn.gracebound.config.GraceboundConfig;
import com.jvn.gracebound.settings.GraceboundSettingsView;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CompassItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.level.Level;

public final class GuidanceTargetResolver {
    private GuidanceTargetResolver() {
    }

    public static TargetResolution resolve(Player player) {
        return resolve(player, true);
    }

    public static TargetResolution resolveHeldOnly(Player player) {
        return resolve(player, false);
    }

    private static TargetResolution resolve(Player player, boolean includeDeathFallback) {
        if (includeDeathFallback && RuntimeGuidanceState.mode() == GuidanceMode.OFF) {
            return TargetResolution.none();
        }

        TargetResolution heldTarget = resolveHeldCompasses(player, includeDeathFallback);
        if (heldTarget.target().isPresent() || heldTarget.crossDimensionTarget().isPresent()) {
            return heldTarget;
        }

        if (!includeDeathFallback
                || !GraceboundSettingsView.showDeathGuidanceWithoutRecoveryCompassEnabled()) {
            return TargetResolution.none();
        }

        return RuntimeGuidanceState.defaultDeathGuidanceTarget()
                .map(pos -> resolveGlobalPosition(player, pos, GuidanceTarget.Source.DEATH_GUIDANCE))
                .orElseGet(TargetResolution::none);
    }

    private static TargetResolution resolveHeldCompasses(Player player, boolean allowPortalRoutes) {
        if (GraceboundConfig.showLodestoneGuidance) {
            TargetResolution lodestone = resolveHands(player, GuidanceTarget.Source.LODESTONE_COMPASS, allowPortalRoutes);
            if (lodestone.target().isPresent() || lodestone.crossDimensionTarget().isPresent()) {
                return lodestone;
            }
        }

        if (GraceboundConfig.showRecoveryCompassGuidance) {
            TargetResolution recovery = resolveHands(player, GuidanceTarget.Source.RECOVERY_COMPASS, allowPortalRoutes);
            if (recovery.target().isPresent() || recovery.crossDimensionTarget().isPresent()) {
                return recovery;
            }
        }

        if (!GraceboundConfig.showRegularCompassGuidance) {
            return TargetResolution.none();
        }

        return resolveHands(player, GuidanceTarget.Source.REGULAR_COMPASS, allowPortalRoutes);
    }

    private static TargetResolution resolveHands(Player player, GuidanceTarget.Source source, boolean allowPortalRoutes) {
        TargetResolution mainHand = resolveCompassStack(player, player.getItemInHand(InteractionHand.MAIN_HAND), source, allowPortalRoutes);
        return mainHand.target().isPresent() || mainHand.crossDimensionTarget().isPresent()
                ? mainHand
                : resolveCompassStack(player, player.getItemInHand(InteractionHand.OFF_HAND), source, allowPortalRoutes);
    }

    private static TargetResolution resolveCompassStack(
            Player player,
            ItemStack stack,
            GuidanceTarget.Source source,
            boolean allowPortalRoutes) {
        if (source == GuidanceTarget.Source.LODESTONE_COMPASS) {
            return resolveLodestoneCompass(player, stack, allowPortalRoutes);
        }

        if (source == GuidanceTarget.Source.RECOVERY_COMPASS && stack.is(Items.RECOVERY_COMPASS)) {
            return player.getLastDeathLocation()
                    .map(pos -> resolveGlobalPosition(player, pos, GuidanceTarget.Source.RECOVERY_COMPASS, allowPortalRoutes))
                    .orElseGet(TargetResolution::none);
        }

        if (source == GuidanceTarget.Source.REGULAR_COMPASS && stack.is(Items.COMPASS) && !stack.has(DataComponents.LODESTONE_TRACKER)) {
            GlobalPos spawn = CompassItem.getSpawnPosition(player.level());
            if (spawn != null) {
                return resolveGlobalPosition(player, spawn, GuidanceTarget.Source.REGULAR_COMPASS, allowPortalRoutes);
            }

            // Vanilla regular compasses only have a real spawn target in natural dimensions (Overworld).
            // In Nether/End they still represent an "across-dimension" limitation to world spawn.
            if (player.level().dimension() != Level.OVERWORLD) {
                return resolveGlobalPosition(
                        player,
                        GlobalPos.of(Level.OVERWORLD, BlockPos.ZERO),
                        GuidanceTarget.Source.REGULAR_COMPASS,
                        allowPortalRoutes
                );
            }
        }

        return TargetResolution.none();
    }

    private static TargetResolution resolveLodestoneCompass(Player player, ItemStack stack, boolean allowPortalRoutes) {
        if (!stack.is(Items.COMPASS)) {
            return TargetResolution.none();
        }

        LodestoneTracker tracker = stack.get(DataComponents.LODESTONE_TRACKER);
        Optional<GlobalPos> target = tracker == null ? Optional.empty() : tracker.target();
        return target.map(pos -> resolveGlobalPosition(player, pos, GuidanceTarget.Source.LODESTONE_COMPASS, allowPortalRoutes))
                .orElseGet(TargetResolution::none);
    }

    private static TargetResolution resolveGlobalPosition(
            Player player,
            GlobalPos target,
            GuidanceTarget.Source source) {
        return resolveGlobalPosition(player, target, source, true);
    }

    private static TargetResolution resolveGlobalPosition(
            Player player,
            GlobalPos target,
            GuidanceTarget.Source source,
            boolean allowPortalRoutes) {
        if (inSameDimension(player, target)) {
            return TargetResolution.found(new GuidanceTarget(target, source));
        }

        if (!allowPortalRoutes) {
            return TargetResolution.crossDimension(target, source);
        }

        return PortalMemory.findFirstPortalToward(player.level().dimension(), target.dimension())
                .map(portal -> TargetResolution.found(new GuidanceTarget(portal, GuidanceTarget.Source.PORTAL_ROUTE)))
                .orElseGet(() -> TargetResolution.crossDimension(target, source));
    }

    private static boolean inSameDimension(Player player, GlobalPos target) {
        Level level = player.level();
        return target.dimension().equals(level.dimension());
    }
}
