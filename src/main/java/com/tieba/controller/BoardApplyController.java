package com.tieba.controller;

import com.tieba.annotation.RequireLogin;
import com.tieba.common.PageResult;
import com.tieba.common.Result;
import com.tieba.dto.request.CreateBoardApplyReq;
import com.tieba.dto.vo.BoardApplyVO;
import com.tieba.service.BoardApplyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/** 建吧申请的提交与查看（UC20、UC21）。审核入口在后台控制器。 */
@Tag(name = "05 建吧申请", description = "用户提交建吧申请、查看自己的申请进度")
@RestController
@RequestMapping("/api/v1/board-applies")
@RequiredArgsConstructor
public class BoardApplyController {

    private final BoardApplyService boardApplyService;

    @Operation(summary = "申请创建吧（UC20）",
            description = "本接口只创建申请、不创建吧；吧名已被占用返回 409/10305，重复申请返回 409/10306")
    @RequireLogin
    @PostMapping
    public Result<String> apply(@Valid @RequestBody CreateBoardApplyReq req) {
        return Result.ok(boardApplyService.apply(req));
    }

    @Operation(summary = "查看我的建吧申请（UC21）", description = "含审核状态与驳回原因")
    @RequireLogin
    @GetMapping("/mine")
    public Result<PageResult<BoardApplyVO>> mine(@RequestParam(required = false) Integer page,
                                                 @RequestParam(required = false) Integer size) {
        return Result.ok(boardApplyService.mine(page, size));
    }
}
