package com.campustrade.controller;

import com.campustrade.common.Result;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/api/file")
public class FileController {

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("jpg", "jpeg", "png", "webp");
    private static final long MAX_FILE_SIZE = 5L * 1024 * 1024;
    private static final int MAX_BATCH_SIZE = 9;

    @Value("${file.upload-dir:./uploads}")
    private String uploadDir;

    @PostMapping("/upload")
    public Result<String> upload(@RequestParam("file") MultipartFile file) {
        String validationError = validateFile(file);
        if (validationError != null) {
            return Result.error(400, validationError);
        }

        try {
            return Result.success("/uploads/" + store(file));
        } catch (IOException | IllegalStateException e) {
            return Result.error(500, "上传失败，请稍后重试");
        }
    }

    @PostMapping("/uploads")
    public Result<String> uploads(@RequestParam("files") MultipartFile[] files) {
        if (files == null || files.length == 0) {
            return Result.error(400, "请选择文件");
        }
        if (files.length > MAX_BATCH_SIZE) {
            return Result.error(400, "单次最多上传 " + MAX_BATCH_SIZE + " 张图片");
        }

        for (MultipartFile file : files) {
            String validationError = validateFile(file);
            if (validationError != null) {
                return Result.error(400, validationError);
            }
        }

        try {
            List<String> urls = new ArrayList<>();
            for (MultipartFile file : files) {
                urls.add("/uploads/" + store(file));
            }
            return Result.success(String.join(",", urls));
        } catch (IOException | IllegalStateException e) {
            return Result.error(500, "上传失败，请稍后重试");
        }
    }

    private String store(MultipartFile file) throws IOException {
        Path directory = Paths.get(uploadDir).toAbsolutePath().normalize();
        Files.createDirectories(directory);

        String extension = getExtension(file.getOriginalFilename());
        String filename = UUID.randomUUID() + "." + extension;
        file.transferTo(directory.resolve(filename));
        return filename;
    }

    private String validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return "请选择文件";
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            return "单张图片不能超过 5MB";
        }

        String contentType = file.getContentType();
        if (contentType == null || !contentType.toLowerCase(Locale.ROOT).startsWith("image/")) {
            return "仅支持图片文件";
        }

        String extension = getExtension(file.getOriginalFilename());
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            return "仅支持 jpg、jpeg、png、webp 格式";
        }
        return null;
    }

    private String getExtension(String filename) {
        if (filename == null) {
            return "";
        }
        int dotIndex = filename.lastIndexOf('.');
        if (dotIndex < 0 || dotIndex == filename.length() - 1) {
            return "";
        }
        return filename.substring(dotIndex + 1).toLowerCase(Locale.ROOT);
    }
}
