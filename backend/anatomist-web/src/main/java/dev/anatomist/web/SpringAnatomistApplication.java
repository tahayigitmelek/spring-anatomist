package dev.anatomist.web;

import dev.anatomist.exporter.JsonAnalysisExporter;
import dev.anatomist.exporter.OpenApiExporter;
import dev.anatomist.spring.SpringProjectAnalyzer;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class SpringAnatomistApplication {
    public static void main(String[] args) {
        SpringApplication.run(SpringAnatomistApplication.class, args);
    }

    @Bean
    SpringProjectAnalyzer springProjectAnalyzer() {
        return new SpringProjectAnalyzer();
    }

    @Bean
    JsonAnalysisExporter jsonAnalysisExporter() {
        return new JsonAnalysisExporter();
    }

    @Bean
    OpenApiExporter openApiExporter() {
        return new OpenApiExporter();
    }
}
