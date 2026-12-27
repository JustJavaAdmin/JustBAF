package com.justjava.justbaf.administration.application;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
@org.springframework.scheduling.annotation.EnableScheduling
@Configuration(proxyBeanMethods=false)
@EnableConfigurationProperties({BootstrapSettings.class,ControlPlaneSettings.class,IdentityWorkerSettings.class})
class BootstrapConfiguration {}
