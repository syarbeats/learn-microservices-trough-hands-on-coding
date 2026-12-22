package com.example.shop.product.filter;

import java.io.IOException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Adds an {@code X-Served-By} header naming this instance, so you can watch the load balancer
 * spread requests across several product-service instances.
 */
@Component
public class ServedByFilter extends OncePerRequestFilter {

    private final Environment env;

    public ServedByFilter(Environment env) {
        this.env = env;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String host = env.getProperty("HOSTNAME", env.getProperty("COMPUTERNAME", "local"));
        response.setHeader("X-Served-By", "product-service@" + host + ":" + env.getProperty("local.server.port"));
        chain.doFilter(request, response);
    }
}
