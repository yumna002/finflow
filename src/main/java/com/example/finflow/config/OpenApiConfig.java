package com.example.finflow.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Contact;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.info.License;
import org.springframework.context.annotation.Configuration;



@Configuration
@OpenAPIDefinition(
    info = @Info(
        title = "FinFlow API",
        version = "1.0.0",
        description = "REST API documentation for the FinFlow fintech platform",
        contact = @Contact(
            name = "FinFlow Development Team"
        ),
        license = @License(
            name = "Proprietary"
        )
    )
)
public class OpenApiConfig {
}
