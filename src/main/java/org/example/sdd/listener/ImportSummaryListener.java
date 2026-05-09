package org.example.sdd.listener;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.listener.JobExecutionListener;
import org.springframework.batch.core.step.StepExecution;
import org.springframework.stereotype.Component;

@Component
public class ImportSummaryListener implements JobExecutionListener {

    private static final Logger logger = LoggerFactory.getLogger(ImportSummaryListener.class);

    @Override
    public void afterJob(JobExecution jobExecution) {
        long totalWriteCount = 0;
        long totalFilterCount = 0;
        long totalReadSkipCount = 0;
        long totalWriteSkipCount = 0;
        long totalProcessSkipCount = 0;

        for (StepExecution stepExecution : jobExecution.getStepExecutions()) {
            totalWriteCount += stepExecution.getWriteCount();
            totalFilterCount += stepExecution.getFilterCount();
            totalReadSkipCount += stepExecution.getReadSkipCount();
            totalWriteSkipCount += stepExecution.getWriteSkipCount();
            totalProcessSkipCount += stepExecution.getProcessSkipCount();
        }

        long duplicates = totalFilterCount + totalWriteSkipCount;
        long errors = totalReadSkipCount + totalProcessSkipCount;

        logger.info("Import Summary: {} records inserted, {} duplicates detected, {} rows skipped due to errors.",
                totalWriteCount, duplicates, errors);
    }
}
