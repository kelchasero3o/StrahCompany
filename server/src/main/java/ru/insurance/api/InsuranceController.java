package ru.insurance.api;

import ru.insurance.api.ApiServer.Request;
import ru.insurance.api.ApiServer.Response;
import ru.insurance.common.Validation;
import ru.insurance.model.AuthUser;
import ru.insurance.service.ApplicationServices;

import java.util.List;
import java.util.Map;

public final class InsuranceController extends BaseController {
    public InsuranceController(ApplicationServices services) {
        super(services);
    }

    public Response handle(Request request) {
        List<String> path = request.path();
        if (path.isEmpty()) throw new ApiException(404, "Маршрут не найден");

        return switch (path.getFirst()) {
            case "objects" -> objects(request);
            case "object-types" -> objectTypes(request);
            case "products" -> products(request);
            case "clients" -> clients(request);
            case "applications" -> applications(request);
            case "policies" -> policies(request);
            case "claims" -> claims(request);
            default -> throw new ApiException(404, "Маршрут не найден");
        };
    }

    private Response objects(Request request) {
        AuthUser user = requireUser(request, false);
        List<String> path = request.path();
        if (path.size() == 1 && request.method().equals("GET")) {
            return ApiSupport.ok(services.insurance().objects(user));
        }
        if (path.size() == 1 && request.method().equals("POST")) {
            validateMutation(request, user);
            long id = services.insurance().createObject(user, request.body(), request.remoteAddress());
            return new Response(201, Validation.obj("id", id));
        }
        if (path.size() == 2 && request.method().equals("PUT")) {
            validateMutation(request, user);
            services.insurance().updateObject(user, ApiSupport.pathId(path.get(1)),
                    request.body(), request.remoteAddress());
            return ApiSupport.ok(Map.of("ok", true));
        }
        if (path.size() == 2 && request.method().equals("DELETE")) {
            validateMutation(request, user);
            services.insurance().deleteObject(user, ApiSupport.pathId(path.get(1)), request.remoteAddress());
            return ApiSupport.ok(Map.of("ok", true));
        }
        throw new ApiException(404, "Маршрут не найден");
    }

    private Response objectTypes(Request request) {
        AuthUser user = requireUser(request, false);
        List<String> path = request.path();
        if (path.size() == 1 && request.method().equals("GET")) {
            return ApiSupport.ok(services.insurance().objectTypes(user));
        }
        if (path.size() == 1 && request.method().equals("POST")) {
            validateMutation(request, user);
            long id = services.insurance().createObjectType(user, request.body(), request.remoteAddress());
            return new Response(201, Validation.obj("id", id));
        }
        if (path.size() == 2 && request.method().equals("PUT")) {
            validateMutation(request, user);
            services.insurance().updateObjectType(user, ApiSupport.pathId(path.get(1)),
                    request.body(), request.remoteAddress());
            return ApiSupport.ok(Map.of("ok", true));
        }
        throw new ApiException(404, "Маршрут не найден");
    }

    private Response products(Request request) {
        AuthUser user = requireUser(request, false);
        List<String> path = request.path();
        if (path.size() == 1 && request.method().equals("GET")) {
            return ApiSupport.ok(services.insurance().products(user));
        }
        if (path.size() == 1 && request.method().equals("POST")) {
            validateMutation(request, user);
            long id = services.insurance().createProduct(user, request.body(), request.remoteAddress());
            return new Response(201, Validation.obj("id", id));
        }
        if (path.size() == 2 && request.method().equals("PUT")) {
            validateMutation(request, user);
            services.insurance().updateProduct(user, ApiSupport.pathId(path.get(1)),
                    request.body(), request.remoteAddress());
            return ApiSupport.ok(Map.of("ok", true));
        }
        throw new ApiException(404, "Маршрут не найден");
    }

    private Response clients(Request request) {
        if (request.path().size() != 1 || !request.method().equals("GET")) {
            throw new ApiException(404, "Маршрут не найден");
        }
        AuthUser user = requireUser(request, false);
        return ApiSupport.ok(services.insurance().clients(user));
    }

    private Response applications(Request request) {
        AuthUser user = requireUser(request, false);
        List<String> path = request.path();
        if (path.size() == 1 && request.method().equals("GET")) {
            return ApiSupport.ok(services.insurance().applications(user));
        }
        if (path.size() == 1 && request.method().equals("POST")) {
            validateMutation(request, user);
            return new Response(201,
                    services.insurance().createApplication(user, request.body(), request.remoteAddress()));
        }
        if (path.size() == 3 && path.get(2).equals("status") && request.method().equals("PATCH")) {
            validateMutation(request, user);
            services.insurance().updateApplicationStatus(user, ApiSupport.pathId(path.get(1)),
                    request.body(), request.remoteAddress());
            return ApiSupport.ok(Map.of("ok", true));
        }
        throw new ApiException(404, "Маршрут не найден");
    }

    private Response policies(Request request) {
        AuthUser user = requireUser(request, false);
        List<String> path = request.path();
        if (path.size() == 1 && request.method().equals("GET")) {
            return ApiSupport.ok(services.insurance().policies(user));
        }
        if (path.size() == 3 && path.get(2).equals("renew") && request.method().equals("POST")) {
            validateMutation(request, user);
            long id = services.insurance().renewPolicy(user, ApiSupport.pathId(path.get(1)),
                    request.remoteAddress());
            return new Response(201, Validation.obj("applicationId", id, "status", "new"));
        }
        throw new ApiException(404, "Маршрут не найден");
    }

    private Response claims(Request request) {
        AuthUser user = requireUser(request, false);
        List<String> path = request.path();
        if (path.size() == 1 && request.method().equals("GET")) {
            return ApiSupport.ok(services.insurance().claims(user));
        }
        if (path.size() == 1 && request.method().equals("POST")) {
            validateMutation(request, user);
            long id = services.insurance().createClaim(user, request.body(), request.remoteAddress());
            return new Response(201, Validation.obj("id", id, "status", "new"));
        }
        if (path.size() == 3 && path.get(2).equals("status") && request.method().equals("PATCH")) {
            validateMutation(request, user);
            services.insurance().updateClaim(user, ApiSupport.pathId(path.get(1)),
                    request.body(), request.remoteAddress());
            return ApiSupport.ok(Map.of("ok", true));
        }
        throw new ApiException(404, "Маршрут не найден");
    }
}
