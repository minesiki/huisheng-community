package com.tieba.controller;

import com.tieba.annotation.RequireLogin;
import com.tieba.common.ErrorCode;
import com.tieba.common.PageResult;
import com.tieba.common.Result;
import com.tieba.dto.request.UpdatePasswordReq;
import com.tieba.dto.request.UpdateProfileReq;
import com.tieba.dto.vo.BoardVO;
import com.tieba.dto.vo.FollowingUserVO;
import com.tieba.dto.vo.PostListVO;
import com.tieba.dto.vo.ReplyVO;
import com.tieba.dto.vo.UserProfileVO;
import com.tieba.service.UserFollowService;
import com.tieba.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** 个人中心（UC09–UC17）。 */
@Tag(name = "02 用户与个人中心", description = "资料、头像、密码、签到、我的发帖/回复/收藏/关注")
@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final UserFollowService userFollowService;

    @Operation(summary = "获取当前登录用户信息（UC09）")
    @RequireLogin
    @GetMapping("/me")
    public Result<UserProfileVO> me() {
        return Result.ok(userService.myProfile());
    }

    @Operation(summary = "查看他人主页（UC09）", description = "公开接口")
    @GetMapping("/{id}/profile")
    public Result<UserProfileVO> profile(@PathVariable String id) {
        return Result.ok(userService.profileOf(parseId(id)));
    }

    @Operation(summary = "修改个人资料（UC10）")
    @RequireLogin
    @PutMapping("/me")
    public Result<Void> updateProfile(@Valid @RequestBody UpdateProfileReq req) {
        userService.updateProfile(req);
        return Result.ok();
    }

    @Operation(summary = "修改密码（UC12）", description = "原密码错误返回 409/10303")
    @RequireLogin
    @PutMapping("/me/password")
    public Result<Void> updatePassword(@Valid @RequestBody UpdatePasswordReq req) {
        userService.updatePassword(req);
        return Result.ok();
    }

    @Operation(summary = "每日签到（UC17）", description = "重复签到返回 409/10304；返回获得经验与当前等级")
    @RequireLogin
    @PostMapping("/me/sign-in")
    public Result<Map<String, Object>> signIn() {
        return Result.ok(userService.signIn());
    }

    @Operation(summary = "我的发帖（UC13）")
    @RequireLogin
    @GetMapping("/me/posts")
    public Result<PageResult<PostListVO>> myPosts(@RequestParam(required = false) Integer page,
                                                  @RequestParam(required = false) Integer size) {
        return Result.ok(userService.myPosts(page, size));
    }

    @Operation(summary = "我的回复（UC14）")
    @RequireLogin
    @GetMapping("/me/replies")
    public Result<PageResult<ReplyVO>> myReplies(@RequestParam(required = false) Integer page,
                                                 @RequestParam(required = false) Integer size) {
        return Result.ok(userService.myReplies(page, size));
    }

    @Operation(summary = "我的收藏（UC15）")
    @RequireLogin
    @GetMapping("/me/collections")
    public Result<PageResult<PostListVO>> myCollections(@RequestParam(required = false) Integer page,
                                                        @RequestParam(required = false) Integer size) {
        return Result.ok(userService.myCollections(page, size));
    }

    @Operation(summary = "我关注的吧（UC16）")
    @RequireLogin
    @GetMapping("/me/boards")
    public Result<PageResult<BoardVO>> myBoards(@RequestParam(required = false) Integer page,
                                                @RequestParam(required = false) Integer size) {
        return Result.ok(userService.myBoards(page, size));
    }

    // ---------------- 人物关注（UC84–UC86，docs/EXTENSIONS.md 追加） ----------------

    @Operation(summary = "关注用户（UC84）",
            description = "幂等，重复关注不报错也不重复计数；不能关注自己、不存在或已封禁的用户")
    @RequireLogin
    @PostMapping("/{id}/follow")
    public Result<Void> followUser(@PathVariable String id) {
        userFollowService.follow(parseId(id));
        return Result.ok();
    }

    @Operation(summary = "取消关注用户（UC85）", description = "幂等，未关注过也返回成功")
    @RequireLogin
    @DeleteMapping("/{id}/follow")
    public Result<Void> unfollowUser(@PathVariable String id) {
        userFollowService.unfollow(parseId(id));
        return Result.ok();
    }

    @Operation(summary = "我关注的用户（UC86）",
            description = "keyword 可匹配昵称/用户名/签名；返回分页列表，每条含 id/username/nickname/avatar/signature/followed/followerCount/followingCount")
    @RequireLogin
    @GetMapping("/me/following")
    public Result<PageResult<FollowingUserVO>> myFollowing(@RequestParam(required = false) String keyword,
                                                           @RequestParam(required = false) Integer page,
                                                           @RequestParam(required = false) Integer size) {
        return Result.ok(userFollowService.pageFollowing(keyword, page, size));
    }

    private Long parseId(String raw) {
        try {
            return Long.valueOf(raw);
        } catch (NumberFormatException e) {
            throw ErrorCode.PARAM_INVALID.toException("用户 ID 不合法");
        }
    }
}
