package com.armastay.config;

import org.flywaydb.core.Flyway;
import org.springframework.boot.autoconfigure.flyway.FlywayMigrationStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * Local databases often get a Flyway checksum mismatch after an already-applied
 * SQL file is saved again (CRLF/LF or a small edit). Repair realigns history
 * with the files on disk, then migrate runs as usual.
 * Production must keep strict validation — this bean is dev-only.
 */
@Configuration
@Profile("dev")
public class DevFlywayRepairConfig {

    @Bean
    public FlywayMigrationStrategy repairChecksumsThenMigrate() {
        return (Flyway flyway) -> {
            flyway.repair();
            flyway.migrate();
        };
    }
}
