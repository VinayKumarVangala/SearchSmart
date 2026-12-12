package com.searchsmart;

import com.searchsmart.config.SearchSmartProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(SearchSmartProperties.class)
public class SearchSmartApplication {

    public static void main(String[] args) {
        SpringApplication.run(SearchSmartApplication.class, args);
    }
}
