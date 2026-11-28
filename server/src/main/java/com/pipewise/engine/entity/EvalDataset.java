package com.pipewise.engine.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
@TableName("ai_eval_dataset")
public class EvalDataset {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String agentKey;
    private String name;
    private OffsetDateTime createdAt;
}
