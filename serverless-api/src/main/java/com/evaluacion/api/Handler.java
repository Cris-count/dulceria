package com.evaluacion.api;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPEvent;
import com.amazonaws.services.lambda.runtime.events.APIGatewayV2HTTPResponse;

import java.util.HashMap;
import java.util.Map;

/**
 * Handler único para API Gateway HTTP API (payload 2.0).
 * Enruta GET /health y GET /hello sin base de datos ni dependencias extra.
 */
public class Handler implements RequestHandler<APIGatewayV2HTTPEvent, APIGatewayV2HTTPResponse> {

    @Override
    public APIGatewayV2HTTPResponse handleRequest(APIGatewayV2HTTPEvent input, Context context) {
        String path = input.getRawPath() != null ? input.getRawPath() : input.getRequestContext().getHttp().getPath();
        if (path.startsWith("/dev")) path = path.substring(4);
        if (path.isEmpty()) path = "/";
        String method = input.getRequestContext().getHttp().getMethod();

        if (!"GET".equalsIgnoreCase(method)) {
            return response(405, "{\"error\":\"Method Not Allowed\"}");
        }

        switch (path) {
            case "/health":
                return response(200, "{\"status\":\"ok\",\"service\":\"api-lambda\"}");
            case "/hello":
                return response(200, "{\"message\":\"Hello from Lambda\"}");
            default:
                return response(404, "{\"error\":\"Not Found\"}");
        }
    }

    private static APIGatewayV2HTTPResponse response(int statusCode, String body) {
        APIGatewayV2HTTPResponse resp = new APIGatewayV2HTTPResponse();
        resp.setStatusCode(statusCode);
        resp.setBody(body);
        Map<String, String> headers = new HashMap<>();
        headers.put("Content-Type", "application/json");
        resp.setHeaders(headers);
        return resp;
    }
}
