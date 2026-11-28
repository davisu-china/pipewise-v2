package com.pipewise.engine.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
@TableName("kb_base")
public class KbBase {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String key;
    private String name;
    private String description;
    private OffsetDateTime createdAt;
}
