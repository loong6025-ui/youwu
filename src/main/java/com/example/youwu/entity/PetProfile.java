package com.example.youwu.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 物灵档案：一个用户一只。
 * 人格卡和形象参数都存 JSON，方便迭代字段而不频繁改表。
 */
@Data
@TableName("pet_profile")
public class PetProfile {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String name;

    private String species;

    private String tagline;

    private String personaJson;

    private String avatarParams;

    /** 1 当前使用，0 其他 */
    private Integer isActive;

    /** 个性化记忆：兴趣/偏好/备注，JSON 字符串 */
    private String memoryJson;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
