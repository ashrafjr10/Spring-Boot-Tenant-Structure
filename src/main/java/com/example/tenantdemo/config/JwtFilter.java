package com.example.tenantdemo.config;

import com.example.tenantdemo.dto.UserDO;
import com.example.tenantdemo.utils.JwtUtils;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * ═══════════════════════════════════════════════════════════════════
 *  JWT FILTER
 * ═══════════════════════════════════════════════════════════════════
 *
 *  Runs once per request. Extracts and validates the JWT from the
 *  Authorization header, then sets "userDO" as a request attribute.
 *
 *  Protected controllers read the user via:
 *    @RequestAttribute("userDO") UserDO userDO
 *
 *  The UserDO.tenantCode is the key — it lets services look up the
 *  correct tenant database from TenantRegistry.
 *
 *  Public routes (auth, swagger) bypass this filter by returning early.
 * ═══════════════════════════════════════════════════════════════════
 */
@Component
@RequiredArgsConstructor
public class JwtFilter extends OncePerRequestFilter {

    private final JwtUtils jwtUtils;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        String path = request.getRequestURI();

        // ── Skip public routes ───────────────────────────────────
        if (isPublicPath(path)) {
            filterChain.doFilter(request, response);
            return;
        }

        // ── Extract Bearer token ─────────────────────────────────
        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Missing or invalid Authorization header");
            return;
        }

        String token = authHeader.substring(7);

        // ── Validate token ───────────────────────────────────────
        if (!jwtUtils.validateToken(token)) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Invalid or expired JWT token");
            return;
        }

        // ── Decode and attach UserDO to request ──────────────────
        UserDO userDO = jwtUtils.getUserDataFromToken(token);
        request.setAttribute("userDO", userDO);

        filterChain.doFilter(request, response);
    }

    // ──────────────────────────────────────────────────────────────
    //  Public path matcher
    // ──────────────────────────────────────────────────────────────

    private boolean isPublicPath(String path) {
        return path.startsWith("/api/auth/")
                || path.startsWith("/swagger-ui")
                || path.startsWith("/v3/api-docs")
                || path.equals("/swagger-ui.html")
                || path.startsWith("/api/tenants/register");  // allow tenant registration without auth
    }
}
