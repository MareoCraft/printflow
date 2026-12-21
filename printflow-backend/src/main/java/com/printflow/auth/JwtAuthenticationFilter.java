package com.printflow.auth;

import com.printflow.tenant.TenantContext;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Authenticates Bearer JWT tokens and binds TenantContext strictly from the verified token claims.
 * Frontend-supplied shop IDs (headers, query params, bodies) are never used to set TenantContext.
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;

    public JwtAuthenticationFilter(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        try {
            String header = request.getHeader(HttpHeaders.AUTHORIZATION);
            if (header != null && header.startsWith("Bearer ")) {
                String token = header.substring(7).trim();
                if (!token.isEmpty()) {
                    PrintFlowPrincipal principal = jwtService.parseAndValidate(token);
                    List<GrantedAuthority> authorities = buildAuthorities(principal);
                    var auth = new UsernamePasswordAuthenticationToken(principal, null, authorities);
                    SecurityContextHolder.getContext().setAuthentication(auth);

                    if (principal.shopId() != null && "SHOP_USER".equals(principal.actorType())) {
                        TenantContext.setShopId(principal.shopId());
                    }
                }
            }
            filterChain.doFilter(request, response);
        } catch (JwtException | IllegalArgumentException ex) {
            SecurityContextHolder.clearContext();
            TenantContext.clear();
            filterChain.doFilter(request, response);
        } finally {
            TenantContext.clear();
        }
    }

    private List<GrantedAuthority> buildAuthorities(PrintFlowPrincipal principal) {
        List<GrantedAuthority> authorities = new ArrayList<>();
        if (principal.isPlatformAdmin()) {
            authorities.add(new SimpleGrantedAuthority("ROLE_PLATFORM_SUPER_ADMIN"));
        } else if ("SHOP_USER".equals(principal.actorType())) {
            authorities.add(new SimpleGrantedAuthority("ROLE_SHOP_USER"));
            authorities.add(new SimpleGrantedAuthority("ROLE_" + principal.roleCode()));
        }
        for (String perm : principal.permissions()) {
            authorities.add(new SimpleGrantedAuthority("PERM_" + perm));
        }
        return authorities;
    }
}
