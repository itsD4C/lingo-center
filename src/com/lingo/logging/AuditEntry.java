package com.lingo.logging;

import java.util.Objects;

/**
 * Immutable audit record for tracking additions, updates, deletions, and imports.
 */
public final class AuditEntry {
    private final String action;
    private final String entityType;
    private final String entityId;
    private final String detail;

    public AuditEntry(String action, String entityType, String entityId, String detail) {
        this.action = Objects.requireNonNull(action, "action");
        this.entityType = Objects.requireNonNull(entityType, "entityType");
        this.entityId = entityId == null ? "-" : entityId;
        this.detail = detail == null ? "" : detail;
    }

    public String getAction() {
        return action;
    }

    public String getEntityType() {
        return entityType;
    }

    public String getEntityId() {
        return entityId;
    }

    public String getDetail() {
        return detail;
    }
}
