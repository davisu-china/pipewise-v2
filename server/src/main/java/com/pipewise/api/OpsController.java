package com.pipewise.api;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pipewise.common.ApiResponse;
import com.pipewise.engine.EngineService;
import com.pipewise.engine.entity.Incident;
import com.pipewise.engine.entity.Job;
import com.pipewise.engine.mapper.IncidentMapper;
import com.pipewise.engine.mapper.JobMapper;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v2/ops")
public class OpsController {

    private final IncidentMapper incidentMapper;
    private final JobMapper jobMapper;
    private final EngineService engine;

    public OpsController(IncidentMapper incidentMapper, JobMapper jobMapper, EngineService engine) {
        this.incidentMapper = incidentMapper;
        this.jobMapper = jobMapper;
        this.engine = engine;
    }

    @GetMapping("/incidents")
    public ApiResponse<List<Incident>> incidents() {
        return ApiResponse.ok(incidentMapper.selectList(new QueryWrapper<Incident>()
                .eq("status", "OPEN").orderByDesc("created_at").last("LIMIT 100")));
    }

    @GetMapping("/stats")
    public ApiResponse<Map<String, Object>> stats() {
        List<Job> pending = jobMapper.selectList(new QueryWrapper<Job>().eq("status", "PENDING").last("LIMIT 5"));
        return ApiResponse.ok(Map.of(
                "pendingJobs", jobMapper.countByStatus("PENDING"),
                "deadJobs", jobMapper.countByStatus("DEAD"),
                "openIncidents", incidentMapper.selectCount(new QueryWrapper<Incident>().eq("status", "OPEN")),
                "sampleJobs", pending
        ));
    }
}
