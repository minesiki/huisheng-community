package com.tieba.service;

import com.tieba.common.BizException;
import com.tieba.common.ErrorCode;
import com.tieba.common.PageResult;
import com.tieba.common.UserContext;
import com.tieba.dto.request.UpdatePasswordReq;
import com.tieba.dto.request.UpdateProfileReq;
import com.tieba.dto.vo.BoardVO;
import com.tieba.dto.vo.PostListVO;
import com.tieba.dto.vo.ReplyVO;
import com.tieba.dto.vo.UserProfileVO;
import com.tieba.entity.SignIn;
import com.tieba.entity.User;
import com.tieba.mapper.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 个人中心（UC09–UC17）。
 *
 * <p>本类里 UC17 每日签到是<b>并发保护的代表性用例</b>：不预查、直接 INSERT、
 * 捕获唯一键冲突（见 docs/01 第 6.5.2 节）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserService {

    /** 每次签到获得经验 */
    private static final int SIGN_IN_EXPERIENCE = 5;
    /** 每多少经验升一级 */
    private static final int EXPERIENCE_PER_LEVEL = 100;
    /** 等级上限 */
    private static final int MAX_LEVEL = 10;

    private final UserMapper userMapper;
    private final PostMapper postMapper;
    private final ReplyMapper replyMapper;
    private final CollectMapper collectMapper;
    private final BoardMapper boardMapper;
    private final SignInMapper signInMapper;
    private final UserFollowService userFollowService;
    private final PasswordEncoder passwordEncoder;

    // ---------------- UC09 查看个人主页 ----------------

    /** 查看自己的资料 */
    public UserProfileVO myProfile() {
        return buildProfile(UserContext.getUserId());
    }

    /** 查看他人主页（UC09 的另一半） */
    public UserProfileVO profileOf(Long userId) {
        return buildProfile(userId);
    }

    private UserProfileVO buildProfile(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw ErrorCode.NOT_FOUND.toException("用户不存在");
        }
        UserProfileVO vo = new UserProfileVO();
        vo.setId(String.valueOf(user.getId()));
        vo.setUsername(user.getUsername());
        vo.setNickname(user.getNickname());
        vo.setAvatar(user.getAvatar());
        vo.setGender(user.getGender());
        vo.setBirthday(user.getBirthday() == null ? null : user.getBirthday().toString());
        vo.setSignature(user.getSignature());
        vo.setExperience(user.getExperience());
        vo.setUserLevel(user.getUserLevel());
        vo.setPostCount(userMapper.countUserPosts(userId));
        // 人物关注：游客访问他人主页时 viewerId 为 null，followed 恒为 0
        userFollowService.fillRelation(vo, UserContext.getUserIdOrNull());
        return vo;
    }

    // ---------------- UC10 修改个人资料 ----------------

    @Transactional(rollbackFor = Exception.class)
    public void updateProfile(UpdateProfileReq req) {
        Long userId = UserContext.getUserId();
        User user = new User();
        user.setId(userId);
        user.setNickname(req.getNickname());
        user.setGender(req.getGender());
        user.setSignature(req.getSignature());
        if (req.getBirthday() != null && !req.getBirthday().isBlank()) {
            try {
                user.setBirthday(LocalDate.parse(req.getBirthday(), DateTimeFormatter.ISO_LOCAL_DATE));
            } catch (Exception e) {
                throw ErrorCode.PARAM_INVALID.toException("生日格式应为 yyyy-MM-dd");
            }
        }
        // 昵称未传时保持原值：MyBatis 的动态判断不在这里做，先查出原值兜底
        if (user.getNickname() == null || user.getNickname().isBlank()) {
            User old = userMapper.selectById(userId);
            user.setNickname(old.getNickname());
        }
        userMapper.updateProfile(user);
    }

    // ---------------- UC12 修改密码 ----------------

    @Transactional(rollbackFor = Exception.class)
    public void updatePassword(UpdatePasswordReq req) {
        if (!req.getNewPassword().equals(req.getConfirmPassword())) {
            throw ErrorCode.PARAM_INVALID.toException("两次输入的新密码不一致");
        }
        Long userId = UserContext.getUserId();
        User user = userMapper.selectById(userId);
        if (!passwordEncoder.matches(req.getOldPassword(), user.getPassword())) {
            throw ErrorCode.OLD_PASSWORD_WRONG.toException();
        }
        userMapper.updatePassword(userId, passwordEncoder.encode(req.getNewPassword()));
        log.info("用户 {} 修改了密码", userId);
    }

    // ---------------- UC17 每日签到 ----------------

    /**
     * 每日签到。
     *
     * <p><b>并发处理：</b>不做"先查有没有签到"，直接 INSERT，靠
     * {@code uk_user_date(user_id, sign_date)} 兜底，捕获 {@link DuplicateKeyException}。
     * 高并发下两个请求可能同时通过预查再双双 INSERT，异常照样会抛，只是代码更长。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> signIn() {
        Long userId = UserContext.getUserId();
        LocalDate today = LocalDate.now();

        SignIn record = new SignIn();
        record.setUserId(userId);
        record.setSignDate(today);
        record.setExperience(SIGN_IN_EXPERIENCE);
        try {
            signInMapper.insert(record);
        } catch (DuplicateKeyException e) {
            throw new BizException(ErrorCode.ALREADY_SIGNED_IN);
        }

        userMapper.addExperience(userId, SIGN_IN_EXPERIENCE);
        userMapper.updateLastSignDate(userId, today);

        User user = userMapper.selectById(userId);
        int newLevel = calcLevel(user.getExperience());
        if (!Objects.equals(user.getUserLevel(), newLevel)) {
            userMapper.updateLevel(userId, newLevel);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("experience", user.getExperience());
        result.put("userLevel", newLevel);
        result.put("gainExperience", SIGN_IN_EXPERIENCE);
        result.put("signDate", today.toString());
        return result;
    }

    private int calcLevel(Integer experience) {
        int exp = experience == null ? 0 : experience;
        return Math.min(1 + exp / EXPERIENCE_PER_LEVEL, MAX_LEVEL);
    }

    // ---------------- UC13–UC16 我的发帖 / 回复 / 收藏 / 关注的吧 ----------------

    public PageResult<PostListVO> myPosts(Integer page, Integer size) {
        Long userId = UserContext.getUserId();
        int p = PageResult.normalizePage(page);
        int s = PageResult.normalizeSize(size);
        long total = postMapper.countMine(userId);
        List<PostListVO> records = total == 0
                ? List.of() : postMapper.selectMine(userId, PageResult.offset(p, s), s);
        return PageResult.of(total, p, s, records);
    }

    public PageResult<ReplyVO> myReplies(Integer page, Integer size) {
        Long userId = UserContext.getUserId();
        int p = PageResult.normalizePage(page);
        int s = PageResult.normalizeSize(size);
        long total = replyMapper.countMine(userId);
        List<ReplyVO> records = total == 0
                ? List.of() : replyMapper.selectMine(userId, PageResult.offset(p, s), s);
        return PageResult.of(total, p, s, records);
    }

    public PageResult<PostListVO> myCollections(Integer page, Integer size) {
        Long userId = UserContext.getUserId();
        int p = PageResult.normalizePage(page);
        int s = PageResult.normalizeSize(size);
        long total = collectMapper.countMyCollects(userId);
        List<PostListVO> records = total == 0
                ? List.of() : collectMapper.selectMyCollects(userId, PageResult.offset(p, s), s);
        return PageResult.of(total, p, s, records);
    }

    public PageResult<BoardVO> myBoards(Integer page, Integer size) {
        Long userId = UserContext.getUserId();
        int p = PageResult.normalizePage(page);
        int s = PageResult.normalizeSize(size);
        long total = boardMapper.countMyBoards(userId);
        List<BoardVO> records = total == 0
                ? List.of() : boardMapper.selectMyBoards(userId, PageResult.offset(p, s), s);
        return PageResult.of(total, p, s, records);
    }
}
