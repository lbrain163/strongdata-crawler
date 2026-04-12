package com.pcmp.strongdata.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties({PmProperties.class, CrawlerProperties.class, SupabaseProperties.class})
public class AppConfig {}
