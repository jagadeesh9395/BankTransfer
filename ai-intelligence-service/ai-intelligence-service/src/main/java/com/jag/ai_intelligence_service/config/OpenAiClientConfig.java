package com.jag.ai_intelligence_service.config;

import com.openai.core.Timeout;
import org.springframework.ai.openai.http.okhttp.OpenAiHttpClientBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
public class OpenAiClientConfig {

    @Bean
    public OpenAiHttpClientBuilderCustomizer openAiHttpClientBuilderCustomizer() {
        return builder -> builder.timeout(
                Timeout.builder()
                        .connect(Duration.ofSeconds(15))
                        .read(Duration.ofMinutes(5))
                        .write(Duration.ofMinutes(1))
                        .request(Duration.ofMinutes(5))
                        .build()
        );
    }
}
