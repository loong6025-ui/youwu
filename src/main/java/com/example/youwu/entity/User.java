package com.example.youwu.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户。
 *
 * ⚠️ 本实体含 password 字段，【绝不可】直接作为接口返回值 ——
 *    对外一律转 {@link com.example.youwu.vo.UserVO}。
 */
@Data
@TableName("`user`")
public class User {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String username;

    /** BCrypt 哈希，永不可逆。接口不得以任何形式回显 */
    private String password;

    private String nickname;

    private String avatarUrl;

    private String bio;

    /** 加密存储，接口只返回掩码 */
    private String phone;

    /** 信用分，初始 100，范围 0-150 */
    private Integer creditScore;

    /** 0 正常 1 封禁 */
    private Integer status;

    /** USER 普通用户 / ADMIN 数据管理员。经营数据接口只对 ADMIN 开放 */
    private String role;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
