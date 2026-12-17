package ru.insurance.api;

import ru.insurance.api.ApiServer.Request;
import ru.insurance.api.ApiServer.Response;
import ru.insurance.common.Validation;
import ru.insurance.model.AuthUser;
import ru.insurance.service.ApplicationServices;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class UserController extends BaseController {
    private static final Set<String> ASSIGNABLE_ROLES = Set.of("admin", "manager", "client");

    public UserController(ApplicationServices services) {
        super(services);
    }

    public Response handle(Request request) {
        AuthUser actor = requireUser(request, false);
        requireRole(actor, "admin", "ceo");
        List<String> path = request.path();
        Map<String, Object> body = request.body();

        if (path.size() == 1 && request.method().equals("GET")) {
            return ApiSupport.ok(services.users().list());
        }
        if (path.size() == 1 && request.method().equals("POST")) {
            validateMutation(request, actor);
            String username = Validation.requiredString(body, "username", 3, 80)
                    .toLowerCase(Locale.ROOT);
            String fullName = Validation.requiredString(body, "fullName", 1, 160);
            String role = Validation.enumValue(body, "role", ASSIGNABLE_ROLES, null);
            String password = Validation.optionalString(body, "password", 128);
            Map<String, Object> result = services.users().create(actor, username, fullName, role,
                    password, request.remoteAddress());
            return new Response(201, result);
        }
        if (path.size() == 3 && path.get(2).equals("active") && request.method().equals("PATCH")) {
            validateMutation(request, actor);
            long id = ApiSupport.pathId(path.get(1));
            boolean active = Validation.booleanValue(body.get("active"), "Статус аккаунта");
            services.users().setActive(id, active, actor.id(), request.remoteAddress());
            return ApiSupport.ok(Map.of("ok", true));
        }
        if (path.size() == 3 && path.get(2).equals("role") && request.method().equals("PATCH")) {
            requireRole(actor, "ceo");
            validateMutation(request, actor);
            long id = ApiSupport.pathId(path.get(1));
            String role = Validation.enumValue(body, "role", ASSIGNABLE_ROLES, null);
            services.users().setRole(id, role, actor.id(), request.remoteAddress());
            return ApiSupport.ok(Map.of("ok", true));
        }
        if (path.size() == 3 && path.get(2).equals("reset-password") && request.method().equals("POST")) {
            validateMutation(request, actor);
            long id = ApiSupport.pathId(path.get(1));
            String password = services.users().resetPassword(id, actor.id(),
                    actor.role().equals("ceo"), request.remoteAddress());
            return ApiSupport.ok(Map.of("temporaryPassword", password));
        }
        throw new ApiException(404, "Маршрут не найден");
    }
}
