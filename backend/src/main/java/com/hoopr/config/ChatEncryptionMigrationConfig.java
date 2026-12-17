package com.hoopr.config;

import com.hoopr.ride.ChatMessageCipher;
import com.hoopr.ride.ChatStorageEncryption;
import org.springframework.boot.autoconfigure.flyway.FlywayMigrationStrategy;
import org.springframework.context.annotation.*;

@Configuration(proxyBeanMethods=false)
public class ChatEncryptionMigrationConfig {
    @Bean FlywayMigrationStrategy encryptChatBeforeApplicationStartup(ChatMessageCipher cipher) {
        return flyway->{flyway.migrate();ChatStorageEncryption.migrate(flyway.getConfiguration().getDataSource(),cipher);};
    }
}
