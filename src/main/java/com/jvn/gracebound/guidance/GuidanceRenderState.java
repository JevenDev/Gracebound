package com.jvn.gracebound.guidance;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public final class GuidanceRenderState {
    private static final Set<UUID> remoteActiveCalls = new HashSet<>();
    private static int localCallTicksRemaining;
    private static int localCallDurationTicks;

    private GuidanceRenderState() {
    }

    public static void beginLocalCall(int durationTicks) {
        localCallDurationTicks = Math.max(1, durationTicks);
        localCallTicksRemaining = localCallDurationTicks;
    }

    public static boolean isLocalCallActive() {
        return localCallTicksRemaining > 0;
    }

    public static int localCallAgeTicks() {
        return Math.max(0, localCallDurationTicks - localCallTicksRemaining);
    }

    public static boolean tickLocalCall() {
        if (localCallTicksRemaining <= 0) {
            return false;
        }

        localCallTicksRemaining--;
        return localCallTicksRemaining == 0;
    }

    public static boolean isRemoteCallActive(UUID playerId) {
        return remoteActiveCalls.contains(playerId);
    }

    public static void setRemoteCallActive(UUID playerId, boolean active) {
        if (active) {
            remoteActiveCalls.add(playerId);
        } else {
            remoteActiveCalls.remove(playerId);
        }
    }

    public static void resetClientState() {
        localCallTicksRemaining = 0;
        localCallDurationTicks = 0;
        remoteActiveCalls.clear();
    }
}
