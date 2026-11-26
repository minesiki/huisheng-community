package com.tieba.dto.request;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/** 批量操作（UC71 批量删除帖子）。全成全败：任一 ID 无效则整体拒绝。 */
@Data
public class BatchIdsReq {

    @NotEmpty(message = "请至少选择一条记录")
    @Size(max = 100, message = "单次批量操作最多 100 条")
    private List<String> ids;
}
