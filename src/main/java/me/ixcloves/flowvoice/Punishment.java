package me.ixcloves.flowvoice;

import java.util.UUID;

public final class Punishment {
    public enum Type { BAN, MUTE }

    final String id;
    final Type type;
    final UUID uuid;
    final String name, reason, staff;
    final long created, expires; // expires -1 = permanent
    volatile String removedBy;
    volatile long removedAt;

    Punishment(String id, Type type, UUID uuid, String name, String reason, String staff, long created, long expires) {
        this.id = id;
        this.type = type;
        this.uuid = uuid;
        this.name = name;
        this.reason = reason;
        this.staff = staff;
        this.created = created;
        this.expires = expires;
    }

    boolean active() {
        return removedBy == null && (expires == -1 || expires > System.currentTimeMillis());
    }
}
