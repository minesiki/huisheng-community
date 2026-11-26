package com.tieba.dto.request;

import jakarta.validation.constraints.Size;
import lombok.Data;

/** 发布吧公告（UC47，上限 500 字见 docs/00 第 6 节）。 */
@Data
public class NoticeReq {

    @Size(max = 500, message = "吧公告最多 500 字")
    private String notice;
}
