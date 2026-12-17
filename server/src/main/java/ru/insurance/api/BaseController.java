package ru.insurance.api;

import ru.insurance.api.ApiServer.Request;
import ru.insurance.model.AuthUser;
import ru.insurance.service.ApplicationServices;

abstract class BaseController {
    protected final ApplicationServices services;

    protected BaseController(ApplicationServices services) {
        this.services = services;
    }

    protected AuthUser requireUser(Request request, boolean allowForcedPasswordChange) {
        return services.auth().authenticate(request.cookies().get("INSURANCE_SESSION"), allowForcedPasswordChange);
    }

    protected void validateMutation(Request request, AuthUser user) {
        ApiSupport.validateSameOrigin(services.auth(), request);
        services.auth().validateMutation(
                request.cookies().getOrDefault("INSURANCE_SESSION", ""),
                request.headers().getOrDefault("x-csrf-token", ""),
                request.cookies().getOrDefault("CSRF-TOKEN", ""),
                user);
    }

    protected static void requireRole(AuthUser user, String... roles) {
        for (String role : roles) {
            if (user.role().equals(role)) return;
        }
        throw new ApiException(403, "Недостаточно прав для выполнения операции");
    }
}
