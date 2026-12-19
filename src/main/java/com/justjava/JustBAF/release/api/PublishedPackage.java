package com.justjava.justbaf.release.api;
import java.util.UUID;
public record PublishedPackage(UUID id,String key,String title,int version,String checksum,String definitionId,ProcessBlueprint content) {}
