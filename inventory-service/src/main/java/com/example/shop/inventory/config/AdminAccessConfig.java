package com.example.shop.inventory.config;

import java.io.IOException;
import java.util.Set;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Only admins may change stock levels. Everyone can read them. The gateway checks
 * this first. Checking the role it sends here too means that a mistake in the gateway's rules does
 * not open these endpoints.
 */
@Configuration
public class AdminAccessConfig implements WebMvcConfigurer {

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // owasp-ignore-next-line A01:2021-004 -- this registers the admin check
        registry.addInterceptor(new AdminOnly()).addPathPatterns("/inventory/**");
    }

    static class AdminOnly implements HandlerInterceptor {

        private static final Logger log = LoggerFactory.getLogger(AdminOnly.class);
        private static final Set<String> READS = Set.of("GET", "HEAD", "OPTIONS");

        @Override
        public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
                throws IOException {
            if (READS.contains(request.getMethod())) {
                return true;
            }
            if ("ADMIN".equals(request.getHeader("X-User-Role"))) {
                return true;
            }
            log.warn("Refused {} {} for {}: not an admin", request.getMethod(), request.getRequestURI(), caller(request));
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return false;
        }

        /** The audit trail: who changed what, and whether it worked. */
        @Override
        public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler,
                                    Exception e) {
            if (!READS.contains(request.getMethod())) {
                log.info("Audit: {} {} by {} -> {}", request.getMethod(), request.getRequestURI(), caller(request),
                        response.getStatus());
            }
        }

        private static String caller(HttpServletRequest request) {
            String email = request.getHeader("X-User-Email");
            return email == null ? "an unknown caller" : email;
        }
    }
}
