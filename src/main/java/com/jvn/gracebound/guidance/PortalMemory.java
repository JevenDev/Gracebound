package com.jvn.gracebound.guidance;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class PortalMemory {
    private static final Map<PortalRoute, GlobalPos> portalOrigins = new HashMap<>();
    private static ResourceKey<Level> lastDimension;
    private static Vec3 lastPosition;

    private PortalMemory() {
    }

    public static void clientTick(Player player) {
        ResourceKey<Level> currentDimension = player.level().dimension();
        Vec3 currentPosition = player.position();
        boolean hasPortalEvidence = player.isOnPortalCooldown();

        if (lastDimension != null
                && lastPosition != null
                && !lastDimension.equals(currentDimension)
                && hasPortalEvidence) {
            GlobalPos sourcePortal = GlobalPos.of(lastDimension, blockPosition(lastPosition));
            GlobalPos destinationPortal = GlobalPos.of(currentDimension, blockPosition(currentPosition));
            portalOrigins.put(new PortalRoute(lastDimension, currentDimension), sourcePortal);
            portalOrigins.put(new PortalRoute(currentDimension, lastDimension), destinationPortal);
        }

        lastDimension = currentDimension;
        lastPosition = currentPosition;
    }

    public static Optional<GlobalPos> findFirstPortalToward(
            ResourceKey<Level> currentDimension,
            ResourceKey<Level> targetDimension) {
        if (currentDimension.equals(targetDimension)) {
            return Optional.empty();
        }

        Queue<RouteSearch> open = new ArrayDeque<>();
        Set<ResourceKey<Level>> visited = new HashSet<>();
        open.add(new RouteSearch(currentDimension, null));
        visited.add(currentDimension);

        while (!open.isEmpty()) {
            RouteSearch search = open.remove();
            for (Map.Entry<PortalRoute, GlobalPos> entry : portalOrigins.entrySet()) {
                PortalRoute route = entry.getKey();
                if (!route.from().equals(search.dimension()) || visited.contains(route.to())) {
                    continue;
                }

                GlobalPos firstPortal = search.firstPortal() == null ? entry.getValue() : search.firstPortal();
                if (route.to().equals(targetDimension)) {
                    return Optional.of(firstPortal);
                }

                visited.add(route.to());
                open.add(new RouteSearch(route.to(), firstPortal));
            }
        }

        return Optional.empty();
    }

    public static void clearClientSession() {
        portalOrigins.clear();
        lastDimension = null;
        lastPosition = null;
    }

    private static BlockPos blockPosition(Vec3 position) {
        return BlockPos.containing(position.x, position.y, position.z);
    }

    private record PortalRoute(ResourceKey<Level> from, ResourceKey<Level> to) {
    }

    private record RouteSearch(ResourceKey<Level> dimension, GlobalPos firstPortal) {
    }
}
