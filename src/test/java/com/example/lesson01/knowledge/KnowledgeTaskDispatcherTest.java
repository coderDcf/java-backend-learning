package com.example.lesson01.knowledge;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class KnowledgeTaskDispatcherTest {
    @Mock
    private KnowledgeRepository repository;

    @Mock
    private KnowledgeIngestionService ingestionService;

    @Mock
    private ThreadPoolTaskExecutor executor;

    private KnowledgeTaskDispatcher dispatcher;

    @BeforeEach
    void setUp() {
        dispatcher = new KnowledgeTaskDispatcher(repository, ingestionService, executor);
    }

    @Test
    void shouldRetryPersistedTaskAfterExecutorRejection() {
        KnowledgeIngestionTask task = new KnowledgeIngestionTask(11L, 21L);
        when(repository.findLatestQueuedTask(task.documentId())).thenReturn(Optional.of(task));
        AtomicInteger attempts = new AtomicInteger();
        doAnswer(invocation -> {
            if (attempts.getAndIncrement() == 0) {
                throw new TaskRejectedException("queue full");
            }
            invocation.getArgument(0, Runnable.class).run();
            return null;
        }).when(executor).execute(any(Runnable.class));

        assertThat(dispatcher.submitDocument(task.documentId())).isFalse();
        assertThat(dispatcher.submitDocument(task.documentId())).isTrue();
        verify(ingestionService).ingest(task);
    }

    @Test
    void shouldRecoverInterruptedTasksAndAvoidDuplicateSubmission() {
        KnowledgeIngestionTask task = new KnowledgeIngestionTask(12L, 22L);
        when(repository.requeueInterruptedTasks()).thenReturn(1);
        when(repository.listQueuedTasks(100)).thenReturn(List.of(task));
        doAnswer(invocation -> {
            invocation.getArgument(0, Runnable.class).run();
            return null;
        }).when(executor).execute(any(Runnable.class));

        dispatcher.recoverPendingTasks();

        verify(repository).requeueInterruptedTasks();
        verify(ingestionService).ingest(task);
    }

    @Test
    void shouldNotSubmitTheSameQueuedJobTwice() {
        KnowledgeIngestionTask task = new KnowledgeIngestionTask(13L, 23L);
        AtomicReference<Runnable> acceptedTask = new AtomicReference<>();
        doAnswer(invocation -> {
            acceptedTask.set(invocation.getArgument(0, Runnable.class));
            return null;
        }).when(executor).execute(any(Runnable.class));

        assertThat(dispatcher.submit(task)).isTrue();
        assertThat(dispatcher.submit(task)).isFalse();
        verify(executor, times(1)).execute(any(Runnable.class));

        acceptedTask.get().run();
        verify(ingestionService).ingest(task);
    }
}
