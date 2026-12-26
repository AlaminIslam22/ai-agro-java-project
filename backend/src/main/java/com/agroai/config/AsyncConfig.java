package com.agroai.config;

import com.agroai.util.ConcurrentIo;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.time.Duration;
import java.util.concurrent.Executor;

@Configuration
@EnableAsync
public class AsyncConfig {

    @Bean(name = "analysisTaskExecutor")
    public Executor analysisTaskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(4);
        executor.setMaxPoolSize(8);
        executor.setQueueCapacity(50);
        executor.setThreadNamePrefix("agro-ai-analysis-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(15);
        executor.initialize();
        return executor;
    }

    @Bean(name = "ioConcurrency", destroyMethod = "close")
    public ConcurrentIo ioConcurrency(
            @Value("${agroai.concurrency.max-parallel-io:16}") int maxParallelIo,
            @Value("${agroai.concurrency.io-timeout-ms:10000}") long timeoutMs) {
        return new ConcurrentIo(maxParallelIo, Duration.ofMillis(timeoutMs));
    }
}
