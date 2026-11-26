package com.tieba.service;

import com.tieba.common.ErrorCode;
import com.tieba.common.PageResult;
import com.tieba.common.UserContext;
import com.tieba.common.constant.Constants;
import com.tieba.dto.request.UserSaveReq;
import com.tieba.dto.vo.UserAdminVO;
import com.tieba.entity.User;
import com.tieba.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 后台用户管理（UC50–UC57）。
 *
 * <p>三条硬性约束（docs/02 第 2.2 节）：
 * <ol>
 *   <li>管理员<b>不能删除自己</b>（UC54）</li>
 *   <li>管理员<b>不能封禁自己</b>（UC55）</li>
 *   <li>封禁只拦登录与发言，<b>历史帖子保留可见</b>，不删内容（docs/00 第 7 节）</li>
 * </ol>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminUserService {

    /** 重置密码后的初始密码（仅此一次展示给管理员） */
    private static final String INITIAL_PASSWORD = "Tieba@123456";

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final NotificationService notificationService;

    // ---------------- UC50 查看用户列表 / UC51 搜索用户 ----------------

    /** 列表与搜索共用：keyword 为空即列表，非空即搜索 */
    public PageResult<UserAdminVO> page(String keyword, Integer page, Integer size) {
        int p = PageResult.normalizePage(page);
        int s = PageResult.normalizeSize(size);
        String kw = (keyword == null || keyword.isBlank()) ? null : keyword.trim();
        long total = userMapper.countAdmin(kw);
        List<UserAdminVO> records = total == 0
                ? List.of() : userMapper.selectAdminPage(kw, PageResult.offset(p, s), s);
        return PageResult.of(total, p, s, records);
    }

    // ---------------- UC52 新增用户 ----------------

    @Transactional(rollbackFor = Exception.class)
    public String create(UserSaveReq req) {
        if (req.getUsername() == null || req.getUsername().isBlank()) {
            throw ErrorCode.PARAM_INVALID.toException("请输入用户名");
        }
        if (req.getPassword() == null || req.getPassword().isBlank()) {
            throw ErrorCode.PARAM_INVALID.toException("请输入密码");
        }
        if (userMapper.countByUsername(req.getUsername(), null) > 0) {
            throw ErrorCode.USERNAME_EXISTS.toException();
        }
        String email = blankToNull(req.getEmail());
        if (email != null && userMapper.countByEmail(email, null) > 0) {
            throw ErrorCode.EMAIL_EXISTS.toException();
        }

        User user = new User();
        user.setUsername(req.getUsername());
        user.setPassword(passwordEncoder.encode(req.getPassword()));
        user.setNickname(req.getNickname() == null || req.getNickname().isBlank()
                ? req.getUsername() : req.getNickname());
        user.setEmail(email);
        user.setRole(normalizeRole(req.getRole()));
        user.setStatus(req.getStatus() == null ? Constants.UserStatus.NORMAL : req.getStatus());
        user.setGender(0);
        user.setExperience(0);
        user.setUserLevel(1);
        userMapper.insert(user);

        log.info("管理员 {} 新增用户 {}", UserContext.getUserId(), user.getUsername());
        return String.valueOf(user.getId());
    }

    // ---------------- UC53 编辑用户 ----------------

    @Transactional(rollbackFor = Exception.class)
    public void update(Long userId, UserSaveReq req) {
        User existing = userMapper.selectById(userId);
        if (existing == null) {
            throw ErrorCode.NOT_FOUND.toException("用户不存在");
        }
        String email = blankToNull(req.getEmail());
        if (email != null && userMapper.countByEmail(email, userId) > 0) {
            throw ErrorCode.EMAIL_EXISTS.toException();
        }

        User user = new User();
        user.setId(userId);
        user.setNickname(req.getNickname() == null || req.getNickname().isBlank()
                ? existing.getNickname() : req.getNickname());
        user.setEmail(email);
        user.setRole(req.getRole() == null ? existing.getRole() : normalizeRole(req.getRole()));
        user.setStatus(req.getStatus() == null ? existing.getStatus() : req.getStatus());

        // 不允许把自己降级或封禁，避免把自己锁在门外
        if (userId.equals(UserContext.getUserId())) {
            if (Constants.Role.ADMIN.equals(existing.getRole())
                    && !Constants.Role.ADMIN.equals(user.getRole())) {
                throw ErrorCode.CANNOT_OPERATE_SELF.toException("不能取消自己的管理员身份");
            }
            if (Objects.equals(user.getStatus(), Constants.UserStatus.BANNED)) {
                throw ErrorCode.CANNOT_OPERATE_SELF.toException("不能封禁自己");
            }
        }

        userMapper.updateByAdmin(user);

        // 编辑时若填写了密码，一并重置
        if (req.getPassword() != null && !req.getPassword().isBlank()) {
            userMapper.updatePassword(userId, passwordEncoder.encode(req.getPassword()));
        }
    }

    // ---------------- UC54 删除用户 ----------------

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long userId) {
        if (userId.equals(UserContext.getUserId())) {
            throw ErrorCode.CANNOT_OPERATE_SELF.toException("不能删除自己");
        }
        if (userMapper.selectById(userId) == null) {
            throw ErrorCode.NOT_FOUND.toException("用户不存在");
        }
        userMapper.logicalDelete(userId);
        log.info("管理员 {} 删除了用户 {}", UserContext.getUserId(), userId);
    }

    // ---------------- UC55 封禁 / UC56 解封 ----------------

    @Transactional(rollbackFor = Exception.class)
    public void ban(Long userId) {
        if (userId.equals(UserContext.getUserId())) {
            throw ErrorCode.CANNOT_OPERATE_SELF.toException("不能封禁自己");
        }
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw ErrorCode.NOT_FOUND.toException("用户不存在");
        }
        if (Objects.equals(user.getStatus(), Constants.UserStatus.BANNED)) {
            throw ErrorCode.PARAM_INVALID.toException("该用户已被封禁");
        }
        userMapper.updateStatus(userId, Constants.UserStatus.BANNED);

        // 通知用系统消息（senderId = null）
        notificationService.saveAndPush(userId, null, Constants.NotificationType.SYSTEM,
                "账号已被封禁", "你的账号因违规被管理员封禁，如有疑问请联系管理员", null, null);
        log.info("管理员 {} 封禁了用户 {}", UserContext.getUserId(), userId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void unban(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw ErrorCode.NOT_FOUND.toException("用户不存在");
        }
        if (!Objects.equals(user.getStatus(), Constants.UserStatus.BANNED)) {
            throw ErrorCode.PARAM_INVALID.toException("该用户未被封禁");
        }
        userMapper.updateStatus(userId, Constants.UserStatus.NORMAL);
    }

    // ---------------- UC57 重置用户密码 ----------------

    /**
     * 重置为初始密码。
     *
     * <p><b>审计要求：</b>只记录"谁重置了谁的密码"，<b>绝不把明文密码写进日志</b>。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> resetPassword(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw ErrorCode.NOT_FOUND.toException("用户不存在");
        }
        userMapper.updatePassword(userId, passwordEncoder.encode(INITIAL_PASSWORD));
        notificationService.saveAndPush(userId, null, Constants.NotificationType.SYSTEM,
                "密码已被重置", "你的登录密码已被管理员重置，请尽快登录后修改", null, null);

        log.info("管理员 {} 重置了用户 {}（id={}）的密码", UserContext.getUsername(), user.getUsername(), userId);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("userId", String.valueOf(userId));
        result.put("username", user.getUsername());
        result.put("initialPassword", INITIAL_PASSWORD);
        return result;
    }

    // ---------------- 工具 ----------------

    private String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }

    private String normalizeRole(String role) {
        return Constants.Role.ADMIN.equals(role) ? Constants.Role.ADMIN : Constants.Role.USER;
    }
}
