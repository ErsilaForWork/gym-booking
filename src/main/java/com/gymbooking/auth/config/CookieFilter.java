package com.gymbooking.auth.config;

import com.gymbooking.auth.mapper.UserMapper;
import com.gymbooking.auth.model.User;
import com.gymbooking.auth.repository.UserRepository;
import com.gymbooking.common.GlobalExceptionHandler;
import com.gymbooking.common.exception.ForbiddenException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.WebUtils;

import java.io.IOException;
import java.util.List;

@RequiredArgsConstructor
@Slf4j
final class CookieFilter extends OncePerRequestFilter {
    static final String REQUEST_HEADER = "X-Requested-With";
    private static final String REQUEST_HEADER_VALUE = "GymBooking";
    private final JwtCookie jwt;
    private final UserRepository users;
    private final UserMapper userMapper;
    private final GlobalExceptionHandler errors;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String method = request.getMethod();
        if (!List.of("GET", "HEAD", "OPTIONS").contains(method)
                && !REQUEST_HEADER_VALUE.equals(request.getHeader(REQUEST_HEADER))) {
            errors.write(request, response, new ForbiddenException("CSRF_CHECK_FAILED",
                    "Send the X-Requested-With header with value GymBooking."));
            return;
        }

        Cookie cookie = WebUtils.getCookie(request, JwtCookie.NAME);
        if (cookie != null) {
            try {
                jwt.userId(cookie.getValue()).flatMap(users::findById)
                        .map(userMapper::toModel).ifPresentOrElse(this::authenticate,
                                () -> log.debug("Ignored JWT cookie because it was invalid or its user was unavailable"));
            } catch (RuntimeException failure) {
                errors.writeUnexpected(request, response, failure);
                return;
            }
        }
        chain.doFilter(request, response);
    }

    private void authenticate(User user) {
        List<SimpleGrantedAuthority> authorities = user.isVerified()
                ? List.of(new SimpleGrantedAuthority(user.getRole().authority())) : List.of();
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(user, null, authorities));
    }
}
