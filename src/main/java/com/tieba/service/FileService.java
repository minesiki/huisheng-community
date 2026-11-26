package com.tieba.service;

import com.tieba.common.ErrorCode;
import com.tieba.common.UserContext;
import com.tieba.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * 文件上传（UC11 头像、UC25 帖子图片）。
 *
 * <p><b>上限取值一律见 docs/00 第 6.1 节</b>：单文件 5MB，类型 jpg/jpeg/png/gif/webp，
 * 帖子图片最多 9 张。
 *
 * <p><b>两个安全要点：</b>
 * <ol>
 *   <li>服务端用 UUID 重命名，<b>绝不使用用户上传的原始文件名</b>——
 *       否则用户上传 {@code ../../application.yml} 会造成路径穿越，直接覆盖服务器文件。</li>
 *   <li>同时校验扩展名与 MIME 前缀，只靠其中一个都能被绕过。</li>
 * </ol>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FileService {

    /** 允许的扩展名（docs/00 第 6.1 节） */
    private static final Set<String> ALLOWED_EXTENSIONS =
            Set.of("jpg", "jpeg", "png", "gif", "webp");

    /** 单文件大小上限 5MB */
    private static final long MAX_SIZE_BYTES = 5L * 1024 * 1024;

    /** 帖子图片数量上限 */
    public static final int MAX_POST_IMAGES = 9;

    private static final DateTimeFormatter DIR_FORMAT = DateTimeFormatter.ofPattern("yyyy/MM");

    private final UserMapper userMapper;

    @Value("${tieba.upload.dir:./uploads}")
    private String uploadDir;

    @Value("${tieba.upload.url-prefix:/uploads}")
    private String urlPrefix;

    // ---------------- UC11 上传/更换头像 ----------------

    @Transactional(rollbackFor = Exception.class)
    public String uploadAvatar(MultipartFile file) {
        Long userId = UserContext.getUserId();
        String url = save(file);

        com.tieba.entity.User user = new com.tieba.entity.User();
        user.setId(userId);
        user.setAvatar(url);
        userMapper.updateAvatar(user);
        return url;
    }

    // ---------------- UC25 上传帖子图片 ----------------

    /** 帖子图片：先返回 URL，再由发帖/编辑接口一并提交（数量与大小上限同上） */
    public String uploadPostImage(MultipartFile file) {
        return save(file);
    }

    // ---------------- 内部实现 ----------------

    private String save(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw ErrorCode.PARAM_INVALID.toException("请选择要上传的文件");
        }
        if (file.getSize() > MAX_SIZE_BYTES) {
            throw ErrorCode.PARAM_INVALID.toException("图片大小不能超过 5MB");
        }

        String original = file.getOriginalFilename();
        String extension = extractExtension(original);
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw ErrorCode.PARAM_INVALID.toException("只支持 jpg / jpeg / png / gif / webp 格式");
        }
        String contentType = file.getContentType();
        if (contentType == null || !contentType.toLowerCase(Locale.ROOT).startsWith("image/")) {
            throw ErrorCode.PARAM_INVALID.toException("文件类型不是图片");
        }

        // ★ 服务端 UUID 重命名，杜绝路径穿越
        String filename = UUID.randomUUID().toString().replace("-", "") + "." + extension;
        String relativeDir = LocalDate.now().format(DIR_FORMAT);

        try {
            Path baseDir = Paths.get(uploadDir).toAbsolutePath().normalize();
            Path targetDir = baseDir.resolve(relativeDir).normalize();
            // 双保险：确认最终路径仍在基目录内
            if (!targetDir.startsWith(baseDir)) {
                throw ErrorCode.PARAM_INVALID.toException("非法的存储路径");
            }
            Files.createDirectories(targetDir);
            file.transferTo(targetDir.resolve(filename).toFile());
        } catch (IOException e) {
            log.error("图片保存失败", e);
            throw ErrorCode.SYSTEM_ERROR.toException("图片保存失败，请稍后重试");
        }

        return urlPrefix + "/" + relativeDir + "/" + filename;
    }

    private String extractExtension(String filename) {
        if (filename == null) {
            return "";
        }
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) {
            return "";
        }
        return filename.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}
