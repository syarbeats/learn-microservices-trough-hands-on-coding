package com.example.shop.notification.config;

import java.io.IOException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Only admins may read the messages sent to customers. The gateway checks
 * this first. Checking the role it sends here too means that a mistake in the gateway's rules does
 * not open these endpoints.
 */
@Configuration
public class AdminAccessConfig implements WebMvcConfigurer {

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // owasp-ignore-next-line A01:2021-004 -- this registers the admin check
        registry.addInterceptor(new AdminOnly()).addPathPatterns("/notifications/**");
    }

    static class AdminOnly implements HandlerInterceptor {

        private static final Logger log = LoggerFactory.getLogger(AdminOnly.class);

        @Override
        public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
                throws IOException {
            if ("ADMIN".equals(request.getHeader("X-User-Role"))) {
                return true;
            }
            log.warn("Refused {} {} for {}: not an admin", request.getMethod(), request.getRequestURI(), caller(request));
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return false;
        }

        private static String caller(HttpServletRequest request) {
            String email = request.getHeader("X-User-Email");
            return email == null ? "an unknown caller" : email;
        }
    }
}
