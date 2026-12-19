package com.justjava.justbaf.repository.api;

import java.util.List;

public record ModelInspection(String checksum, String processKey, List<Activity> activities) {
    public ModelInspection { activities = List.copyOf(activities); }
    public record Activity(String id, String kind, String name) {}
}
