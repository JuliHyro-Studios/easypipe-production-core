package org.julihyrostudio.easypipe.production.api.filter;

public enum FilterMode {
    WHITELIST,
    BLACKLIST;

    public FilterMode toggle() {
        return this == WHITELIST ? BLACKLIST : WHITELIST;
    }
}
