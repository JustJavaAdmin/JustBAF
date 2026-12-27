package com.justjava.justbaf.identity.application;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Keycloak accepts a path when creating a group member. Pin the corresponding
 * group ID in deployment configuration and verify it again on every retry.
 */
final class ManagedUserGroup {
    private static final String NAME = "justbaf-managed-users";
    static final String PATH = "/" + NAME;
    private final KeycloakEligibility reader;
    private final String groupId;

    ManagedUserGroup(KeycloakEligibility reader, UUID groupId) {
        this.reader = reader;
        this.groupId = groupId.toString();
    }

    void verifyConfiguration(String token) {
        Map<?, ?> group = reader.admin().get().uri("/groups/{id}", groupId)
                .headers(h -> h.setBearerAuth(token)).retrieve().body(Map.class);
        if (!matches(group) || group.get("parentId") != null
                || group.get("subGroupCount") instanceof Number count && count.longValue() != 0) {
            throw new IllegalArgumentException("Check the dedicated JustBAF managed users group");
        }
        Map<?, ?> roles = reader.admin().get().uri("/groups/{id}/role-mappings", groupId)
                .headers(h -> h.setBearerAuth(token)).retrieve().body(Map.class);
        if (roles == null || !empty(roles.get("realmMappings")) || !empty(roles.get("clientMappings"))) {
            throw new IllegalArgumentException("The managed users group must have no role mappings");
        }
        Map<?, ?> schema = reader.admin().get().uri("/users/profile")
                .headers(h -> h.setBearerAuth(token)).retrieve().body(Map.class);
        if (schema == null || !(schema.get("attributes") instanceof List<?> attributes)
                || attributes.stream().noneMatch(ManagedUserGroup::hasOwnershipMarker)) {
            throw new IllegalArgumentException("Configure justbafOperation as an optional admin-only multivalued attribute");
        }
    }

    void verifyMembership(String subject, String token) {
        List<?> groups = reader.admin().get()
                .uri(b -> b.pathSegment("users", subject, "groups").queryParam("max", 100).build())
                .headers(h -> h.setBearerAuth(token)).retrieve().body(List.class);
        if (groups == null || groups.stream().noneMatch(g -> g instanceof Map<?, ?> m && matches(m))) {
            throw new IllegalArgumentException("Created account is outside the configured managed users group");
        }
    }

    private boolean matches(Map<?, ?> group) {
        return group != null && groupId.equals(group.get("id"))
                && NAME.equals(group.get("name")) && PATH.equals(group.get("path"));
    }

    private static boolean hasOwnershipMarker(Object attribute) {
        return attribute instanceof Map<?, ?> a && "justbafOperation".equals(a.get("name"))
                && Boolean.TRUE.equals(a.get("multivalued")) && empty(a.get("required"))
                && a.get("permissions") instanceof Map<?, ?> permissions
                && List.of("admin").equals(permissions.get("view"))
                && List.of("admin").equals(permissions.get("edit"));
    }

    private static boolean empty(Object value) {
        return value == null || value instanceof List<?> list && list.isEmpty()
                || value instanceof Map<?, ?> map && map.isEmpty();
    }
}
