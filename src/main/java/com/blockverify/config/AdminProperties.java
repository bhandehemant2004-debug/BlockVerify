package com.blockverify.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties for seeding the initial ADMIN account on startup.
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "app.admin")
public class AdminProperties {

    /** Display name of the seeded administrator. */
    private String fullName = "System Administrator";

    /** Email address of the seeded administrator. */
    private String email = "admin@blockverify.com";

    /** Initial password read from ADMIN_PASSWORD; seeding is skipped if blank. */
    private String password = "";
}
