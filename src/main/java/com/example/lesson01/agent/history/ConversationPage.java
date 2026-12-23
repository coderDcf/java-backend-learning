package com.example.lesson01.agent.history;

import java.util.List;

public record ConversationPage(
        List<ConversationSummary> items,
        int page,
        int pageSize,
        boolean hasMore
) {
}
