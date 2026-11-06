package com.liuyang.myblog.task;

import com.liuyang.myblog.domain.po.BlogFile;
import com.liuyang.myblog.mapper.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FileCleanupTaskTest {

    @Mock
    private BlogFileMapper blogFileMapper;
    @Mock
    private BlogArticleMapper blogArticleMapper;
    @Mock
    private BlogPageMapper blogPageMapper;
    @Mock
    private BlogFriendLinkMapper blogFriendLinkMapper;
    @Mock
    private BlogConfigMapper blogConfigMapper;
    @Mock
    private BlogUserMapper blogUserMapper;

    private FileCleanupTask fileCleanupTask;

    @TempDir
    Path tempUploadDir;

    @BeforeEach
    void setUp() {
        fileCleanupTask = new FileCleanupTask(
                blogFileMapper,
                blogArticleMapper,
                blogPageMapper,
                blogFriendLinkMapper,
                blogConfigMapper,
                blogUserMapper
        );
        ReflectionTestUtils.setField(fileCleanupTask, "uploadDir", tempUploadDir.toString());
        ReflectionTestUtils.setField(fileCleanupTask, "cleanupEnabled", true);
    }

    @Test
    @DisplayName("用户头像被引用时，不应被作为孤儿文件误删")
    void testDoNotDeleteUserAvatar() throws IOException {
        String filename = "avatar.png";
        Path dateDir = tempUploadDir.resolve("2026-11-06");
        Files.createDirectories(dateDir);
        Path testFile = dateDir.resolve(filename);
        Files.write(testFile, new byte[]{1, 2, 3});

        String url = "/api/files/2026-11-06/" + filename;
        BlogFile blogFile = new BlogFile();
        blogFile.setId(100L);
        blogFile.setUrl(url);
        blogFile.setCreateTime(LocalDateTime.now().minusDays(2));

        when(blogFileMapper.selectList(any())).thenReturn(List.of(blogFile));
        when(blogArticleMapper.selectCount(any())).thenReturn(0L);
        when(blogPageMapper.selectCount(any())).thenReturn(0L);
        when(blogFriendLinkMapper.selectCount(any())).thenReturn(0L);
        when(blogConfigMapper.selectCount(any())).thenReturn(0L);
        // 关键：用户头像存在该引用
        when(blogUserMapper.selectCount(any())).thenReturn(1L);

        fileCleanupTask.cleanupOrphanedFiles();

        assertTrue(Files.exists(testFile), "用户头像文件应被保留，不能被误删");
        verify(blogFileMapper, never()).deleteById(any(Long.class));
    }

    @Test
    @DisplayName("任何地方都未引用的真正孤儿文件应被物理与数据库删除")
    void testDeleteTrulyOrphanedFile() throws IOException {
        String filename = "orphan.png";
        Path dateDir = tempUploadDir.resolve("2026-11-06");
        Files.createDirectories(dateDir);
        Path testFile = dateDir.resolve(filename);
        Files.write(testFile, new byte[]{1, 2, 3});

        String url = "/api/files/2026-11-06/" + filename;
        BlogFile blogFile = new BlogFile();
        blogFile.setId(200L);
        blogFile.setUrl(url);
        blogFile.setCreateTime(LocalDateTime.now().minusDays(2));

        when(blogFileMapper.selectList(any())).thenReturn(List.of(blogFile));
        when(blogArticleMapper.selectCount(any())).thenReturn(0L);
        when(blogPageMapper.selectCount(any())).thenReturn(0L);
        when(blogFriendLinkMapper.selectCount(any())).thenReturn(0L);
        when(blogConfigMapper.selectCount(any())).thenReturn(0L);
        when(blogUserMapper.selectCount(any())).thenReturn(0L);

        fileCleanupTask.cleanupOrphanedFiles();

        assertFalse(Files.exists(testFile), "无主孤儿文件应被物理删除");
        verify(blogFileMapper).deleteById(200L);
    }
}
