package ru.insurance.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import ru.insurance.api.ApiException;
import ru.insurance.common.Validation;
import ru.insurance.db.Database;
import ru.insurance.model.AuthUser;
import ru.insurance.repository.InsuranceRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.Year;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class InsuranceService {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Set<String> PRICING_MODES = Set.of("fixed", "parameterized");
    private static final Set<String> PRICING_BASES =
            Set.of("none", "object_value", "area", "insured_value", "days", "engine_power");
    private static final Map<String, Set<String>> APPLICATION_TRANSITIONS = Map.of(
            "new", Set.of("in_progress", "under_review", "rejected"),
            "in_progress", Set.of("under_review", "rejected"),
            "under_review", Set.of("in_progress", "approved", "rejected"),
            "approved", Set.of(),
            "rejected", Set.of());
    private static final Map<String, Set<String>> CLAIM_TRANSITIONS = Map.of(
            "new", Set.of("in_progress", "closed"),
            "in_progress", Set.of("closed"),
            "closed", Set.of());

    private final Database database;
    private final InsuranceRepository repository;
    private final AuditService audit;

    public InsuranceService(Database database, InsuranceRepository repository, AuditService audit) {
        this.database = database;
        this.repository = repository;
        this.audit = audit;
    }

    public List<Map<String, Object>> objects(AuthUser user) {
        requireRole(user, "client");
        return database.withConnection(connection -> repository.listObjects(connection, user.id()));
    }

    public long createObject(AuthUser user, Map<String, Object> body, String ip) {
        requireRole(user, "client");
        String title = Validation.requiredString(body, "title", 2, 160);
        String typeCode = normalizeCode(Validation.requiredString(body, "objectTypeCode", 2, 40), "Тип объекта");
        Map<String, Object> details = validateObjectDetails(typeCode, asMap(body.get("details")));
        String detailsJson = toJson(details);
        long id = database.inTransaction(connection -> {
            Map<String, Object> type = repository.findObjectByCode(connection, typeCode);
            if (type == null || !Boolean.TRUE.equals(type.get("active"))) {
                throw new ApiException(400, "Выбранный тип объекта недоступен");
            }
            return repository.insertObject(connection, user.id(), number(type.get("id")), title, detailsJson);
        });
        audit.record(user.id(), "insurance_object_created", "insurance_object", id, ip, typeCode);
        return id;
    }

    public void updateObject(AuthUser user, long id, Map<String, Object> body, String ip) {
        requireRole(user, "client");
        String title = Validation.requiredString(body, "title", 2, 160);
        String typeCode = normalizeCode(Validation.requiredString(body, "objectTypeCode", 2, 40), "Тип объекта");
        Map<String, Object> details = validateObjectDetails(typeCode, asMap(body.get("details")));
        String detailsJson = toJson(details);
        database.inTransaction(connection -> {
            if (repository.findObject(connection, id, user.id()) == null) {
                throw new ApiException(404, "Объект не найден");
            }
            if (repository.countApplicationsForObject(connection, id) > 0) {
                throw new ApiException(409, "Нельзя менять объект, связанный с заявкой или полисом");
            }
            Map<String, Object> type = repository.findObjectByCode(connection, typeCode);
            if (type == null || !Boolean.TRUE.equals(type.get("active"))) {
                throw new ApiException(400, "Выбранный тип объекта недоступен");
            }
            if (repository.updateObject(connection, id, user.id(), number(type.get("id")), title, detailsJson) != 1) {
                throw new ApiException(404, "Объект не найден");
            }
            return null;
        });
        audit.record(user.id(), "insurance_object_updated", "insurance_object", id, ip, typeCode);
    }

    public void deleteObject(AuthUser user, long id, String ip) {
        requireRole(user, "client");
        database.inTransaction(connection -> {
            Map<String, Object> object = repository.findObject(connection, id, user.id());
            if (object == null) throw new ApiException(404, "Объект не найден");
            if (repository.countApplicationsForObject(connection, id) > 0) {
                throw new ApiException(409, "Объект уже связан с заявками и не может быть удалён");
            }
            repository.deleteObject(connection, id, user.id());
            return null;
        });
        audit.record(user.id(), "insurance_object_deleted", "insurance_object", id, ip, "");
    }

    public List<Map<String, Object>> objectTypes(AuthUser user) {
        boolean includeInactive = isAdministrator(user);
        return database.withConnection(connection -> repository.listObjectTypes(connection, includeInactive));
    }

    public long createObjectType(AuthUser actor, Map<String, Object> body, String ip) {
        requireRole(actor, "admin", "ceo");
        String code = normalizeCode(Validation.requiredString(body, "code", 2, 40), "Код типа");
        String name = Validation.requiredString(body, "name", 2, 120);
        String description = Validation.optionalString(body, "description", 500);
        long id = database.withConnection(connection ->
                repository.insertObjectType(connection, code, name, description));
        audit.record(actor.id(), "object_type_created", "insurance_object_type", id, ip, code);
        return id;
    }

    public void updateObjectType(AuthUser actor, long id, Map<String, Object> body, String ip) {
        requireRole(actor, "admin", "ceo");
        String name = Validation.requiredString(body, "name", 2, 120);
        String description = Validation.optionalString(body, "description", 500);
        boolean active = body.containsKey("active")
                ? Validation.booleanValue(body.get("active"), "Статус типа")
                : true;
        int changed = database.withConnection(connection ->
                repository.updateObjectType(connection, id, name, description, active));
        if (changed == 0) throw new ApiException(404, "Тип объекта не найден");
        audit.record(actor.id(), "object_type_updated", "insurance_object_type", id, ip, active ? "active" : "inactive");
    }

    public List<Map<String, Object>> products(AuthUser user) {
        boolean includeInactive = isAdministrator(user);
        return database.withConnection(connection -> repository.listProducts(connection, includeInactive));
    }

    public long createProduct(AuthUser actor, Map<String, Object> body, String ip) {
        requireRole(actor, "admin", "ceo");
        Map<String, Object> product = validateProduct(body);
        long id = database.withConnection(connection -> repository.insertProduct(connection, product));
        audit.record(actor.id(), "insurance_product_created", "insurance_product", id,
                ip, String.valueOf(product.get("code")));
        return id;
    }

    public void updateProduct(AuthUser actor, long id, Map<String, Object> body, String ip) {
        requireRole(actor, "admin", "ceo");
        Map<String, Object> product = validateProduct(body);
        int changed = database.withConnection(connection -> repository.updateProduct(connection, id, product));
        if (changed == 0) throw new ApiException(404, "Страховой продукт не найден");
        audit.record(actor.id(), "insurance_product_updated", "insurance_product", id, ip,
                "code=" + product.get("code") + "; active=" + product.get("active"));
    }

    public List<Map<String, Object>> clients(AuthUser actor) {
        requireRole(actor, "manager", "admin", "ceo");
        return database.withConnection(repository::listClients);
    }

    public List<Map<String, Object>> applications(AuthUser user) {
        Long clientId = user.role().equals("client") ? user.id() : null;
        requireRole(user, "client", "manager", "admin", "ceo");
        return database.withConnection(connection -> repository.listApplications(connection, clientId));
    }

    public Map<String, Object> createApplication(AuthUser client, Map<String, Object> body, String ip) {
        requireRole(client, "client");
        long objectId = Validation.requiredLong(body, "objectId");
        long productId = Validation.requiredLong(body, "productId");
        String note = Validation.optionalString(body, "clientNote", 2000);
        Map<String, Object> application = database.inTransaction(connection -> {
            Map<String, Object> object = repository.findObject(connection, objectId, client.id());
            if (object == null) throw new ApiException(404, "Объект не найден");
            Map<String, Object> product = repository.findActiveProduct(connection, productId);
            if (product == null) throw new ApiException(404, "Страховой продукт недоступен");
            ensureProductMatches(product, object);
            BigDecimal price = quote(product, asMap(object.get("details")));
            long id = repository.insertApplication(connection, client.id(), objectId, productId,
                    price, note, null);
            return Validation.obj("id", id, "estimatedPrice", price, "status", "new");
        });
        long id = number(application.get("id"));
        audit.record(client.id(), "policy_application_submitted", "policy_application", id, ip,
                "estimatedPrice=" + application.get("estimatedPrice"));
        return application;
    }

    public void updateApplicationStatus(AuthUser actor, long id, Map<String, Object> body, String ip) {
        requireRole(actor, "manager", "admin", "ceo");
        String nextStatus = Validation.enumValue(body, "status",
                Set.of("in_progress", "under_review", "approved", "rejected"), null);
        String comment = Validation.optionalString(body, "managerComment", 2000);
        database.inTransaction(connection -> {
            Map<String, Object> application = repository.findApplicationForUpdate(connection, id);
            if (application == null) throw new ApiException(404, "Заявка на полис не найдена");
            String current = String.valueOf(application.get("status"));
            if (!canTransitionApplication(current, nextStatus)) {
                throw new ApiException(409, "Недопустимый переход статуса заявки");
            }
            if (nextStatus.equals("rejected") && comment.isBlank()) {
                throw new ApiException(400, "При отказе укажите причину для клиента");
            }
            if (nextStatus.equals("approved")) {
                LocalDate startsOn = parseDate(body.get("startsOn"), "Дата начала");
                LocalDate endsOn = parseDate(body.get("endsOn"), "Дата окончания");
                if (endsOn.isBefore(startsOn)) throw new ApiException(400, "Дата окончания раньше даты начала");
                BigDecimal premium = money(body.get("premium"), "Стоимость полиса");
                String policyNumber = String.format(Locale.ROOT, "POL-%d-%06d",
                        Year.now().getValue(), id);
                repository.insertPolicy(connection, application, policyNumber, startsOn, endsOn, premium);
            }
            repository.updateApplicationStatus(connection, id, nextStatus, comment);
            return null;
        });
        audit.record(actor.id(), "policy_application_status_changed", "policy_application", id, ip,
                "status=" + nextStatus + (comment.isBlank() ? "" : "; " + comment));
    }

    public List<Map<String, Object>> policies(AuthUser user) {
        Long clientId = user.role().equals("client") ? user.id() : null;
        requireRole(user, "client", "manager", "admin", "ceo");
        return database.withConnection(connection -> repository.listPolicies(connection, clientId));
    }

    public long renewPolicy(AuthUser actor, long policyId, String ip) {
        requireRole(actor, "manager", "admin", "ceo");
        long id = database.inTransaction(connection -> {
            Map<String, Object> policy = repository.findPolicy(connection, policyId, null);
            if (policy == null) throw new ApiException(404, "Полис не найден");
            Map<String, Object> object = repository.findObject(connection,
                    number(policy.get("objectId")), null);
            Map<String, Object> product = repository.findProduct(connection, number(policy.get("productId")));
            if (object == null || product == null) throw new ApiException(409, "Данные полиса неполны");
            BigDecimal price = quote(product, asMap(object.get("details")));
            String clientNote = "Продление полиса " + policy.get("policyNumber");
            return repository.insertApplication(connection, number(policy.get("clientUserId")),
                    number(policy.get("objectId")), number(policy.get("productId")), price,
                    clientNote, policyId);
        });
        audit.record(actor.id(), "policy_renewal_requested", "policy_application", id, ip,
                "renewalOf=" + policyId);
        return id;
    }

    public List<Map<String, Object>> claims(AuthUser user) {
        Long clientId = user.role().equals("client") ? user.id() : null;
        requireRole(user, "client", "manager", "admin", "ceo");
        return database.withConnection(connection -> repository.listClaims(connection, clientId));
    }

    public long createClaim(AuthUser client, Map<String, Object> body, String ip) {
        requireRole(client, "client");
        long policyId = Validation.requiredLong(body, "policyId");
        String description = Validation.requiredString(body, "description", 10, 4000);
        long id = database.inTransaction(connection -> {
            Map<String, Object> policy = repository.findPolicy(connection, policyId, client.id());
            if (policy == null) throw new ApiException(404, "Полис не найден");
            return repository.insertClaim(connection, policyId, client.id(), description);
        });
        audit.record(client.id(), "insurance_claim_submitted", "insurance_claim", id, ip,
                "policyId=" + policyId);
        return id;
    }

    public void updateClaim(AuthUser actor, long id, Map<String, Object> body, String ip) {
        requireRole(actor, "manager", "admin", "ceo");
        String nextStatus = Validation.enumValue(body, "status", Set.of("in_progress", "closed"), null);
        String comment = Validation.optionalString(body, "managerComment", 2000);
        BigDecimal payout = body.get("payoutAmount") == null || String.valueOf(body.get("payoutAmount")).isBlank()
                ? null : money(body.get("payoutAmount"), "Сумма выплаты");
        database.inTransaction(connection -> {
            Map<String, Object> claim = repository.findClaimForUpdate(connection, id);
            if (claim == null) throw new ApiException(404, "Заявка на выплату не найдена");
            String current = String.valueOf(claim.get("status"));
            if (!canTransitionClaim(current, nextStatus)) {
                throw new ApiException(409, "Недопустимый переход статуса страхового случая");
            }
            if (nextStatus.equals("closed") && (payout == null || comment.isBlank())) {
                throw new ApiException(400, "Для закрытия укажите сумму выплаты (0 при отказе) и комментарий");
            }
            repository.updateClaim(connection, id, nextStatus, payout, comment);
            return null;
        });
        audit.record(actor.id(), "insurance_claim_status_changed", "insurance_claim", id, ip,
                "status=" + nextStatus + (payout == null ? "" : "; payout=" + payout)
                        + (comment.isBlank() ? "" : "; " + comment));
    }

    private Map<String, Object> validateProduct(Map<String, Object> body) {
        String code = normalizeCode(Validation.requiredString(body, "code", 2, 50), "Код продукта");
        String name = Validation.requiredString(body, "name", 2, 160);
        String category = Validation.requiredString(body, "category", 2, 60);
        String description = Validation.optionalString(body, "description", 1000);
        String mode = Validation.enumValue(body, "pricingMode", PRICING_MODES, null);
        String basis = Validation.enumValue(body, "pricingBasis", PRICING_BASES,
                mode.equals("fixed") ? "none" : null);
        if (mode.equals("fixed") && !basis.equals("none")) {
            throw new ApiException(400, "Для фиксированной цены основание расчёта должно быть none");
        }
        if (mode.equals("parameterized") && basis.equals("none")) {
            throw new ApiException(400, "Для расчётного тарифа выберите параметр объекта");
        }
        BigDecimal basePrice = money(body.get("basePrice"), "Базовая цена");
        BigDecimal rate = rate(body.get("rate"));
        BigDecimal minimumPrice = body.get("minimumPrice") == null
                ? BigDecimal.ZERO : money(body.get("minimumPrice"), "Минимальная цена");
        Long objectTypeId = Validation.nullableLong(body.get("objectTypeId"), "Тип объекта");
        boolean active = !body.containsKey("active") || Validation.booleanValue(body.get("active"), "Статус продукта");
        if (objectTypeId != null) {
            boolean exists = database.withConnection(connection ->
                    repository.findObjectType(connection, objectTypeId) != null);
            if (!exists) throw new ApiException(400, "Выбранный тип объекта не найден");
        }
        return Validation.obj(
                "code", code, "name", name, "category", category, "objectTypeId", objectTypeId,
                "description", description, "pricingMode", mode, "pricingBasis", basis,
                "basePrice", basePrice, "rate", rate, "minimumPrice", minimumPrice, "active", active);
    }

    static BigDecimal quote(Map<String, Object> product, Map<String, Object> details) {
        BigDecimal base = decimal(product.get("basePrice"), "basePrice");
        if ("fixed".equals(product.get("pricingMode"))) return base.setScale(2, RoundingMode.HALF_UP);
        String basisName = String.valueOf(product.get("pricingBasis"));
        Object rawBasis = switch (basisName) {
            case "object_value" -> details.get("value");
            case "area" -> details.get("area");
            case "insured_value" -> details.containsKey("insuredValue")
                    ? details.get("insuredValue") : details.get("value");
            case "days" -> details.get("durationDays");
            case "engine_power" -> details.get("enginePower");
            default -> null;
        };
        if (rawBasis == null) {
            throw new ApiException(400, "Для расчёта полиса в данных объекта не хватает параметра: "
                    + basisName);
        }
        BigDecimal basis;
        try {
            basis = new BigDecimal(String.valueOf(rawBasis));
        } catch (NumberFormatException e) {
            throw new ApiException(400, "Параметр объекта для расчёта цены некорректен");
        }
        if (basis.signum() < 0) throw new ApiException(400, "Параметр объекта не может быть отрицательным");
        BigDecimal calculated = base.add(decimal(product.get("rate"), "rate").multiply(basis));
        BigDecimal minimum = decimal(product.get("minimumPrice"), "minimumPrice");
        if (calculated.compareTo(minimum) < 0) calculated = minimum;
        return calculated.setScale(2, RoundingMode.HALF_UP);
    }

    static boolean canTransitionApplication(String current, String next) {
        return APPLICATION_TRANSITIONS.getOrDefault(current, Set.of()).contains(next);
    }

    static boolean canTransitionClaim(String current, String next) {
        return CLAIM_TRANSITIONS.getOrDefault(current, Set.of()).contains(next);
    }

    private static void ensureProductMatches(Map<String, Object> product, Map<String, Object> object) {
        Object productType = product.get("objectTypeId");
        if (productType instanceof Number productTypeId
                && productTypeId.longValue() != number(object.get("objectTypeId"))) {
            throw new ApiException(400, "Этот продукт предназначен для другого типа объекта страхования");
        }
    }

    private static Map<String, Object> validateObjectDetails(String typeCode, Map<String, Object> details) {
        if (details.size() > 40) throw new ApiException(400, "Слишком много характеристик объекта");
        for (Map.Entry<String, Object> item : details.entrySet()) {
            if (!item.getKey().matches("[A-Za-z][A-Za-z0-9_]{0,39}")) {
                throw new ApiException(400, "Некорректное имя характеристики объекта");
            }
            if (item.getValue() instanceof String value && value.length() > 300) {
                throw new ApiException(400, "Значение характеристики слишком длинное");
            }
            if (item.getValue() instanceof Map<?, ?> || item.getValue() instanceof List<?>) {
                throw new ApiException(400, "Характеристики должны быть простыми значениями");
            }
        }
        if (typeCode.equals("vehicle")) {
            requireDetail(details, "make", "Марка");
            requireDetail(details, "model", "Модель");
            requireDetail(details, "registrationNumber", "Государственный номер");
            String vin = requireDetail(details, "vin", "VIN").toUpperCase(Locale.ROOT);
            if (!vin.matches("[A-HJ-NPR-Z0-9]{17}")) {
                throw new ApiException(400, "VIN должен содержать 17 символов без I, O и Q");
            }
            details.put("vin", vin);
        } else if (typeCode.equals("real_estate")) {
            positiveDetail(details, "area", "Площадь");
            positiveDetail(details, "value", "Стоимость");
        } else if (typeCode.equals("life")) {
            requireDetail(details, "insuredName", "Застрахованное лицо");
        }
        return details;
    }

    private static String requireDetail(Map<String, Object> details, String key, String label) {
        Object raw = details.get(key);
        String value = raw == null ? "" : String.valueOf(raw).trim();
        if (value.isBlank() || value.length() > 300) {
            throw new ApiException(400, "Укажите корректное поле объекта «" + label + "»");
        }
        details.put(key, value);
        return value;
    }

    private static void positiveDetail(Map<String, Object> details, String key, String label) {
        String raw = requireDetail(details, key, label);
        try {
            if (new BigDecimal(raw).signum() <= 0) throw new NumberFormatException();
        } catch (NumberFormatException e) {
            throw new ApiException(400, "Поле «" + label + "» должно быть больше нуля");
        }
    }

    private static Map<String, Object> asMap(Object value) {
        if (value == null) return new LinkedHashMap<>();
        if (!(value instanceof Map<?, ?> raw)) throw new ApiException(400, "Поле details должно быть объектом");
        Map<String, Object> result = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : raw.entrySet()) {
            if (!(entry.getKey() instanceof String key)) throw new ApiException(400, "Некорректное поле details");
            result.put(key, entry.getValue());
        }
        return result;
    }

    private static String toJson(Map<String, Object> details) {
        try {
            String json = JSON.writeValueAsString(details);
            if (json.length() > 16_000) throw new ApiException(400, "Характеристики объекта слишком велики");
            return json;
        } catch (JsonProcessingException e) {
            throw new ApiException(400, "Не удалось обработать характеристики объекта");
        }
    }

    private static String normalizeCode(String value, String label) {
        String code = value.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
        if (!code.matches("[a-z0-9][a-z0-9_-]{1,49}")) {
            throw new ApiException(400, label + ": используйте латиницу, цифры, дефис или подчёркивание");
        }
        return code;
    }

    private static BigDecimal money(Object value, String label) {
        BigDecimal amount = decimal(value, label);
        if (amount.signum() < 0 || amount.precision() > 12 || amount.scale() > 2) {
            throw new ApiException(400, label + " должна быть неотрицательной суммой с точностью до копеек");
        }
        return amount.setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal rate(Object value) {
        if (value == null || String.valueOf(value).isBlank()) return BigDecimal.ZERO;
        try {
            BigDecimal result = new BigDecimal(String.valueOf(value));
            if (result.signum() < 0 || result.precision() > 14 || result.scale() > 8) {
                throw new NumberFormatException();
            }
            return result;
        } catch (NumberFormatException e) {
            throw new ApiException(400, "Ставка должна быть неотрицательным числом до 8 знаков после запятой");
        }
    }

    private static BigDecimal decimal(Object value, String label) {
        try {
            return new BigDecimal(String.valueOf(value));
        } catch (RuntimeException e) {
            throw new ApiException(400, "Некорректное числовое значение: " + label);
        }
    }

    private static LocalDate parseDate(Object value, String label) {
        try {
            return LocalDate.parse(String.valueOf(value));
        } catch (RuntimeException e) {
            throw new ApiException(400, label + " должна быть в формате ГГГГ-ММ-ДД");
        }
    }

    private static long number(Object value) {
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (RuntimeException e) {
            throw new ApiException(500, "Ошибка обработки идентификатора");
        }
    }

    private static boolean isAdministrator(AuthUser user) {
        return Set.of("admin", "ceo").contains(user.role());
    }

    private static void requireRole(AuthUser user, String... allowed) {
        for (String role : allowed) if (role.equals(user.role())) return;
        throw new ApiException(403, "Недостаточно прав для выполнения операции");
    }
}
