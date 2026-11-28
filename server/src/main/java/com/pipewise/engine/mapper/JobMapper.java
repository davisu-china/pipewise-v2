package com.pipewise.engine.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pipewise.engine.entity.Job;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

public interface JobMapper extends BaseMapper<Job> {

    @Select("""
            SELECT id FROM wf_job
            WHERE lane = #{lane} AND status = 'PENDING' AND available_at <= now()
            ORDER BY priority, available_at, id
            LIMIT #{limit}
            FOR UPDATE SKIP LOCKED
            """)
    List<Long> pickIds(@Param("lane") String lane, @Param("limit") int limit);

    @Update("""
            <script>
            UPDATE wf_job SET status = 'RUNNING', worker_id = #{worker},
                   attempts = attempts + 1, lease_until = now() + interval '60 seconds', updated_at = now()
            WHERE id IN <foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>
            </script>
            """)
    int markRunning(@Param("ids") List<Long> ids, @Param("worker") String worker);

    @Update("UPDATE wf_job SET status = 'DONE', lease_until = NULL, updated_at = now() WHERE id = #{id}")
    int markDone(@Param("id") Long id);

    @Update("""
            UPDATE wf_job SET status = CASE WHEN attempts >= max_attempts THEN 'DEAD' ELSE 'PENDING' END,
                   available_at = now() + (interval '1 second' * LEAST(30, attempts * attempts)),
                   lease_until = NULL, worker_id = NULL, last_error = #{error}, updated_at = now()
            WHERE id = #{id}
            """)
    int markFailed(@Param("id") Long id, @Param("error") String error);

    @Update("""
            UPDATE wf_job SET status = 'PENDING', available_at = now(), lease_until = NULL, worker_id = NULL, updated_at = now()
            WHERE status = 'RUNNING' AND lease_until < now()
            """)
    int releaseExpired();

    @Select("SELECT count(*) FROM wf_job WHERE status = #{status}")
    int countByStatus(@Param("status") String status);
}
