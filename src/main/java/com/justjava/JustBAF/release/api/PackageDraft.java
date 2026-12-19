package com.justjava.justbaf.release.api;
import java.util.UUID;
public record PackageDraft(UUID id,ProcessBlueprint content,String checksum,String state,long revision,UUID maker,UUID approver,String testReport) {}
