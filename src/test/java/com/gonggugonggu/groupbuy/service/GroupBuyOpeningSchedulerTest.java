package com.gonggugonggu.groupbuy.service;

import com.gonggugonggu.groupbuy.domain.GroupBuyStatus;
import com.gonggugonggu.groupbuy.repository.GroupBuyRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.util.List;
import java.util.stream.LongStream;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class GroupBuyOpeningSchedulerTest {
    @Test
    void processesEveryBatchOnceAndRetriesFailedRowsOnlyOnNextRun() {
        GroupBuyRepository repository = mock(GroupBuyRepository.class);
        GroupBuyService service = mock(GroupBuyService.class);
        var page = PageRequest.of(0, 100);
        List<Long> first = LongStream.rangeClosed(1, 100).boxed().toList();
        when(repository.findDueStartIdsAfter(eq(GroupBuyStatus.SCHEDULED), any(), eq(0L), eq(page)))
                .thenReturn(first).thenReturn(List.of(50L));
        when(repository.findDueStartIdsAfter(eq(GroupBuyStatus.SCHEDULED), any(), eq(100L), eq(page)))
                .thenReturn(List.of(101L));
        doThrow(new IllegalStateException("test failure")).doNothing().when(service).openScheduled(eq(50L), any());
        var scheduler = new GroupBuyOpeningScheduler(repository, service);
        scheduler.openDueGroupBuys();

        var now = org.mockito.ArgumentCaptor.forClass(Instant.class);
        verify(service, times(101)).openScheduled(anyLong(), now.capture());
        org.assertj.core.api.Assertions.assertThat(now.getAllValues()).containsOnly(now.getValue());
        verify(service).openScheduled(eq(101L), any());
        verify(service).openScheduled(eq(50L), any());
        verify(repository).findDueStartIdsAfter(GroupBuyStatus.SCHEDULED, now.getValue(), 101L, page);

        scheduler.openDueGroupBuys();
        verify(service, times(2)).openScheduled(eq(50L), any());
    }
}
