package io.a2aspring.web;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import io.a2aspring.core.A2ARuntime;
import jakarta.enterprise.inject.Instance;
import jakarta.enterprise.inject.Any;
import org.a2aproject.sdk.server.auth.TaskAuthorizationProvider;
import org.a2aproject.sdk.server.agentexecution.AgentExecutor;
import org.a2aproject.sdk.server.events.InMemoryQueueManager;
import org.a2aproject.sdk.server.events.MainEventBus;
import org.a2aproject.sdk.server.events.MainEventBusProcessor;
import org.a2aproject.sdk.server.events.QueueManager;
import org.a2aproject.sdk.server.requesthandlers.DefaultRequestHandler;
import org.a2aproject.sdk.server.requesthandlers.RequestHandler;
import org.a2aproject.sdk.server.tasks.InMemoryTaskStore;
import org.a2aproject.sdk.server.tasks.InMemoryPushNotificationConfigStore;
import org.a2aproject.sdk.server.tasks.PushNotificationSender;
import org.a2aproject.sdk.server.tasks.PushNotificationConfigStore;
import org.a2aproject.sdk.server.tasks.TaskStateProvider;
import org.a2aproject.sdk.server.tasks.TaskStore;
import org.a2aproject.sdk.server.multitenancy.AgentExecutorRouter;
import org.a2aproject.sdk.transport.jsonrpc.handler.JSONRPCHandler;
import io.a2aspring.core.A2AProperties;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

@AutoConfiguration
@ConditionalOnClass(JSONRPCHandler.class)
@ConditionalOnBean(A2ARuntime.class)
public class A2AWebAutoConfiguration {

    @Bean
    @Any
    @ConditionalOnMissingBean(name = "a2aAuthorizationProviderInstance")
    Instance<TaskAuthorizationProvider> a2aAuthorizationProviderInstance(
            ObjectProvider<TaskAuthorizationProvider> authorizationProviders) {
        TaskAuthorizationProvider provider = authorizationProviders.getIfAvailable();
        return provider == null ? SpringCdiInstance.empty() : SpringCdiInstance.of(provider);
    }

    @Bean
    @Any
    @ConditionalOnMissingBean(name = "a2aAgentExecutorRouterInstance")
    Instance<AgentExecutorRouter> a2aAgentExecutorRouterInstance() {
        return SpringCdiInstance.empty();
    }

    @Bean(destroyMethod = "shutdown")
    @ConditionalOnMissingBean(name = "a2aExecutor")
    ExecutorService a2aExecutor() {
        return Executors.newCachedThreadPool(r -> {
            Thread thread = new Thread(r, "a2a-spring-worker");
            thread.setDaemon(true);
            return thread;
        });
    }

    @Bean
    @ConditionalOnMissingBean(TaskStore.class)
    InMemoryTaskStore a2aTaskStore() {
        return new InMemoryTaskStore();
    }

    @Bean
    @ConditionalOnMissingBean(TaskStateProvider.class)
    TaskStateProvider a2aTaskStateProvider(TaskStore taskStore) {
        if (taskStore instanceof TaskStateProvider provider) {
            return provider;
        }
        throw new IllegalStateException("A custom TaskStore must also provide a TaskStateProvider");
    }

    @Bean
    @ConditionalOnMissingBean(PushNotificationConfigStore.class)
    PushNotificationConfigStore a2aPushNotificationConfigStore() {
        return new InMemoryPushNotificationConfigStore();
    }

    @Bean
    @ConditionalOnMissingBean(PushNotificationSender.class)
    @ConditionalOnProperty(prefix = "a2a.server", name = "push-notifications-enabled",
            havingValue = "false", matchIfMissing = true)
    PushNotificationSender a2aPushNotificationSender() {
        return (eventKind, task) -> {
            // A safe default when push notifications are disabled.
            return true;
        };
    }

    @Bean
    @ConditionalOnMissingBean(PushNotificationSender.class)
    @ConditionalOnProperty(prefix = "a2a.server", name = "push-notifications-enabled", havingValue = "true")
    PushNotificationSender a2aRequirePushNotificationSender() {
        throw new IllegalStateException("Push notifications are enabled, but no application "
                + "PushNotificationSender bean is configured");
    }

