package com.tieba.controller;

import com.tieba.annotation.RequireLogin;
import com.tieba.common.PageResult;
import com.tieba.common.Result;
import com.tieba.dto.vo.NotificationVO;
import com.tieba.service.NotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 通知（UC36–UC39）。
 *
 * <p>新通知由 WebSocket 主动推送（{@code ws://host/ws?token=...}）；
 * <b>本组接口是断线补全的兜底路径</b>——所有通知先落库再推送，
 * 因此重连后调用未读数与列表接口即可拿到离线期间的全部消息。
 */
@Tag(name = "09 通知", description = "通知列表、未读数、标记已读；新通知由 WebSocket 实时推送")
@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;

    @Operation(summary = "通知列表（UC36）")
    @RequireLogin
    @GetMapping
    public Result<PageResult<NotificationVO>> list(@RequestParam(required = false) Integer page,
                                                  @RequestParam(required = false) Integer size) {
        return Result.ok(notificationService.page(com.tieba.common.UserContext.getUserId(), page, size));
    }

    @Operation(summary = "未读消息数（UC37）",
            description = "导航栏角标。前端收到的 WebSocket 推送本地 +1；断线重连后必须重新调用一次以补全")
    @RequireLogin
    @GetMapping("/unread-count")
    public Result<Map<String, Integer>> unreadCount() {
        int count = notificationService.unreadCount(com.tieba.common.UserContext.getUserId());
        Map<String, Integer> map = new LinkedHashMap<>();
        map.put("count", count);
        return Result.ok(map);
    }

    @Operation(summary = "标记单条已读（UC38）", description = "非本人通知返回 403")
    @RequireLogin
    @PutMapping("/{id}/read")
    public Result<Void> markRead(@PathVariable Long id) {
        notificationService.markRead(com.tieba.common.UserContext.getUserId(), id);
        return Result.ok();
    }

    @Operation(summary = "全部标记已读（UC39）")
    @RequireLogin
    @PutMapping("/read-all")
    public Result<Integer> markAllRead() {
        return Result.ok(notificationService.markAllRead(com.tieba.common.UserContext.getUserId()));
    }
}
