package com.tieba.dto.request;

import jakarta.validation.constraints.Size;
import lombok.Data;

/** 吧资料的保存（吧主 UC46 修改吧资料 / 管理员 UC59 新增吧、UC60 编辑吧 共用）。 */
@Data
public class BoardSaveReq {

    @Size(min = 2, max = 20, message = "吧名长度为 2-20 字")
    private String name;

    @Size(max = 255, message = "吧简介最多 255 字")
    private String description;

    @Size(max = 255, message = "吧头像 URL 过长")
    private String avatar;

    /** 仅管理员可用：1正常 0关闭 */
    private Integer status;
}
