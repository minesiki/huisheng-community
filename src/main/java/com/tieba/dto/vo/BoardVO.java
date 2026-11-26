package com.tieba.dto.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/** 吧详情（docs/03 §4.2）。 */
@Data
@Schema(description = "吧信息")
public class BoardVO {

    private String id;
    private String name;
    private String description;
    private String avatar;
    private String notice;
    private Integer postCount;
    private Integer memberCount;

    @Schema(description = "吧主昵称，无吧主时为 null")
    private String ownerName;

    @Schema(description = "当前登录用户是否已关注；未登录恒为 0")
    private Integer followed;

    @Schema(description = "当前登录用户在该吧的角色：owner / member / null（未登录）")
    private String currentUserRole;
}
