package com.fincore.identityservice.config;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Component
@ConfigurationProperties(prefix = "app.avatar")
public class AvatarProperties {

    private String uploadDir;
    private String baseUrl;
    private long maxFileSize;
    private List<String> allowedTypes;
}
