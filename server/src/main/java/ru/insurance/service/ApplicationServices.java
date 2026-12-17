package ru.insurance.service;

import ru.insurance.config.AppConfig;
import ru.insurance.db.Database;
import ru.insurance.repository.AuditRepository;
import ru.insurance.repository.InsuranceRepository;
import ru.insurance.repository.RoleRequestRepository;
import ru.insurance.repository.SessionRepository;
import ru.insurance.repository.StatisticsRepository;
import ru.insurance.repository.UserRepository;

public final class ApplicationServices {
    private final AppConfig config;
    private final AuditService audit;
    private final AuthService auth;
    private final RoleRequestService roleRequests;
    private final InsuranceService insurance;
    private final UserService users;
    private final ReportService reports;

    public ApplicationServices(Database database, AppConfig config) {
        this.config = config;
        UserRepository userRepository = new UserRepository(database);
        SessionRepository sessionRepository = new SessionRepository(database);
        RoleRequestRepository roleRequestRepository = new RoleRequestRepository(database);
        AuditRepository auditRepository = new AuditRepository(database);
        InsuranceRepository insuranceRepository = new InsuranceRepository(database);
        StatisticsRepository statisticsRepository = new StatisticsRepository(database);

        this.audit = new AuditService(database, auditRepository);
        this.auth = new AuthService(database, config, userRepository, sessionRepository, roleRequestRepository, audit);
        this.roleRequests = new RoleRequestService(database, roleRequestRepository, userRepository,
                sessionRepository, audit);
        this.insurance = new InsuranceService(database, insuranceRepository, audit);
        this.users = new UserService(database, userRepository, sessionRepository, roleRequestRepository, audit);
        this.reports = new ReportService(database, statisticsRepository, auditRepository);
    }

    public AppConfig config() { return config; }
    public AuditService audit() { return audit; }
    public AuthService auth() { return auth; }
    public RoleRequestService roleRequests() { return roleRequests; }
    public InsuranceService insurance() { return insurance; }
    public UserService users() { return users; }
    public ReportService reports() { return reports; }
}
