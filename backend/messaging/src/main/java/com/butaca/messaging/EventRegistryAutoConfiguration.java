package com.butaca.messaging;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.task.TaskExecutionAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.task.SimpleAsyncTaskExecutorCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.modulith.events.IncompleteEventPublications;
import tools.jackson.databind.json.JsonMapper;

/** Every service has an event registry, also before it uses Kafka. */
@AutoConfiguration(beforeName = "org.springframework.modulith.events.jackson.JacksonEventSerializationConfiguration")
@EnableConfigurationProperties(EventsProperties.class)
@Import({FailedMessagesJob.class, LogContextDecorator.class})
class EventRegistryAutoConfiguration {

    /** In place of the one of Modulith, which is only for a service that has none. */
    @Bean
    RegistrySerializer registrySerializer(JsonMapper json) {
        return new RegistrySerializer(json);
    }

    /** As many as a run of {@link FailedMessagesJob} can find. */
    @Bean
    UnreadableMessages unreadableMessages(EventsProperties properties) {
        return new UnreadableMessages(properties.batchSize());
    }

    @Bean
    @SuppressWarnings("removal")
    UnfinishedMessages unfinishedMessages(IncompleteEventPublications messages, UnreadableMessages unreadable) {
        return new UnfinishedMessages(messages, unreadable);
    }

    /** Here and not in the configuration of each service, so that none has to remember it. */
    @Bean
    SimpleAsyncTaskExecutorCustomizer waitForWorkInProgress() {
        return tasks -> tasks.setTaskTerminationTimeout(WorkInProgress.LONGEST_WAIT.toMillis());
    }

    /** With this type, a service without virtual threads does not start, instead of not waiting. */
    @Bean
    WorkInProgress workInProgress(
            @Qualifier(TaskExecutionAutoConfiguration.APPLICATION_TASK_EXECUTOR_BEAN_NAME) SimpleAsyncTaskExecutor tasks) {
        return new WorkInProgress(tasks);
    }
}
