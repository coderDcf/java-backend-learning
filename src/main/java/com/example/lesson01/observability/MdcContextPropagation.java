package com.example.lesson01.observability;

import io.micrometer.context.ContextRegistry;
import io.micrometer.context.integration.Slf4jThreadLocalAccessor;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicBoolean;

@Component
public class MdcContextPropagation {
    private static final AtomicBoolean REGISTERED = new AtomicBoolean();

    @PostConstruct
    void register() {
        if (REGISTERED.compareAndSet(false, true)) {
            ContextRegistry.getInstance().registerThreadLocalAccessor(
                    new Slf4jThreadLocalAccessor(RequestIdFilter.MDC_KEY)
            );
        }
    }
}
