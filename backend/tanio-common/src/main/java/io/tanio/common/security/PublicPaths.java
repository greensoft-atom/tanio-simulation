package io.tanio.common.security;

import lombok.Getter;

/** The paths of a service that work without login. Every service defines one bean of this type. */
@Getter
public class PublicPaths {

    private final String[] patterns;

    public PublicPaths(String... patterns) {
        this.patterns = patterns;
    }
}
