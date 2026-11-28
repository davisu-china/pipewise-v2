package com.pipewise.engine;

import com.pipewise.common.Json;
import com.pipewise.engine.entity.Instance;
import com.pipewise.engine.entity.Job;
import com.pipewise.engine.mapper.InstanceMapper;
import com.pipewise.engine.mapper.JobMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/** 引擎通道：纯数据库的短事务作业 */
@Component
public class JobWorker {

    private static final Logger log = LoggerFactory.getLogger(JobWorker.class);

    private final JobMapper jobMapper;
    private final InstanceMapper instanceMapper;
    private final EngineService engine;
    private final EngineSupport support;
    private final String workerId = "worker-" + UUID.randomUUID().toString().substring(0, 8);

    @Value("${pipewise.worker.enabled:true}")
    private boolean enabled;

    public JobWorker(JobMapper jobMapper, InstanceMapper instanceMapper,
                     EngineService engine, EngineSupport support) {
        this.jobMapper = jobMapper;
        this.instanceMapper = instanceMapper;
        this.engine = engine;
        this.support = support;
    }

    @Scheduled(fixedDelayString = "${pipewise.worker.poll-interval-ms:200}")
    public void tick() {
        if (!enabled) return;
        List<Long> ids = jobMapper.pickIds(EngineSupport.LANE_ENGINE, 16);
        if (ids.isEmpty()) return;
        jobMapper.markRunning(ids, workerId);

        for (Long id : ids) {
            Job job = jobMapper.selectById(id);
            if (job == null) continue;
            runJob(job);
        }
    }

    /** 单步执行一个作业（供 Worker 与测试共用） */
    public void runJob(Job job) {
        try {
            engine.process(job);
            jobMapper.markDone(job.getId());
        } catch (Exception e) {
            log.warn("engine job {} failed: {}", job.getId(), e.getMessage(), e);
            jobMapper.markFailed(job.getId(), truncate(e));
            Job after = jobMapper.selectById(job.getId());
            if (after != null && "DEAD".equals(after.getStatus())) {
                handleDead(after);
            }
        }
    }

    private void handleDead(Job job) {
        if (job.getInstanceId() == null) return;
        support.incident(job.getInstanceId(), null, job.getId(), "JOB_DEAD",
                Json.obj().put("jobType", job.getJobType()).put("error", job.getLastError()));
        Instance instance = instanceMapper.selectById(job.getInstanceId());
        if (instance != null) {
            log.error("job {} dead for instance {}: {}", job.getId(), instance.getId(), job.getLastError());
        }
    }

    private String truncate(Exception e) {
        String message = e.getClass().getSimpleName() + ": " + e.getMessage();
        return message.length() > 900 ? message.substring(0, 900) : message;
    }

    @Scheduled(fixedDelay = 10_000)
    public void requeueExpired() {
        if (!enabled) return;
        int count = jobMapper.releaseExpired();
        if (count > 0) log.warn("requeued {} expired jobs", count);
    }
}
