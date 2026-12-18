package com.springx.authdemo.common.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * Sets up background workers for "Forgot password" requests.
 * PasswordRecovery queues the account lookup and any reset email so the API can
 * return 202 Accepted without waiting for a slow mail server. Queuing even unknown
 * addresses makes it harder to guess which emails are registered by timing the response.
 */
@Configuration
public class RecoveryConfig {

    // PasswordRecovery asks for this pool with @Qualifier("recoveryExecutor").
    // defaultCandidate = false keeps Spring from choosing it for unrelated work by type alone.
    @Bean(defaultCandidate = false, name = "recoveryExecutor")
    ThreadPoolTaskExecutor recoveryExecutor() {

        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();

        // A thread name like password-recovery-1 makes recovery work easy to spot in logs.
        executor.setThreadNamePrefix("password-recovery-");

        // Run at most two jobs at once. If both workers are busy, a third job waits.
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(2);

        // Limit waiting jobs so a burst of requests cannot grow the queue indefinitely.
        // With two jobs running and 100 waiting, PasswordRecovery logs a warning and
        // skips the next job. The user may need to request another link.
        executor.setQueueCapacity(100);
        
        return executor;
    }
}
