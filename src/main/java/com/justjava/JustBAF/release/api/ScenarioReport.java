package com.justjava.justbaf.release.api;
import java.util.*;
public record ScenarioReport(String checksum,boolean passed,List<Result> results) {
    public record Result(String name,boolean passed,String detail) {}
}
