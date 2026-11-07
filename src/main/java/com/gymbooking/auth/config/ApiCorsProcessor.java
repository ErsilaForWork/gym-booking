package com.gymbooking.auth.config;

import com.gymbooking.common.ApiError;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.cors.DefaultCorsProcessor;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;

@RequiredArgsConstructor
@Slf4j
final class ApiCorsProcessor extends DefaultCorsProcessor {
    private final ObjectMapper mapper;

    @Override
    protected void rejectRequest(ServerHttpResponse response) throws IOException {
        response.setStatusCode(HttpStatus.FORBIDDEN);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        log.debug("Rejected cross-origin request [code=ORIGIN_NOT_ALLOWED]");
        mapper.writeValue(response.getBody(), ApiError.of("ORIGIN_NOT_ALLOWED",
                "This origin, request method, or requested header is not allowed by the CORS policy."));
    }
}
