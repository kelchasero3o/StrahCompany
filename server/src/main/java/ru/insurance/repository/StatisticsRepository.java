package ru.insurance.repository;

import ru.insurance.db.Database;
import ru.insurance.db.RepositorySupport;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class StatisticsRepository extends RepositorySupport {
    public StatisticsRepository(Database database) {
        super(database);
    }

    public Map<String, Object> dashboard(Connection connection, Long clientId) throws SQLException {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("policyCount", count(connection, """
                SELECT COUNT(*) FROM insurance_policy WHERE (?::bigint IS NULL OR client_user_id=?)
                """, clientId));
        result.put("activePolicies", count(connection, """
                SELECT COUNT(*) FROM insurance_policy
                WHERE CURRENT_DATE BETWEEN starts_on AND ends_on
                  AND (?::bigint IS NULL OR client_user_id=?)
                """, clientId));
        result.put("expiredPolicies", count(connection, """
                SELECT COUNT(*) FROM insurance_policy
                WHERE ends_on < CURRENT_DATE AND (?::bigint IS NULL OR client_user_id=?)
                """, clientId));
        result.put("totalPremium", scalar(connection, """
                SELECT COALESCE(SUM(premium), 0) AS value FROM insurance_policy
                WHERE (?::bigint IS NULL OR client_user_id=?)
                """, clientId));
        result.put("applicationCount", count(connection, """
                SELECT COUNT(*) FROM policy_application
                WHERE (?::bigint IS NULL OR client_user_id=?)
                """, clientId));
        result.put("pendingApplications", count(connection, """
                SELECT COUNT(*) FROM policy_application
                WHERE status IN ('new', 'in_progress', 'under_review')
                  AND (?::bigint IS NULL OR client_user_id=?)
                """, clientId));
        result.put("claimCount", count(connection, """
                SELECT COUNT(*) FROM insurance_claim
                WHERE (?::bigint IS NULL OR client_user_id=?)
                """, clientId));
        result.put("openClaims", count(connection, """
                SELECT COUNT(*) FROM insurance_claim
                WHERE status <> 'closed' AND (?::bigint IS NULL OR client_user_id=?)
                """, clientId));
        result.put("clientCount", clientId == null ? scalarLong(connection,
                "SELECT COUNT(*) FROM app_user WHERE role='client' AND active=TRUE", ps -> {}) : 0);
        result.put("applicationsByStatus", query(connection, """
                SELECT status, COUNT(*) AS count FROM policy_application
                WHERE (?::bigint IS NULL OR client_user_id=?)
                GROUP BY status ORDER BY status
                """, ps -> setClient(ps, clientId)));
        result.put("claimsByStatus", query(connection, """
                SELECT status, COUNT(*) AS count FROM insurance_claim
                WHERE (?::bigint IS NULL OR client_user_id=?)
                GROUP BY status ORDER BY status
                """, ps -> setClient(ps, clientId)));
        result.put("recentApplications", query(connection, """
                SELECT a.id, a.status, a.estimated_price AS "estimatedPrice",
                       a.created_at AS "createdAt", u.full_name AS "clientName",
                       p.name AS "productName", o.title AS "objectTitle"
                FROM policy_application a
                JOIN app_user u ON u.id=a.client_user_id
                JOIN insurance_product p ON p.id=a.product_id
                JOIN insurance_object o ON o.id=a.object_id
                WHERE (?::bigint IS NULL OR a.client_user_id=?)
                ORDER BY a.created_at DESC LIMIT 8
                """, ps -> setClient(ps, clientId)));
        return result;
    }

    private long count(Connection connection, String sql, Long clientId) throws SQLException {
        return scalarLong(connection, sql, ps -> setClient(ps, clientId));
    }

    private Object scalar(Connection connection, String sql, Long clientId) throws SQLException {
        List<Map<String, Object>> rows = query(connection, sql, ps -> setClient(ps, clientId));
        return rows.isEmpty() ? 0 : rows.getFirst().get("value");
    }

    private static void setClient(java.sql.PreparedStatement ps, Long clientId) throws SQLException {
        if (clientId == null) {
            ps.setNull(1, java.sql.Types.BIGINT);
            ps.setNull(2, java.sql.Types.BIGINT);
        } else {
            ps.setLong(1, clientId);
            ps.setLong(2, clientId);
        }
    }
}
