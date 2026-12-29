package io.learn.mongo.config;

import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.provider.mongo.MongoLockProvider;
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
public class SchedulingConfig {

    /** Locks live in a Mongo collection ("shedLock"), so every instance of the service sees them. */
    @Bean
    LockProvider lockProvider(MongoDatabaseFactory factory) {
        return new MongoLockProvider(factory.getMongoDatabase());
    }

    /** Switched off in tests (demo.scheduling.enabled=false) so background jobs do not touch test data. **
     It's a common Spring pattern: a small nested static config class used to switch a feature on or off with one property.
     You can find it in many Spring Boot auto-configurations.
     * */
    @Configuration
    @EnableScheduling
    @EnableSchedulerLock(defaultLockAtMostFor = "10m")
    @ConditionalOnProperty(name = "demo.scheduling.enabled", havingValue = "true", matchIfMissing = true)
    static class Enabled {
    }
}
