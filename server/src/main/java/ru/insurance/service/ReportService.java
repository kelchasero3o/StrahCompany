package ru.insurance.service;

import ru.insurance.common.Validation;
import ru.insurance.db.Database;
import ru.insurance.model.AuthUser;
import ru.insurance.repository.AuditRepository;
import ru.insurance.repository.StatisticsRepository;

import java.util.List;
import java.util.Map;

public final class ReportService {
    private final Database database;
    private final StatisticsRepository statisticsRepository;
    private final AuditRepository auditRepository;

    public ReportService(Database database, StatisticsRepository statisticsRepository,
                         AuditRepository auditRepository) {
        this.database = database;
        this.statisticsRepository = statisticsRepository;
        this.auditRepository = auditRepository;
    }

    public Map<String, Object> statistics(AuthUser user) {
        Long clientId = user.role().equals("client") ? user.id() : null;
        return database.withConnection(connection -> statisticsRepository.dashboard(connection, clientId));
    }

    public Map<String, Object> overview() {
        return database.withConnection(connection -> statisticsRepository.dashboard(connection, null));
    }

    public List<Map<String, Object>> audit(int limit) {
        int safeLimit = Math.min(300, Math.max(1, limit));
        return database.withConnection(connection -> auditRepository.list(connection, safeLimit));
    }
}
