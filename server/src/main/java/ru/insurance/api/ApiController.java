package ru.insurance.api;

import ru.insurance.api.ApiServer.Request;
import ru.insurance.api.ApiServer.Response;
import ru.insurance.service.ApplicationServices;

import java.util.List;
import java.util.Map;

public final class ApiController {
    private final ApplicationServices services;
    private final AuthController authController;
    private final RoleRequestController roleRequestController;
    private final InsuranceController insuranceController;
    private final UserController userController;
    private final ReportController reportController;

    public ApiController(ApplicationServices services) {
        this.services = services;
        this.authController = new AuthController(services);
        this.roleRequestController = new RoleRequestController(services);
        this.insuranceController = new InsuranceController(services);
        this.userController = new UserController(services);
        this.reportController = new ReportController(services);
    }

    public Response handle(Request request) {
        List<String> path = request.path();
        if (path.isEmpty()) throw new ApiException(404, "Маршрут не найден");

        if (path.equals(List.of("health")) && request.method().equals("GET")) {
            return ApiSupport.ok(Map.of("status", "ok"));
        }
        return switch (path.getFirst()) {
            case "auth" -> authController.handle(request);
            case "role-requests" -> roleRequestController.handle(request);
            case "objects", "object-types", "products", "clients",
                    "applications", "policies", "claims" -> insuranceController.handle(request);
            case "users" -> userController.handle(request);
            case "stats", "audit" -> reportController.handle(request);
            default -> throw new ApiException(404, "Маршрут не найден");
        };
    }

    public void recordServerError(Request request, String errorType) {
        services.audit().recordServerError(errorType, request.remoteAddress());
    }
}
