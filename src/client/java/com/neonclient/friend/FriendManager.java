package com.neonclient.friend;

import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.passive.PassiveEntity;
import net.minecraft.entity.player.PlayerEntity;

import java.util.Collection;
import java.util.Collections;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/**
 * Case-insensitive friend registry and entity-type target filter shared across
 * Combat and Render modules.
 */
public class FriendManager {
    private final Set<String> friends = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);

    public synchronized boolean add(String name) {
        String normalized = normalize(name);
        if (normalized == null) {
            return false;
        }
        return friends.add(normalized);
    }

    public synchronized boolean remove(String name) {
        String normalized = normalize(name);
        if (normalized == null) {
            return false;
        }
        return friends.remove(normalized);
    }

    public synchronized boolean isFriend(String name) {
        String normalized = normalize(name);
        return normalized != null && friends.contains(normalized);
    }

    public synchronized Set<String> getFriends() {
        return Collections.unmodifiableSet(new TreeSet<>(friends));
    }

    public synchronized void setFriends(Collection<String> names) {
        friends.clear();
        if (names != null) {
            for (String name : names) {
                String normalized = normalize(name);
                if (normalized != null) {
                    friends.add(normalized);
                }
            }
        }
    }

    public synchronized void clear() {
        friends.clear();
    }

    public boolean matchesFilter(
            Entity entity,
            boolean includePlayers,
            boolean includeHostiles,
            boolean includePassives,
            boolean ignoreFriends
    ) {
        if (entity == null) {
            return false;
        }
        if (entity instanceof PlayerEntity player) {
            if (!includePlayers) {
                return false;
            }
            if (ignoreFriends && isFriend(player.getGameProfile().name())) {
                return false;
            }
            return true;
        }
        if (entity instanceof HostileEntity) {
            return includeHostiles;
        }
        if (entity instanceof PassiveEntity) {
            return includePassives;
        }
        return false;
    }

    private static String normalize(String name) {
        if (name == null) {
            return null;
        }
        String trimmed = name.trim();
        return trimmed.isEmpty() ? null : trimmed.toLowerCase(Locale.ROOT);
    }
}
