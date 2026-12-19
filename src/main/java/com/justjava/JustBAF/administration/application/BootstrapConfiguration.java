package com.justjava.justbaf.administration.application;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
@Configuration(proxyBeanMethods=false)
@EnableConfigurationProperties(BootstrapSettings.class)
class BootstrapConfiguration {}
