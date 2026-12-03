package com.distribuidora.auth.security;

import com.distribuidora.auth.jwt.JwtService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import io.jsonwebtoken.JwtException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.io.IOException;
import java.time.Instant;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String HEADER_NAME = "Authorization";
    private static final String HEADER_PREFIX = "Bearer ";
    /** Header con el token nuevo cuando el actual está por vencer (el frontend lo guarda). */
    public static final String HEADER_TOKEN_RENOVADO = "X-Token-Renovado";
    private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);

    private final JwtService jwtService;
    private final CustomUserDetailsService userDetailsService;

    public JwtAuthenticationFilter(JwtService jwtService, CustomUserDetailsService userDetailsService) {
        this.jwtService = jwtService;
        this.userDetailsService = userDetailsService;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        String header = request.getHeader(HEADER_NAME);

        if (header == null || !header.startsWith(HEADER_PREFIX)) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = header.substring(HEADER_PREFIX.length());

        try {
            String email = jwtService.extraerEmail(token);

            if (email != null && SecurityContextHolder.getContext().getAuthentication() == null) {
                UserDetails userDetails = userDetailsService.loadUserByUsername(email);

                if (jwtService.esTokenValido(token, email)) {
                    UsernamePasswordAuthenticationToken authToken =
                            new UsernamePasswordAuthenticationToken(userDetails, null, userDetails.getAuthorities());
                    authToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(authToken);
                    String renovado = jwtService.renovarSiHaceFalta(token);
                    if (renovado != null) {
                        response.setHeader(HEADER_TOKEN_RENOVADO, renovado);
                    }
                }
            }
        } catch (JwtException | IllegalArgumentException | UsernameNotFoundException ex) {
            // Token vencido, adulterado o de un usuario que ya no existe: queda sin autenticar (401).
            SecurityContextHolder.clearContext();
        } catch (RuntimeException ex) {
            // Otra cosa (por ejemplo, la base no respondió un momento): no es un problema de sesión, así que
            // no se contesta 401 (el frontend sacaría al usuario y perdería lo que estaba cargando).
            log.warn("No se pudo validar la sesión: {}", ex.toString());
            SecurityContextHolder.clearContext();
            response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding("UTF-8");
            response.getWriter().write(
                    "{\"timestamp\":\"%s\",\"status\":503,\"error\":\"El servidor no respondió, probá de nuevo en unos segundos\"}"
                            .formatted(Instant.now()));
            return;
        }

        filterChain.doFilter(request, response);
    }
}
