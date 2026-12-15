package com.liuyang.myblog.service.impl;

import com.liuyang.myblog.common.BusinessException;
import com.liuyang.myblog.domain.po.BlogFile;
import com.liuyang.myblog.domain.vo.FileUploadVO;
import com.liuyang.myblog.mapper.BlogFileMapper;
import com.liuyang.myblog.service.FileService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Slf4j
@Service
/**
 * 文件业务逻辑接口实现类
 */
public class FileServiceImpl implements FileService {
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(
            // 图片格式（不含 svg：svg 可内嵌 <script>，而上传目录与站点同源，
            // 打开即执行，构成存储型 XSS；需要图标的场景请改用 png/webp）
            "jpg", "jpeg", "png", "gif", "webp", "ico", "bmp",
            // 文档格式
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md",
            // 压缩包格式
            "zip", "rar", "7z", "tar", "gz",
            // 音视频格式
            "mp3", "mp4", "wav", "webm"
    );

    private final BlogFileMapper blogFileMapper;

    @Value("${blog.upload.dir:uploads}")
    private String uploadDir;

    public FileServiceImpl(BlogFileMapper blogFileMapper) {
        this.blogFileMapper = blogFileMapper;
    }
    /**
     * 上传文件
     */

    /**
     * 上传文件：
     * 1. 不在事务内包裹磁盘 I/O，避免上传期间长期占用数据库连接；
     * 2. 对图片扩展名额外校验文件头魔数，防范伪装后缀的恶意文件；
     * 3. 若数据库入库失败，自动回滚清理已写入磁盘的文件，避免残留孤儿文件。
     */
    @Override
    public FileUploadVO uploadImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw BusinessException.badRequest("file is required");
        }
        String originalFilename = sanitizeOriginalFilename(file.getOriginalFilename());
        String extension = getExtension(originalFilename);
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw BusinessException.badRequest("unsupported file extension: ." + extension);
        }
        verifyImageMagicBytesIfApplicable(file, extension);

        String datePath = LocalDate.now().toString();
        String filename = UUID.randomUUID().toString().replace("-", "") + "." + extension;
        Path targetDir = Paths.get(uploadDir).toAbsolutePath().normalize().resolve(datePath);
        Path targetPath = targetDir.resolve(filename).normalize();
        if (!targetPath.startsWith(targetDir)) {
            throw BusinessException.badRequest("invalid filename");
        }

        try {
            Files.createDirectories(targetDir);
            file.transferTo(targetPath);
        } catch (IOException e) {
            throw new IllegalStateException("failed to save file", e);
        }

        String url = "/api/files/" + datePath + "/" + filename;

        BlogFile blogFile = new BlogFile();
        blogFile.setOriginalName(originalFilename);
        blogFile.setFileName(filename);
        blogFile.setUrl(url);
        blogFile.setFileType(extension);
        blogFile.setFileSize(file.getSize());
        try {
            blogFileMapper.insert(blogFile);
        } catch (RuntimeException e) {
            try {
                Files.deleteIfExists(targetPath);
            } catch (IOException cleanupEx) {
                log.warn("数据库记录写入失败后清理磁盘文件异常: {}", targetPath, cleanupEx);
            }
            throw e;
        }

        return new FileUploadVO(url, filename);
    }

    private String sanitizeOriginalFilename(String raw) {
        if (!StringUtils.hasText(raw)) {
            return "";
        }
        String cleaned = raw.replace('\\', '/');
        int lastSlash = cleaned.lastIndexOf('/');
        if (lastSlash >= 0) {
            cleaned = cleaned.substring(lastSlash + 1);
        }
        cleaned = cleaned.trim();
        return cleaned.length() > 255 ? cleaned.substring(cleaned.length() - 255) : cleaned;
    }

    private void verifyImageMagicBytesIfApplicable(MultipartFile file, String extension) {
        if (!Set.of("png", "jpg", "jpeg", "gif", "webp", "bmp", "ico").contains(extension)) {
            return;
        }
        byte[] header = new byte[12];
        int read;
        try (InputStream in = file.getInputStream()) {
            read = in.read(header);
        } catch (IOException e) {
            throw new IllegalStateException("failed to inspect uploaded file", e);
        }
        if (read < 2 || !matchesImageSignature(extension, header, read)) {
            throw BusinessException.badRequest("文件内容与图片格式不匹配");
        }
    }

    private boolean matchesImageSignature(String ext, byte[] h, int len) {
        return switch (ext) {
            case "png" -> len >= 8
                    && (h[0] & 0xFF) == 0x89 && h[1] == 0x50 && h[2] == 0x4E && h[3] == 0x47
                    && h[4] == 0x0D && h[5] == 0x0A && h[6] == 0x1A && h[7] == 0x0A;
            case "jpg", "jpeg" -> len >= 3
                    && (h[0] & 0xFF) == 0xFF && (h[1] & 0xFF) == 0xD8 && (h[2] & 0xFF) == 0xFF;
            case "gif" -> len >= 6
                    && h[0] == 'G' && h[1] == 'I' && h[2] == 'F' && h[3] == '8'
                    && (h[4] == '7' || h[4] == '9') && h[5] == 'a';
            case "webp" -> len >= 12
                    && h[0] == 'R' && h[1] == 'I' && h[2] == 'F' && h[3] == 'F'
                    && h[8] == 'W' && h[9] == 'E' && h[10] == 'B' && h[11] == 'P';
            case "bmp" -> h[0] == 'B' && h[1] == 'M';
            case "ico" -> len >= 4
                    && h[0] == 0x00 && h[1] == 0x00 && h[2] == 0x01 && h[3] == 0x00;
            default -> true;
        };
    }    /**
     * 获取Extension
     */


    private String getExtension(String filename) {
        if (!StringUtils.hasText(filename) || !filename.contains(".")) {
            throw BusinessException.badRequest("file extension is required");
        }
        return filename.substring(filename.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
    }
}
