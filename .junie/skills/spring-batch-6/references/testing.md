# Spring Batch 6 — Test Utilities Migration

Use this file when writing or migrating batch tests: `@SpringBatchTest`, `JobOperatorTestUtils`,
step testing, and known issues.

---

## JobLauncherTestUtils → JobOperatorTestUtils

`JobLauncherTestUtils` is deprecated in 6.0, scheduled for removal in 6.2.
This mirrors the broader `JobOperator` extends `JobLauncher` consolidation.

### Method mapping

| `JobLauncherTestUtils` (deprecated) | `JobOperatorTestUtils` (6.x) |
|---|---|
| `launchJob()` | `startJob()` |
| `launchJob(JobParameters)` | `startJob(JobParameters)` |
| `launchStep(String)` | `startStep(String)` |
| `launchStep(String, JobParameters, ExecutionContext)` | `startStep(String, JobParameters, ExecutionContext)` |
| `setJobLauncher(JobLauncher)` | `setJobOperator(JobOperator)` |
| `getJobLauncher()` | `getJobOperator()` |
| `getUniqueJobParametersBuilder()` | unchanged |
| `setJob(Job)` | unchanged |
| `getJob()` | unchanged |
| `setJobRepository(JobRepository)` | unchanged |
| `getJobRepository()` | unchanged |

Pattern: `launch*` → `start*`, `*Launcher*` → `*Operator*`.

---

## Migration steps

### Step 1 — Update the autowired field

```java
// Before (5.x)
@Autowired
private JobLauncherTestUtils jobLauncherTestUtils;

// After (6.x)
@Autowired
private JobOperatorTestUtils jobOperatorTestUtils;
```

`@SpringBatchTest` registers `JobOperatorTestUtils` automatically — no extra bean definition needed.

### Step 2 — Rename method calls

```java
// Before
JobExecution execution = jobLauncherTestUtils.launchJob();
JobExecution step = jobLauncherTestUtils.launchStep("importStep");

// After
JobExecution execution = jobOperatorTestUtils.startJob();
JobExecution step = jobOperatorTestUtils.startStep("importStep");
```

Parameters and return types are identical.

### Step 3 — Update imports

```java
// Before
import org.springframework.batch.test.JobLauncherTestUtils;

// After
import org.springframework.batch.test.JobOperatorTestUtils;
```

---

## Full test example

```java
@SpringBatchTest
@SpringBootTest
@TestPropertySource(properties = "spring.batch.job.enabled=false")
class ImportJobTest {

    @Autowired
    private JobOperatorTestUtils jobOperatorTestUtils;

    @Autowired
    private Job importJob;

    @Test
    void fullJobCompletes() throws Exception {
        jobOperatorTestUtils.setJob(importJob);

        JobParameters params = new JobParametersBuilder()
                .addString("inputFile", "/data/customers.csv")
                .addLocalDate("runDate", LocalDate.now())
                .toJobParameters();

        JobExecution execution = jobOperatorTestUtils.startJob(params);

        assertThat(execution.getExitStatus().getExitCode())
                .isEqualTo("COMPLETED");
    }

    @Test
    void singleStepCompletes() throws Exception {
        jobOperatorTestUtils.setJob(importJob);

        JobExecution execution = jobOperatorTestUtils.startStep("transformStep");

        assertThat(execution.getExitStatus().getExitCode())
                .isEqualTo("COMPLETED");
    }
}
```

---

## Known issue: multiple jobs in one test class

There is a known issue ([spring-batch#5118](https://github.com/spring-projects/spring-batch/issues/5118))
where calling `setJob()` with a different job in the same Spring context and then using the
no-arg `startJob()` fails with `JobInstanceAlreadyCompleteException`. The internally generated
random parameter gets cached across `setJob()` calls.

**Workaround:** always supply your own unique parameters instead of relying on auto-generated ones:

```java
@Test
void testJobA() throws Exception {
    jobOperatorTestUtils.setJob(jobA);
    jobOperatorTestUtils.startJob(new JobParametersBuilder()
            .addString("runId", UUID.randomUUID().toString())
            .toJobParameters());
}

@Test
void testJobB() throws Exception {
    jobOperatorTestUtils.setJob(jobB);
    jobOperatorTestUtils.startJob(new JobParametersBuilder()
            .addString("runId", UUID.randomUUID().toString())
            .toJobParameters());
}
```

---

## Quick search-and-replace checklist

Run these replacements across test sources:

| Find | Replace |
|---|---|
| `JobLauncherTestUtils` | `JobOperatorTestUtils` |
| `jobLauncherTestUtils` | `jobOperatorTestUtils` |
| `.launchJob(` | `.startJob(` |
| `.launchStep(` | `.startStep(` |
| `.setJobLauncher(` | `.setJobOperator(` |
| `.getJobLauncher()` | `.getJobOperator()` |
| `import org.springframework.batch.test.JobLauncherTestUtils` | `import org.springframework.batch.test.JobOperatorTestUtils` |
