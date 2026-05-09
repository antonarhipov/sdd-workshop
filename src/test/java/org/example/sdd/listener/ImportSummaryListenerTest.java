package org.example.sdd.listener;

import org.junit.jupiter.api.Test;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.step.StepExecution;

import java.util.List;

import static org.mockito.Mockito.*;

class ImportSummaryListenerTest {

    @Test
    void shouldLogSummary() {
        ImportSummaryListener listener = new ImportSummaryListener();
        JobExecution jobExecution = mock(JobExecution.class);
        StepExecution stepExecution = mock(StepExecution.class);

        when(jobExecution.getStepExecutions()).thenReturn(List.of(stepExecution));
        when(stepExecution.getWriteCount()).thenReturn(10L);
        when(stepExecution.getFilterCount()).thenReturn(2L);
        when(stepExecution.getReadSkipCount()).thenReturn(1L);
        when(stepExecution.getWriteSkipCount()).thenReturn(3L);
        when(stepExecution.getProcessSkipCount()).thenReturn(0L);

        // This will log to INFO, we just verify it doesn't throw and covers the logic
        listener.afterJob(jobExecution);

        verify(jobExecution).getStepExecutions();
        verify(stepExecution).getWriteCount();
        verify(stepExecution).getFilterCount();
    }
}
