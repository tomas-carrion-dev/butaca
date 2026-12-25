package com.butaca.provider.infrastructure;

import com.butaca.provider.application.SimulatorProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Without scheduled methods, but Spring Boot only creates its scheduler when scheduling is enabled. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(SimulatorProperties.class)
@EnableScheduling
class SimulatorConfiguration {}
