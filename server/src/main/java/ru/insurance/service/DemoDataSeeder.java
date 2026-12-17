package ru.insurance.service;

import ru.insurance.common.SecurityUtils;
import ru.insurance.config.AppConfig;
import ru.insurance.db.Database;
import ru.insurance.security.PasswordHasher;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.Year;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class DemoDataSeeder {
    private final Database database;
    private final AppConfig config;

    public DemoDataSeeder(Database database, AppConfig config) {
        this.database = database;
        this.config = config;
    }

    public void seedIfEnabled() {
        if (!config.demoDataEnabled()) return;
        String configuredPassword = config.demoAccountPassword();
        String password = configuredPassword.isBlank() ? SecurityUtils.randomToken(18) : configuredPassword;
        List<String> usersCreated = new ArrayList<>();

        boolean seeded = database.inTransaction(connection -> {
            if (exists(connection, "SELECT 1 FROM demo_seed_marker WHERE marker='coursework-demo-v1'")) {
                return false;
            }

            long clientId = insertUser(connection, "demo_client", "Иван Демонстрационный", password, "client");
            usersCreated.add("demo_client");
            long managerId = insertUser(connection, "demo_manager", "Мария Менеджерова", password, "manager");
            usersCreated.add("demo_manager");
            long adminId = insertUser(connection, "demo_admin", "Алексей Администраторов", password, "admin");
            usersCreated.add("demo_admin");
            long pendingId = insertUser(connection, "demo_pending", "Сергей Кандидатов", password, "client");
            usersCreated.add("demo_pending");

            Map<String, Long> types = seedObjectTypes(connection);
            Map<String, Long> products = seedProducts(connection, types);
            long car = insertObject(connection, clientId, types.get("vehicle"),
                    "Lada Vesta · А123ВС 77",
                    "{\"make\":\"Lada\",\"model\":\"Vesta\",\"registrationNumber\":\"А123ВС 77\","
                            + "\"vin\":\"XTA2112409B123456\",\"year\":2021,\"enginePower\":106,\"value\":1650000}");
            long apartment = insertObject(connection, clientId, types.get("real_estate"),
                    "Квартира на Лесной",
                    "{\"address\":\"г. Москва, ул. Лесная, д. 10\",\"area\":54.2,\"value\":9300000}");
            long insuredLife = insertObject(connection, clientId, types.get("life"),
                    "Страхование жизни семьи",
                    "{\"insuredName\":\"Мария Демонстрационная\",\"insuredValue\":2000000}");
            long pet = insertObject(connection, clientId, types.get("pet"),
                    "Собака Рекс",
                    "{\"petType\":\"Собака\",\"breed\":\"Корги\",\"age\":4,\"value\":85000}");

            long newApplication = insertApplication(connection, clientId, car, products.get("osago"),
                    "new", new BigDecimal("2348.00"), "Демо-заявка: ожидает принятия в работу", "");
            long inProgressApplication = insertApplication(connection, clientId, car, products.get("kasko"),
                    "in_progress", new BigDecimal("57750.00"), "Демо-заявка: проверяются данные автомобиля",
                    "Запрошены дополнительные сведения");
            long reviewApplication = insertApplication(connection, clientId, apartment, products.get("home"),
                    "under_review", new BigDecimal("11660.00"), "Демо-заявка: квартира",
                    "Документы переданы на проверку");
            long rejectedApplication = insertApplication(connection, clientId, insuredLife, products.get("life"),
                    "rejected", new BigDecimal("3900.00"), "Демо-заявка: страхование жизни",
                    "Не хватает сведений о застрахованном лице");
            long activeApplication = insertApplication(connection, clientId, apartment, products.get("home"),
                    "approved", new BigDecimal("11660.00"), "Демо-полис: действующий", "Заявка одобрена");
            long activePolicy = insertPolicy(connection, activeApplication, clientId, apartment,
                    products.get("home"), "DEMO-" + Year.now().getValue() + "-000001",
                    LocalDate.now().minusDays(15), LocalDate.now().plusDays(350),
                    new BigDecimal("11660.00"), null);
            long expiredApplication = insertApplication(connection, clientId, car, products.get("osago"),
                    "approved", new BigDecimal("2348.00"), "Демо-полис: истёкший", "Заявка одобрена");
            long expiredPolicy = insertPolicy(connection, expiredApplication, clientId, car,
                    products.get("osago"), "DEMO-" + Year.now().getValue() + "-000002",
                    LocalDate.now().minusYears(1), LocalDate.now().minusDays(40),
                    new BigDecimal("2348.00"), null);

            long newClaim = insertClaim(connection, activePolicy, clientId,
                    "Демо-страховой случай: повреждение окна во время непогоды.", "new", null, "");
            insertClaim(connection, activePolicy, clientId,
                    "Демо-страховой случай: повреждение отделки квартиры.", "in_progress", null,
                    "Ожидаются подтверждающие документы.");
            long closedClaim = insertClaim(connection, expiredPolicy, clientId,
                    "Демо-страховой случай: обращение закрыто с назначенной выплатой.", "closed",
                    new BigDecimal("18000.00"), "Демо-выплата назначена: 18 000 ₽.");

            insertRoleRequest(connection, pendingId);
            insertSeedAudit(connection, clientId, "demo_client_registered", "user", clientId,
                    "Демо-событие: создан клиентский аккаунт.");
            insertSeedAudit(connection, managerId, "demo_application_reviewed", "policy_application",
                    inProgressApplication, "Демо-событие: заявка взята менеджером в работу.");
            insertSeedAudit(connection, managerId, "demo_policy_issued", "insurance_policy", activePolicy,
                    "Демо-событие: выпущен учебный полис квартиры.");
            insertSeedAudit(connection, adminId, "demo_catalog_updated", "insurance_product",
                    products.get("osago"), "Демо-событие: каталог страховых продуктов готов.");
            insertSeedAudit(connection, clientId, "demo_claim_submitted", "insurance_claim", newClaim,
                    "Демо-событие: заявка на страховую выплату создана.");
            insertSeedAudit(connection, managerId, "demo_claim_closed", "insurance_claim", closedClaim,
                    "Демо-событие: показан пример закрытого страхового случая.");
            insert(connection, "INSERT INTO demo_seed_marker(marker) VALUES ('coursework-demo-v1')");
            return true;
        });

        if (seeded) {
            System.out.println("============================================================");
            System.out.println("Coursework demo accounts (local demonstration only):");
            System.out.println("demo_client / " + password + " (Клиент)");
            System.out.println("demo_manager / " + password + " (Менеджер)");
            System.out.println("demo_admin / " + password + " (Администратор)");
            System.out.println("demo_pending / " + password + " (Клиент; заявка роли ожидает CEO)");
            System.out.println("CEO password is set separately by BOOTSTRAP_ADMIN_PASSWORD.");
            System.out.println("============================================================");
        }
    }

    private static Map<String, Long> seedObjectTypes(Connection connection) throws SQLException {
        String[][] rows = {
                {"vehicle", "Автомобиль и транспорт", "Легковые автомобили, мотоциклы и другой транспорт"},
                {"real_estate", "Недвижимость", "Квартира, дом, земля или коммерческая недвижимость"},
                {"life", "Жизнь", "Страхование жизни и здоровья"},
                {"health", "Здоровье", "ДМС и страхование медицинских расходов"},
                {"travel", "Путешествия", "Страхование путешественников и поездок"},
                {"pet", "Домашние животные", "Страхование питомцев"},
                {"liability", "Ответственность", "Гражданская и профессиональная ответственность"},
                {"cargo", "Груз и перевозки", "Грузы, перевозки и логистические риски"},
                {"business", "Бизнес", "Имущество и риски организаций"},
                {"agriculture", "Сельское хозяйство", "Урожай, животные и агрориски"},
                {"valuables", "Ценности", "Техника, оборудование и ценные вещи"},
                {"other", "Другое", "Дополнительные объекты страхования"}
        };
        Map<String, Long> result = new LinkedHashMap<>();
        for (String[] row : rows) {
            try (PreparedStatement ps = connection.prepareStatement("""
                    INSERT INTO insurance_object_type(code, name, description)
                    VALUES (?, ?, ?) ON CONFLICT (code) DO NOTHING
                    """)) {
                ps.setString(1, row[0]);
                ps.setString(2, row[1]);
                ps.setString(3, row[2]);
                ps.executeUpdate();
            }
            result.put(row[0], id(connection,
                    "SELECT id FROM insurance_object_type WHERE code=?", row[0]));
        }
        return result;
    }

    private static Map<String, Long> seedProducts(Connection connection, Map<String, Long> types)
            throws SQLException {
        Object[][] rows = {
                {"osago", "ОСАГО", "Автострахование", types.get("vehicle"), "Учебный расчёт по условной мощности двигателя.",
                        "parameterized", "engine_power", "1600.00", "7.05", "2300.00"},
                {"kasko", "КАСКО", "Автострахование", types.get("vehicle"), "Учебный расчёт от стоимости автомобиля.",
                        "parameterized", "object_value", "0.00", "0.035", "15000.00"},
                {"home", "Страхование квартиры", "Имущество", types.get("real_estate"),
                        "Учебный расчёт от оценочной стоимости имущества.",
                        "parameterized", "object_value", "500.00", "0.0012", "1000.00"},
                {"life", "Страхование жизни", "Личное страхование", types.get("life"),
                        "Фиксированная демонстрационная стоимость.",
                        "fixed", "none", "3900.00", "0", "3900.00"},
                {"accident", "Страхование от несчастных случаев", "Личное страхование", types.get("life"),
                        "Учебная фиксированная стоимость.",
                        "fixed", "none", "1800.00", "0", "1800.00"},
                {"dms", "Добровольное медицинское страхование", "Здоровье", types.get("health"),
                        "Демонстрационная стоимость программы ДМС.",
                        "fixed", "none", "12000.00", "0", "12000.00"},
                {"travel", "Страхование путешественника", "Путешествия", types.get("travel"),
                        "Учебный расчёт по продолжительности поездки.",
                        "parameterized", "days", "150.00", "75.00", "300.00"},
                {"pet", "Страхование питомца", "Домашние животные", types.get("pet"),
                        "Фиксированная демонстрационная стоимость.",
                        "fixed", "none", "2400.00", "0", "2400.00"},
                {"liability", "Страхование ответственности", "Ответственность", types.get("liability"),
                        "Учебная фиксированная стоимость.",
                        "fixed", "none", "5000.00", "0", "5000.00"},
                {"cargo", "Страхование груза", "Груз и перевозки", types.get("cargo"),
                        "Учебный расчёт от заявленной стоимости груза.",
                        "parameterized", "insured_value", "250.00", "0.002", "1000.00"},
                {"business", "Страхование бизнеса", "Бизнес", types.get("business"),
                        "Учебный расчёт по стоимости застрахованного имущества.",
                        "parameterized", "insured_value", "1000.00", "0.0015", "2500.00"},
                {"mortgage", "Страхование ипотеки", "Имущество", types.get("real_estate"),
                        "Учебный расчёт от страховой суммы.",
                        "parameterized", "insured_value", "700.00", "0.001", "1500.00"},
                {"agriculture", "Страхование сельского хозяйства", "Агрострахование", types.get("agriculture"),
                        "Демонстрационный расчёт по стоимости объекта.",
                        "parameterized", "object_value", "1000.00", "0.003", "5000.00"},
                {"equipment", "Страхование техники и оборудования", "Имущество", types.get("valuables"),
                        "Демонстрационный расчёт от стоимости имущества.",
                        "parameterized", "object_value", "400.00", "0.002", "1000.00"}
        };
        Map<String, Long> result = new LinkedHashMap<>();
        for (Object[] row : rows) {
            try (PreparedStatement ps = connection.prepareStatement("""
                    INSERT INTO insurance_product
                        (code, name, category, object_type_id, description, pricing_mode,
                         pricing_basis, base_price, rate, minimum_price)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    ON CONFLICT (code) DO NOTHING
                    """)) {
                for (int i = 0; i < row.length; i++) {
                    if (i == 3) ps.setLong(i + 1, (Long) row[i]);
                    else if (i >= 7) ps.setBigDecimal(i + 1, new BigDecimal(String.valueOf(row[i])));
                    else ps.setString(i + 1, String.valueOf(row[i]));
                }
                ps.executeUpdate();
            }
            result.put(String.valueOf(row[0]), id(connection,
                    "SELECT id FROM insurance_product WHERE code=?", String.valueOf(row[0])));
        }
        return result;
    }

    private static long insertUser(Connection connection, String username, String fullName,
                                   String password, String role) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("""
                INSERT INTO app_user(username, full_name, password_hash, role, must_change_password)
                VALUES (?, ?, ?, ?, FALSE) RETURNING id
                """)) {
            ps.setString(1, username);
            ps.setString(2, fullName);
            ps.setString(3, PasswordHasher.hash(password));
            ps.setString(4, role);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    private static long insertObject(Connection connection, long ownerId, long typeId, String title, String details)
            throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("""
                INSERT INTO insurance_object(owner_user_id, object_type_id, title, details)
                VALUES (?, ?, ?, ?::jsonb) RETURNING id
                """)) {
            ps.setLong(1, ownerId);
            ps.setLong(2, typeId);
            ps.setString(3, title);
            ps.setString(4, details);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    private static long insertApplication(Connection connection, long clientId, long objectId, long productId,
                                          String status, BigDecimal price, String clientNote, String comment)
            throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("""
                INSERT INTO policy_application
                    (client_user_id, object_id, product_id, status, estimated_price, client_note, manager_comment)
                VALUES (?, ?, ?, ?, ?, ?, ?) RETURNING id
                """)) {
            ps.setLong(1, clientId);
            ps.setLong(2, objectId);
            ps.setLong(3, productId);
            ps.setString(4, status);
            ps.setBigDecimal(5, price);
            ps.setString(6, clientNote);
            ps.setString(7, comment);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    private static long insertPolicy(Connection connection, long applicationId, long clientId, long objectId,
                                     long productId, String number, LocalDate starts, LocalDate ends,
                                     BigDecimal premium, Long renewalOf) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("""
                INSERT INTO insurance_policy
                    (policy_number, application_id, client_user_id, object_id, product_id,
                     starts_on, ends_on, premium, renewal_of_policy_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id
                """)) {
            ps.setString(1, number);
            ps.setLong(2, applicationId);
            ps.setLong(3, clientId);
            ps.setLong(4, objectId);
            ps.setLong(5, productId);
            ps.setObject(6, starts);
            ps.setObject(7, ends);
            ps.setBigDecimal(8, premium);
            if (renewalOf == null) ps.setNull(9, java.sql.Types.BIGINT);
            else ps.setLong(9, renewalOf);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    private static long insertClaim(Connection connection, long policyId, long clientId, String description,
                                    String status, BigDecimal payout, String comment) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("""
                INSERT INTO insurance_claim(policy_id, client_user_id, description, status, payout_amount,
                                             manager_comment)
                VALUES (?, ?, ?, ?, ?, ?) RETURNING id
                """)) {
            ps.setLong(1, policyId);
            ps.setLong(2, clientId);
            ps.setString(3, description);
            ps.setString(4, status);
            if (payout == null) ps.setNull(5, java.sql.Types.NUMERIC);
            else ps.setBigDecimal(5, payout);
            ps.setString(6, comment);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    private static void insertRoleRequest(Connection connection, long clientId) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("""
                INSERT INTO role_request(user_id, requested_role, status)
                VALUES (?, 'manager', 'pending')
                """)) {
            ps.setLong(1, clientId);
            ps.executeUpdate();
        }
    }

    private static void insertSeedAudit(Connection connection, long actorId, String action,
                                        String entityType, long entityId, String details) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("""
                INSERT INTO audit_event(actor_user_id, action, entity_type, entity_id, ip_address, details)
                VALUES (?, ?, ?, ?, '127.0.0.1', ?)
                """)) {
            ps.setLong(1, actorId);
            ps.setString(2, action);
            ps.setString(3, entityType);
            ps.setLong(4, entityId);
            ps.setString(5, details);
            ps.executeUpdate();
        }
    }

    private static long id(Connection connection, String sql, String key) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, key);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new SQLException("Demo seed row not found: " + key);
                return rs.getLong(1);
            }
        }
    }

    private static boolean exists(Connection connection, String sql) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            return rs.next();
        }
    }

    private static void insert(Connection connection, String sql) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.executeUpdate();
        }
    }
}
