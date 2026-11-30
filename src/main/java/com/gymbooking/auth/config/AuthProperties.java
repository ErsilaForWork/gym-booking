package com.gymbooking.auth.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "app")
public class AuthProperties {
    private String jwtSecret;
    private boolean cookieSecure;
    private String publicBaseUrl;
    private String allowedOrigins;
    private String mailFrom;
    private String initialAdminEmail;
    private String initialAdminPassword;
}
