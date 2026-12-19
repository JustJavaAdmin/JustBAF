package com.justjava.justbaf.security.api;
import java.util.*;
public record AuthorityPage(List<AuthorityGrant> items,UUID nextCursor) {
    public AuthorityPage {items=List.copyOf(items);}
}
