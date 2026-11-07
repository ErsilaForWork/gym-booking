package com.gymbooking.auth.config;

import com.gymbooking.common.Api;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.cors.DefaultCorsProcessor;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;

@RequiredArgsConstructor
final class ApiCorsProcessor extends DefaultCorsProcessor {
    private final ObjectMapper mapper;

    @Override
    protected void rejectRequest(ServerHttpResponse response) throws IOException {
        response.setStatusCode(HttpStatus.FORBIDDEN);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        mapper.writeValue(response.getBody(), Api.error("ORIGIN_NOT_ALLOWED",
                "This cross-origin request is not allowed."));
    }
}
