package com.tieba.controller;

import com.tieba.annotation.RequireLogin;
import com.tieba.common.Result;
import com.tieba.service.FileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 文件上传（UC11 头像、UC25 帖子图片）。
 *
 * <p>上限：单文件 5MB、类型 jpg/jpeg/png/gif/webp、帖子图片最多 9 张
 * （唯一权威定义见 docs/00 第 6.1 节）。
 * 服务端一律 UUID 重命名，杜绝路径穿越。
 */
@Tag(name = "03 文件上传", description = "头像与帖子图片上传")
@RestController
@RequestMapping("/api/v1/files")
@RequiredArgsConstructor
public class FileController {

    private final FileService fileService;

    @Operation(summary = "上传/更换头像（UC11）", description = "表单字段名固定为 file")
    @RequireLogin
    @PostMapping("/avatar")
    public Result<Map<String, String>> uploadAvatar(@RequestParam("file") MultipartFile file) {
        String url = fileService.uploadAvatar(file);
        return Result.ok(urlResult(url));
    }

    @Operation(summary = "上传帖子图片（UC25）", description = "先拿到 url，再随发帖/编辑接口提交")
    @RequireLogin
    @PostMapping("/post-image")
    public Result<Map<String, String>> uploadPostImage(@RequestParam("file") MultipartFile file) {
        String url = fileService.uploadPostImage(file);
        return Result.ok(urlResult(url));
    }

    @Operation(summary = "通用图片上传", description = "与上面两个接口共用底层实现")
    @RequireLogin
    @PostMapping("/upload")
    public Result<Map<String, String>> upload(@RequestParam("file") MultipartFile file) {
        String url = fileService.uploadPostImage(file);
        return Result.ok(urlResult(url));
    }

    private Map<String, String> urlResult(String url) {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("url", url);
        return map;
    }
}