    @Bean
    @ConditionalOnMissingBean
    MainEventBus a2aMainEventBus() {
        return new MainEventBus();
    }

    @Bean
    @ConditionalOnMissingBean(QueueManager.class)
    QueueManager a2aQueueManager(TaskStateProvider taskStateProvider, MainEventBus eventBus) {
        return new InMemoryQueueManager(taskStateProvider, eventBus);
    }

    @Bean
    @ConditionalOnMissingBean
    MainEventBusProcessor a2aEventBusProcessor(MainEventBus eventBus, TaskStore taskStore,
                                                PushNotificationSender pushNotificationSender,
                                                QueueManager queueManager) {
        MainEventBusProcessor processor = new MainEventBusProcessor(eventBus, taskStore,
                pushNotificationSender, queueManager);
        processor.start();
        return processor;
    }

    @Bean
    @ConditionalOnMissingBean
    RequestHandler a2aRequestHandler(AgentExecutor executor, TaskStore taskStore,
                                     QueueManager queueManager,
                                     MainEventBusProcessor processor,
                                     PushNotificationConfigStore pushConfigStore,
                                     A2AProperties properties,
                                     ExecutorService a2aExecutor,
                                     ObjectProvider<TaskAuthorizationProvider> authorizationProviders) {
        boolean authorizationRequired = properties.getSecurity().isEnabled();
        TaskAuthorizationProvider authorizationProvider = authorizationProviders.getIfAvailable();
        if (authorizationRequired && authorizationProvider == null) {
            throw new IllegalStateException("a2a.security.enabled=true requires an application-provided "
                    + "TaskAuthorizationProvider bean");
        }

        DefaultRequestHandler.Builder builder = DefaultRequestHandler.builder()
                .agentExecutor(executor)
                .taskStore(taskStore)
                .queueManager(queueManager)
                .pushConfigStore(pushConfigStore)
                .mainEventBusProcessor(processor)
                .executor(a2aExecutor)
                .eventConsumerExecutor(a2aExecutor)
                .authorizationRequired(authorizationRequired)
                .pushNotificationsEnabled(properties.getServer().isPushNotificationsEnabled());
        if (authorizationProvider != null) {
            builder.authorizationProvider(authorizationProvider);
        }
        return builder.build();
    }

    @Bean
    @ConditionalOnMissingBean
    JSONRPCHandler a2aJsonRpcHandler(A2ARuntime runtime, RequestHandler requestHandler,
                                     ExecutorService a2aExecutor) {
        return new JSONRPCHandler(runtime.agentCard(), requestHandler, a2aExecutor);
    }

    @Bean
    @ConditionalOnMissingBean
    ServerCallContextUserResolver a2aServerCallContextUserResolver() {
        return request -> {
            var principal = request.getUserPrincipal();
            return principal == null
                    ? org.a2aproject.sdk.server.auth.UnauthenticatedUser.INSTANCE
                    : new org.a2aproject.sdk.server.auth.AuthenticatedUser(principal.getName());
        };
    }

    @Bean
    @ConditionalOnMissingBean
    ServerCallContextFactory a2aServerCallContextFactory(ServerCallContextUserResolver userResolver) {
        return new ServletServerCallContextFactory(userResolver);
    }

    @Bean
    @ConditionalOnMissingBean
    JsonRpcRequestDispatcher a2aJsonRpcRequestDispatcher(JSONRPCHandler handler) {
        return new JsonRpcRequestDispatcher(handler);
    }

    @Bean
    @ConditionalOnMissingBean
    A2AWebController a2aWebController(JsonRpcRequestDispatcher dispatcher,
                                      ServerCallContextFactory contextFactory,
                                      org.springframework.beans.factory.ObjectProvider<A2AWebMetricsRecorder> metricsRecorder) {
        return new A2AWebController(dispatcher, contextFactory, metricsRecorder.getIfAvailable());
    }

    @Bean
    @ConditionalOnMissingBean
    A2AAgentCardController a2aAgentCardController(A2ARuntime runtime,
                                                   com.fasterxml.jackson.databind.ObjectMapper objectMapper) {
        return new A2AAgentCardController(runtime, objectMapper);
    }
}
