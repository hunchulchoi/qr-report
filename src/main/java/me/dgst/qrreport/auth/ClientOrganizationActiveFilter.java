package me.dgst.qrreport.auth;

import java.io.IOException;
import java.util.UUID;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class ClientOrganizationActiveFilter extends OncePerRequestFilter {

    private final JdbcTemplate jdbcTemplate;

    public ClientOrganizationActiveFilter(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String requestPath = request.getRequestURI();
        String contextPath = request.getContextPath();
        return !requestPath.startsWith(contextPath + "/client")
                && !requestPath.startsWith(contextPath + "/reports/")
                && !requestPath.startsWith(contextPath + "/q/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null
                && authentication.getPrincipal() instanceof AppUserPrincipal principal
                && principal.role() == UserRole.CLIENT
                && !organizationIsActive(principal.organizationId())) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        filterChain.doFilter(request, response);
    }

    private boolean organizationIsActive(UUID organizationId) {
        if (organizationId == null) {
            return false;
        }
        Integer activeCount = jdbcTemplate.queryForObject("""
                        SELECT count(*)
                        FROM organizations
                        WHERE id = ? AND status = 'ACTIVE' AND deleted_at IS NULL
                        """, Integer.class, organizationId);
        return activeCount != null && activeCount == 1;
    }
}
