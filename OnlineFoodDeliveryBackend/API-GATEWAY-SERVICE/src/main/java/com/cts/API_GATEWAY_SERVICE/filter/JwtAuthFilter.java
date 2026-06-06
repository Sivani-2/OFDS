package com.cts.API_GATEWAY_SERVICE.filter;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.loadbalancer.reactive.ReactorLoadBalancerExchangeFilterFunction;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.util.List;
import java.util.Map;

@Slf4j
@Component
public class JwtAuthFilter extends AbstractGatewayFilterFactory<JwtAuthFilter.Config> {

    private final WebClient webClient;

    public JwtAuthFilter(WebClient.Builder webClientBuilder,
                         @Value("${auth.validate-url}") String validateUrl) {
        super(Config.class);
        this.webClient = WebClient.builder()
                .baseUrl(validateUrl)
                .build();
    }

    private static final List<HttpMethod> WRITE_METHODS = List.of(
            HttpMethod.POST,
            HttpMethod.PUT,
            HttpMethod.DELETE,
            HttpMethod.PATCH
    );

    private static final List<String> RESTAURANT_OWNER_PATHS = List.of(
            "/restaurants/",
            "/menu/"
    );

    private static final List<String> ADMIN_PATHS = List.of(
            "/api/v1/customers/admin/"
    );

    private static final List<String> ADMIN_OR_OWNER_PATHS = List.of(
            "/api/v1/customers/internal/delivery-agents",
            "/api/v1/customers/internal/restaurant-owners"
    );


    @Override
    public GatewayFilter apply(Config config) {
        return (exchange, chain) -> {

            String path       = exchange.getRequest().getPath().toString();
            HttpMethod method = exchange.getRequest().getMethod();

            String authHeader = exchange.getRequest()
                    .getHeaders()
                    .getFirst(HttpHeaders.AUTHORIZATION);

            if (authHeader == null || authHeader.isBlank()) {
                log.warn("Missing Authorization header for path: {}", path);
                exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
                return exchange.getResponse().setComplete();
            }

            return webClient.get()
                    .header(HttpHeaders.AUTHORIZATION, authHeader)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .flatMap(body -> {

                        Boolean valid = (Boolean) body.get("valid");

                        if (!Boolean.TRUE.equals(valid)) {
                            log.warn("Invalid token for path: {}", path);
                            exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
                            return exchange.getResponse().setComplete();
                        }

                        String role       = (String) body.get("role");
                        String customerId = (String) body.get("customerId");


                        boolean isMenuWritePath = RESTAURANT_OWNER_PATHS
                                .stream()
                                .anyMatch(path::startsWith);

                        if (isMenuWritePath && WRITE_METHODS.contains(method)) {
                            if (!"RESTAURANT_OWNER".equals(role) && !"ADMIN".equals(role)) {
                                log.warn("Access denied — role={} tried {} {}", role, method, path);
                                exchange.getResponse().setStatusCode(HttpStatus.FORBIDDEN);
                                return exchange.getResponse().setComplete();
                            }
                        }


                        boolean isAdminPath = ADMIN_PATHS
                                .stream()
                                .anyMatch(path::startsWith);

                        if (isAdminPath && !"ADMIN".equals(role)) {
                            log.warn("Access denied — role={} tried admin path {}", role, path);
                            exchange.getResponse().setStatusCode(HttpStatus.FORBIDDEN);
                            return exchange.getResponse().setComplete();
                        }


                        boolean isAdminOrOwnerPath = ADMIN_OR_OWNER_PATHS
                                .stream()
                                .anyMatch(path::startsWith);

                        if (isAdminOrOwnerPath
                                && !"ADMIN".equals(role)
                                && !"RESTAURANT_OWNER".equals(role)) {
                            log.warn("Access denied — role={} tried path {}", role, path);
                            exchange.getResponse().setStatusCode(HttpStatus.FORBIDDEN);
                            return exchange.getResponse().setComplete();
                        }


                        ServerHttpRequest enrichedRequest = exchange
                                .getRequest().mutate()
                                .header("X-User-Id",   customerId)
                                .header("X-User-Role", role)
                                .build();

                        log.debug("Request authorized — customerId={} role={} path={}",
                                customerId, role, path);

                        return chain.filter(
                                exchange.mutate()
                                        .request(enrichedRequest)
                                        .build());
                    })
                    .onErrorResume(
                            WebClientResponseException.Unauthorized.class,
                            ex -> {
                                log.warn("Auth service returned 401 for path: {}", path);
                                exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
                                return exchange.getResponse().setComplete();
                            })
                    .onErrorResume(ex -> {
                        log.error("Auth service unavailable for path={} reason={}",
                                path, ex.getMessage());
                        exchange.getResponse().setStatusCode(HttpStatus.SERVICE_UNAVAILABLE);
                        return exchange.getResponse().setComplete();
                    });
        };
    }

    public static class Config {}
}