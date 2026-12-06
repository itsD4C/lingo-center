package com.lingo.logging;

import java.util.List;

/**
 * Abstraction for persisting audit trail records of system mutations.
 */
public interface AuditLogger {
    void log(String action, String entityType, String entityId, String detail);

    void logBatch(List<AuditEntry> entries);

    List<String> readRecentLogs(int maxLines);

    int clearLogs();
}
