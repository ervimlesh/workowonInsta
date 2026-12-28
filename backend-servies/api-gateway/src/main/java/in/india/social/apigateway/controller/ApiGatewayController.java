package in.india.social.apigateway.controller;

import in.india.social.apigateway.business.GatewayProxy;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ApiGatewayController {
    private final GatewayProxy gatewayProxy;

    public ApiGatewayController(GatewayProxy gatewayProxy) {
        this.gatewayProxy = gatewayProxy;
    }

    @GetMapping("/api/v1/api-gateway/capabilities")
    public Map<String, String> capabilities() {
        return Map.of(
                "service", "api-gateway",
                "status", "ACTIVE",
                "responsibility", "JWT validation, allow-listed service routing, request context, and Redis rate limits.");
    }

    @RequestMapping("/api/v1/**")
    public ResponseEntity<byte[]> route(
            HttpServletRequest request,
            @RequestBody(required = false) byte[] body) {
        return gatewayProxy.forward(request, body);
    }
}
