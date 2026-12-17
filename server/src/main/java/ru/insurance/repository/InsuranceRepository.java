package ru.insurance.repository;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import ru.insurance.api.ApiException;
import ru.insurance.db.Database;
import ru.insurance.db.RepositorySupport;

import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class InsuranceRepository extends RepositorySupport {
    private static final ObjectMapper JSON = new ObjectMapper();

    public InsuranceRepository(Database database) {
        super(database);
    }

    public List<Map<String, Object>> listObjects(Connection connection, Long ownerId) throws SQLException {
        String sql = """
                SELECT o.id, o.owner_user_id AS "ownerUserId", o.object_type_id AS "objectTypeId",
                       t.code AS "objectTypeCode", t.name AS "objectTypeName", o.title,
                       o.details::text AS "detailsJson", o.created_at AS "createdAt",
                       o.updated_at AS "updatedAt"
                FROM insurance_object o JOIN insurance_object_type t ON t.id=o.object_type_id
                WHERE (?::bigint IS NULL OR o.owner_user_id=?)
                ORDER BY o.updated_at DESC LIMIT 500
                """;
        List<Map<String, Object>> rows = query(connection, sql, ps -> {
            if (ownerId == null) {
                ps.setNull(1, java.sql.Types.BIGINT);
                ps.setNull(2, java.sql.Types.BIGINT);
            } else {
                ps.setLong(1, ownerId);
                ps.setLong(2, ownerId);
            }
        });
        rows.forEach(InsuranceRepository::decodeDetails);
        return rows;
    }

    public Map<String, Object> findObject(Connection connection, long id, Long ownerId) throws SQLException {
        String sql = """
                SELECT o.id, o.owner_user_id AS "ownerUserId", o.object_type_id AS "objectTypeId",
                       t.code AS "objectTypeCode", t.name AS "objectTypeName", o.title,
                       o.details::text AS "detailsJson", o.created_at AS "createdAt",
                       o.updated_at AS "updatedAt"
                FROM insurance_object o JOIN insurance_object_type t ON t.id=o.object_type_id
                WHERE o.id=? AND (?::bigint IS NULL OR o.owner_user_id=?)
                """;
        Map<String, Object> row = first(query(connection, sql, ps -> {
            ps.setLong(1, id);
            if (ownerId == null) {
                ps.setNull(2, java.sql.Types.BIGINT);
                ps.setNull(3, java.sql.Types.BIGINT);
            } else {
                ps.setLong(2, ownerId);
                ps.setLong(3, ownerId);
            }
        }));
        if (row != null) decodeDetails(row);
        return row;
    }

    public Map<String, Object> findObjectByCode(Connection connection, String code) throws SQLException {
        return first(query(connection, """
                SELECT id, code, name, description, active
                FROM insurance_object_type WHERE code=?
                """, ps -> ps.setString(1, code)));
    }

    public Map<String, Object> findObjectType(Connection connection, long id) throws SQLException {
        return first(query(connection, """
                SELECT id, code, name, description, active
                FROM insurance_object_type WHERE id=?
                """, ps -> ps.setLong(1, id)));
    }

    public long insertObject(Connection connection, long ownerId, long typeId, String title, String detailsJson)
            throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("""
                INSERT INTO insurance_object(owner_user_id, object_type_id, title, details)
                VALUES (?, ?, ?, ?::jsonb) RETURNING id
                """)) {
            ps.setLong(1, ownerId);
            ps.setLong(2, typeId);
            ps.setString(3, title);
            ps.setString(4, detailsJson);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    public int updateObject(Connection connection, long id, long ownerId, long typeId, String title,
                            String detailsJson) throws SQLException {
        return execute(connection, """
                UPDATE insurance_object SET object_type_id=?, title=?, details=?::jsonb, updated_at=NOW()
                WHERE id=? AND owner_user_id=?
                """, ps -> {
            ps.setLong(1, typeId);
            ps.setString(2, title);
            ps.setString(3, detailsJson);
            ps.setLong(4, id);
            ps.setLong(5, ownerId);
        });
    }

    public int deleteObject(Connection connection, long id, long ownerId) throws SQLException {
        return execute(connection,
                "DELETE FROM insurance_object WHERE id=? AND owner_user_id=?",
                ps -> {
                    ps.setLong(1, id);
                    ps.setLong(2, ownerId);
                });
    }

    public long countApplicationsForObject(Connection connection, long objectId) throws SQLException {
        return scalarLong(connection, "SELECT COUNT(*) FROM policy_application WHERE object_id=?",
                ps -> ps.setLong(1, objectId));
    }

    public List<Map<String, Object>> listObjectTypes(Connection connection, boolean includeInactive)
            throws SQLException {
        return query(connection, """
                SELECT id, code, name, description, active, created_at AS "createdAt",
                       updated_at AS "updatedAt"
                FROM insurance_object_type
                WHERE (?=TRUE OR active=TRUE)
                ORDER BY name LIMIT 300
                """, ps -> ps.setBoolean(1, includeInactive));
    }

    public long insertObjectType(Connection connection, String code, String name, String description)
            throws SQLException {
        try {
            try (PreparedStatement ps = connection.prepareStatement("""
                    INSERT INTO insurance_object_type(code, name, description)
                    VALUES (?, ?, ?) RETURNING id
                    """)) {
                ps.setString(1, code);
                ps.setString(2, name);
                ps.setString(3, description);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    return rs.getLong(1);
                }
            }
        } catch (SQLException e) {
            if ("23505".equals(e.getSQLState())) throw new ApiException(409, "Тип объекта с таким кодом уже существует");
            throw e;
        }
    }

    public int updateObjectType(Connection connection, long id, String name, String description, boolean active)
            throws SQLException {
        return execute(connection, """
                UPDATE insurance_object_type
                SET name=?, description=?, active=?, updated_at=NOW() WHERE id=?
                """, ps -> {
            ps.setString(1, name);
            ps.setString(2, description);
            ps.setBoolean(3, active);
            ps.setLong(4, id);
        });
    }

    public Map<String, Object> findProduct(Connection connection, long id) throws SQLException {
        return first(query(connection, productSelect() + " WHERE p.id=?", ps -> ps.setLong(1, id)));
    }

    public Map<String, Object> findActiveProduct(Connection connection, long id) throws SQLException {
        return first(query(connection, productSelect() + " WHERE p.id=? AND p.active=TRUE",
                ps -> ps.setLong(1, id)));
    }

    public List<Map<String, Object>> listProducts(Connection connection, boolean includeInactive)
            throws SQLException {
        return query(connection, productSelect()
                + " WHERE (?=TRUE OR p.active=TRUE) ORDER BY p.category, p.name LIMIT 500",
                ps -> ps.setBoolean(1, includeInactive));
    }

    private String productSelect() {
        return """
                SELECT p.id, p.code, p.name, p.category, p.object_type_id AS "objectTypeId",
                       t.code AS "objectTypeCode", t.name AS "objectTypeName", p.description,
                       p.pricing_mode AS "pricingMode", p.pricing_basis AS "pricingBasis",
                       p.base_price AS "basePrice", p.rate, p.minimum_price AS "minimumPrice",
                       p.active, p.created_at AS "createdAt", p.updated_at AS "updatedAt"
                FROM insurance_product p
                LEFT JOIN insurance_object_type t ON t.id=p.object_type_id
                """;
    }

    public long insertProduct(Connection connection, Map<String, Object> product) throws SQLException {
        try {
            try (PreparedStatement ps = connection.prepareStatement("""
                    INSERT INTO insurance_product
                        (code, name, category, object_type_id, description, pricing_mode, pricing_basis,
                         base_price, rate, minimum_price, active)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    RETURNING id
                    """)) {
                bindProduct(ps, product);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    return rs.getLong(1);
                }
            }
        } catch (SQLException e) {
            if ("23505".equals(e.getSQLState())) throw new ApiException(409, "Продукт с таким кодом уже существует");
            throw e;
        }
    }

    public int updateProduct(Connection connection, long id, Map<String, Object> product) throws SQLException {
        try {
            return execute(connection, """
                    UPDATE insurance_product
                    SET code=?, name=?, category=?, object_type_id=?, description=?, pricing_mode=?,
                        pricing_basis=?, base_price=?, rate=?, minimum_price=?, active=?, updated_at=NOW()
                    WHERE id=?
                    """, ps -> {
                bindProduct(ps, product);
                ps.setLong(12, id);
            });
        } catch (SQLException e) {
            if ("23505".equals(e.getSQLState())) throw new ApiException(409, "Продукт с таким кодом уже существует");
            throw e;
        }
    }

    private static void bindProduct(PreparedStatement ps, Map<String, Object> product) throws SQLException {
        ps.setString(1, String.valueOf(product.get("code")));
        ps.setString(2, String.valueOf(product.get("name")));
        ps.setString(3, String.valueOf(product.get("category")));
        Object typeId = product.get("objectTypeId");
        if (typeId == null) ps.setNull(4, java.sql.Types.BIGINT);
        else ps.setLong(4, Long.parseLong(String.valueOf(typeId)));
        ps.setString(5, String.valueOf(product.get("description")));
        ps.setString(6, String.valueOf(product.get("pricingMode")));
        ps.setString(7, String.valueOf(product.get("pricingBasis")));
        ps.setBigDecimal(8, new java.math.BigDecimal(String.valueOf(product.get("basePrice"))));
        ps.setBigDecimal(9, new java.math.BigDecimal(String.valueOf(product.get("rate"))));
        ps.setBigDecimal(10, new java.math.BigDecimal(String.valueOf(product.get("minimumPrice"))));
        ps.setBoolean(11, Boolean.TRUE.equals(product.get("active")));
    }

    public List<Map<String, Object>> listApplications(Connection connection, Long clientId) throws SQLException {
        String sql = """
                SELECT a.id, a.client_user_id AS "clientUserId", u.full_name AS "clientName",
                       a.object_id AS "objectId", o.title AS "objectTitle",
                       t.code AS "objectTypeCode", t.name AS "objectTypeName",
                       a.product_id AS "productId", p.name AS "productName", p.category,
                       a.status, a.estimated_price AS "estimatedPrice", a.client_note AS "clientNote",
                       a.manager_comment AS "managerComment", a.renewal_of_policy_id AS "renewalOfPolicyId",
                       ip.policy_number AS "policyNumber", a.created_at AS "createdAt",
                       a.updated_at AS "updatedAt"
                FROM policy_application a
                JOIN app_user u ON u.id=a.client_user_id
                JOIN insurance_object o ON o.id=a.object_id
                JOIN insurance_object_type t ON t.id=o.object_type_id
                JOIN insurance_product p ON p.id=a.product_id
                LEFT JOIN insurance_policy ip ON ip.application_id=a.id
                WHERE (?::bigint IS NULL OR a.client_user_id=?)
                ORDER BY a.created_at DESC LIMIT 500
                """;
        return query(connection, sql, ps -> {
            if (clientId == null) {
                ps.setNull(1, java.sql.Types.BIGINT);
                ps.setNull(2, java.sql.Types.BIGINT);
            } else {
                ps.setLong(1, clientId);
                ps.setLong(2, clientId);
            }
        });
    }

    public Map<String, Object> findApplicationForUpdate(Connection connection, long id) throws SQLException {
        return first(query(connection, """
                SELECT a.id, a.client_user_id AS "clientUserId", a.object_id AS "objectId",
                       a.product_id AS "productId", a.status, a.estimated_price AS "estimatedPrice",
                       a.client_note AS "clientNote", a.manager_comment AS "managerComment",
                       a.renewal_of_policy_id AS "renewalOfPolicyId"
                FROM policy_application a WHERE a.id=? FOR UPDATE
                """, ps -> ps.setLong(1, id)));
    }

    public long insertApplication(Connection connection, long clientId, long objectId, long productId,
                                  java.math.BigDecimal price, String clientNote, Long renewalOfPolicyId)
            throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("""
                INSERT INTO policy_application
                    (client_user_id, object_id, product_id, estimated_price, client_note, renewal_of_policy_id)
                VALUES (?, ?, ?, ?, ?, ?) RETURNING id
                """)) {
            ps.setLong(1, clientId);
            ps.setLong(2, objectId);
            ps.setLong(3, productId);
            ps.setBigDecimal(4, price);
            ps.setString(5, clientNote);
            if (renewalOfPolicyId == null) ps.setNull(6, java.sql.Types.BIGINT);
            else ps.setLong(6, renewalOfPolicyId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    public int updateApplicationStatus(Connection connection, long id, String status, String managerComment)
            throws SQLException {
        return execute(connection, """
                UPDATE policy_application
                SET status=?, manager_comment=?, updated_at=NOW() WHERE id=?
                """, ps -> {
            ps.setString(1, status);
            ps.setString(2, managerComment);
            ps.setLong(3, id);
        });
    }

    public long insertPolicy(Connection connection, Map<String, Object> application, String policyNumber,
                             java.time.LocalDate startsOn, java.time.LocalDate endsOn,
                             java.math.BigDecimal premium) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("""
                INSERT INTO insurance_policy
                    (policy_number, application_id, client_user_id, object_id, product_id,
                     starts_on, ends_on, premium, renewal_of_policy_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id
                """)) {
            ps.setString(1, policyNumber);
            ps.setLong(2, ((Number) application.get("id")).longValue());
            ps.setLong(3, ((Number) application.get("clientUserId")).longValue());
            ps.setLong(4, ((Number) application.get("objectId")).longValue());
            ps.setLong(5, ((Number) application.get("productId")).longValue());
            ps.setObject(6, startsOn);
            ps.setObject(7, endsOn);
            ps.setBigDecimal(8, premium);
            Object renewalId = application.get("renewalOfPolicyId");
            if (renewalId == null) ps.setNull(9, java.sql.Types.BIGINT);
            else ps.setLong(9, ((Number) renewalId).longValue());
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    public List<Map<String, Object>> listPolicies(Connection connection, Long clientId) throws SQLException {
        return query(connection, """
                SELECT p.id, p.policy_number AS "policyNumber", p.client_user_id AS "clientUserId",
                       u.full_name AS "clientName", p.object_id AS "objectId", o.title AS "objectTitle",
                       t.code AS "objectTypeCode", t.name AS "objectTypeName",
                       p.product_id AS "productId", pr.name AS "productName", pr.category,
                       p.starts_on::text AS "startsOn", p.ends_on::text AS "endsOn", p.premium,
                       p.renewal_of_policy_id AS "renewalOfPolicyId", p.created_at AS "createdAt",
                       CASE WHEN CURRENT_DATE BETWEEN p.starts_on AND p.ends_on THEN 'active'
                            WHEN CURRENT_DATE < p.starts_on THEN 'upcoming'
                            ELSE 'expired' END AS status
                FROM insurance_policy p
                JOIN app_user u ON u.id=p.client_user_id
                JOIN insurance_object o ON o.id=p.object_id
                JOIN insurance_object_type t ON t.id=o.object_type_id
                JOIN insurance_product pr ON pr.id=p.product_id
                WHERE (?::bigint IS NULL OR p.client_user_id=?)
                ORDER BY p.ends_on DESC LIMIT 500
                """, ps -> {
            if (clientId == null) {
                ps.setNull(1, java.sql.Types.BIGINT);
                ps.setNull(2, java.sql.Types.BIGINT);
            } else {
                ps.setLong(1, clientId);
                ps.setLong(2, clientId);
            }
        });
    }

    public Map<String, Object> findPolicy(Connection connection, long id, Long clientId) throws SQLException {
        String sql = """
                SELECT id, policy_number AS "policyNumber", client_user_id AS "clientUserId",
                       object_id AS "objectId", product_id AS "productId",
                       starts_on::text AS "startsOn", ends_on::text AS "endsOn", premium,
                       renewal_of_policy_id AS "renewalOfPolicyId"
                FROM insurance_policy WHERE id=? AND (?::bigint IS NULL OR client_user_id=?)
                """;
        return first(query(connection, sql, ps -> {
            ps.setLong(1, id);
            if (clientId == null) {
                ps.setNull(2, java.sql.Types.BIGINT);
                ps.setNull(3, java.sql.Types.BIGINT);
            } else {
                ps.setLong(2, clientId);
                ps.setLong(3, clientId);
            }
        }));
    }

    public List<Map<String, Object>> listClaims(Connection connection, Long clientId) throws SQLException {
        return query(connection, """
                SELECT c.id, c.policy_id AS "policyId", p.policy_number AS "policyNumber",
                       c.client_user_id AS "clientUserId", u.full_name AS "clientName",
                       pr.name AS "productName", c.description, c.status,
                       c.payout_amount AS "payoutAmount", c.manager_comment AS "managerComment",
                       c.created_at AS "createdAt", c.updated_at AS "updatedAt"
                FROM insurance_claim c
                JOIN insurance_policy p ON p.id=c.policy_id
                JOIN insurance_product pr ON pr.id=p.product_id
                JOIN app_user u ON u.id=c.client_user_id
                WHERE (?::bigint IS NULL OR c.client_user_id=?)
                ORDER BY c.created_at DESC LIMIT 500
                """, ps -> {
            if (clientId == null) {
                ps.setNull(1, java.sql.Types.BIGINT);
                ps.setNull(2, java.sql.Types.BIGINT);
            } else {
                ps.setLong(1, clientId);
                ps.setLong(2, clientId);
            }
        });
    }

    public long insertClaim(Connection connection, long policyId, long clientId, String description)
            throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("""
                INSERT INTO insurance_claim(policy_id, client_user_id, description)
                VALUES (?, ?, ?) RETURNING id
                """)) {
            ps.setLong(1, policyId);
            ps.setLong(2, clientId);
            ps.setString(3, description);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    public Map<String, Object> findClaimForUpdate(Connection connection, long id) throws SQLException {
        return first(query(connection, """
                SELECT id, policy_id AS "policyId", client_user_id AS "clientUserId",
                       status, payout_amount AS "payoutAmount", manager_comment AS "managerComment"
                FROM insurance_claim WHERE id=? FOR UPDATE
                """, ps -> ps.setLong(1, id)));
    }

    public int updateClaim(Connection connection, long id, String status,
                           java.math.BigDecimal payoutAmount, String managerComment) throws SQLException {
        return execute(connection, """
                UPDATE insurance_claim
                SET status=?, payout_amount=?, manager_comment=?, updated_at=NOW()
                WHERE id=?
                """, ps -> {
            ps.setString(1, status);
            if (payoutAmount == null) ps.setNull(2, java.sql.Types.NUMERIC);
            else ps.setBigDecimal(2, payoutAmount);
            ps.setString(3, managerComment);
            ps.setLong(4, id);
        });
    }

    public List<Map<String, Object>> listClients(Connection connection) throws SQLException {
        return query(connection, """
                SELECT u.id, u.username, u.full_name AS "fullName", u.active,
                       u.created_at AS "createdAt",
                       (SELECT COUNT(*) FROM insurance_policy p WHERE p.client_user_id=u.id) AS "policyCount",
                       (SELECT COALESCE(SUM(p.premium), 0) FROM insurance_policy p WHERE p.client_user_id=u.id) AS "totalPremium",
                       (SELECT COUNT(*) FROM policy_application a WHERE a.client_user_id=u.id) AS "applicationCount",
                       (SELECT COUNT(*) FROM insurance_claim c WHERE c.client_user_id=u.id) AS "claimCount"
                FROM app_user u
                WHERE u.role='client'
                ORDER BY u.full_name LIMIT 500
                """, ps -> {});
    }

    private static Map<String, Object> first(List<Map<String, Object>> rows) {
        return rows.isEmpty() ? null : rows.getFirst();
    }

    private static void decodeDetails(Map<String, Object> row) {
        Object raw = row.remove("detailsJson");
        if (!(raw instanceof String json) || json.isBlank()) {
            row.put("details", new LinkedHashMap<>());
            return;
        }
        try {
            row.put("details", JSON.readValue(json, new TypeReference<Map<String, Object>>() {}));
        } catch (IOException e) {
            throw new IllegalStateException("Cannot decode insurance object details", e);
        }
    }
}
