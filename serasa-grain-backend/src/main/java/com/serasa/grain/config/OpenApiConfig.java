package com.serasa.grain.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI openAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("API de Pesagem de Grãos — Serasa")
                        .description("API para ingestão, estabilização e relatórios de pesagem de grãos")
                        .version("1.0.0"));
    }
}
