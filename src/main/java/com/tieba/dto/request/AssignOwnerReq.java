package com.tieba.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** 任命吧主（UC62）。 */
@Data
public class AssignOwnerReq {

    @NotBlank(message = "请指定吧主用户")
    private String userId;
}
