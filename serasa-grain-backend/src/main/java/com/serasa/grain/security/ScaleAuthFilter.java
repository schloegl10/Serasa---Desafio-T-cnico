package com.serasa.grain.security;

import com.serasa.grain.domain.Scale;
import com.serasa.grain.service.ScaleService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class ScaleAuthFilter extends OncePerRequestFilter {

    public static final String SCALE_API_KEY_HEADER = "X-Scale-Api-Key";

    private final ScaleService scaleService;

    public ScaleAuthFilter(ScaleService scaleService) {
        this.scaleService = scaleService;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return !path.startsWith("/api/v1/weighings/ingest");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String apiKey = request.getHeader(SCALE_API_KEY_HEADER);
        if (apiKey == null || apiKey.isBlank()) {
            response.sendError(HttpStatus.UNAUTHORIZED.value(), "API key da balança é obrigatória");
            return;
        }
        try {
            Scale scale = scaleService.authenticate(apiKey);
            ScaleAuthContext.set(scale.getId(), scale.getExternalId());
            filterChain.doFilter(request, response);
        } catch (Exception ex) {
            response.sendError(HttpStatus.UNAUTHORIZED.value(), "Balança não autorizada");
        } finally {
            ScaleAuthContext.clear();
        }
    }
}
