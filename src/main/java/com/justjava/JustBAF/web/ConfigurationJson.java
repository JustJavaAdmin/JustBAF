package com.justjava.justbaf.web;

import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.core.type.TypeReference;

final class ConfigurationJson {
    private static final JsonMapper JSON=JsonMapper.builder().enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES,
            DeserializationFeature.FAIL_ON_TRAILING_TOKENS,DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).build();
    private ConfigurationJson() {}
    static <T> T read(String value,Class<T> type) {
        limit(value);try {return JSON.readValue(value,type);} catch(RuntimeException ex) {throw new IllegalArgumentException("JSON does not match the expected configuration contract");}
    }
    static <T> T read(String value,TypeReference<T> type) {
        limit(value);try {return JSON.readValue(value,type);} catch(RuntimeException ex) {throw new IllegalArgumentException("JSON does not match the expected configuration contract");}
    }
    static String write(Object value) {return JSON.writerWithDefaultPrettyPrinter().writeValueAsString(value);}
    private static void limit(String value) {if(value==null || value.length()>1_200_000) throw new IllegalArgumentException("Configuration JSON is missing or too large");}
}
