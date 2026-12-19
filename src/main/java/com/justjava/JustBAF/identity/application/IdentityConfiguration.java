package com.justjava.justbaf.identity.application;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
@Configuration(proxyBeanMethods=false)
@EnableConfigurationProperties(KeycloakAdminSettings.class)
class IdentityConfiguration {}
