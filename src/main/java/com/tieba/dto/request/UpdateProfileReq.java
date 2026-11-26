package com.tieba.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 修改个人资料（UC10）。 */
@Data
public class UpdateProfileReq {

    @Size(max = 20, message = "昵称最多 20 字")
    private String nickname;

    @Min(value = 0, message = "性别取值 0/1/2")
    @Max(value = 2, message = "性别取值 0/1/2")
    private Integer gender;

    /** yyyy-MM-dd */
    private String birthday;

    @Size(max = 255, message = "个性签名最多 255 字")
    private String signature;
}
