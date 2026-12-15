package com.liuyang.myblog.service;

import com.liuyang.myblog.common.PageResult;
import com.liuyang.myblog.domain.dto.ArticleDTO;
import com.liuyang.myblog.domain.po.BlogArticle;
import com.liuyang.myblog.domain.vo.ArticleVO;
import com.liuyang.myblog.mapper.BlogArticleMapper;
import com.liuyang.myblog.mapper.BlogArticleTagMapper;
import com.liuyang.myblog.mapper.BlogCategoryMapper;
import com.liuyang.myblog.mapper.BlogCommentMapper;
import com.liuyang.myblog.mapper.BlogTagMapper;
import com.liuyang.myblog.service.impl.ArticleServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ArticleServiceImplTest {

    @Mock
    private BlogArticleMapper blogArticleMapper;
    @Mock
    private BlogArticleTagMapper blogArticleTagMapper;
    @Mock
    private BlogTagMapper blogTagMapper;
    @Mock
    private BlogCategoryMapper blogCategoryMapper;
    @Mock
    private BlogCommentMapper blogCommentMapper;
    @Mock
    private TransactionTemplate transactionTemplate;

    private ArticleServiceImpl articleService;

    @BeforeEach
    void setUp() {
        articleService = new ArticleServiceImpl(
                blogArticleMapper, blogArticleTagMapper, blogTagMapper,
                blogCategoryMapper, blogCommentMapper, transactionTemplate
        );
    }

    @Test
    @DisplayName("编辑文章时置空 viewCount 防止覆盖并发阅读量，且省略 status/isTop 时保留原值")
    void testUpdateArticlePreservesViewCountAndFlags() {
        BlogArticle existing = new BlogArticle();
        existing.setId(10L);
        existing.setTitle("旧标题");
        existing.setContent("旧正文");
        existing.setViewCount(88);
        existing.setIsTop(Boolean.TRUE);
        existing.setStatus(Boolean.FALSE);

        when(blogArticleMapper.selectById(10L)).thenReturn(existing);

        ArticleDTO dto = new ArticleDTO();
        dto.setTitle("新标题");
        dto.setContent("新正文");
        // 刻意不传 status 与 isTop

        articleService.updateArticle(10L, dto);

        ArgumentCaptor<BlogArticle> captor = ArgumentCaptor.forClass(BlogArticle.class);
        verify(blogArticleMapper).updateById(captor.capture());
        BlogArticle updated = captor.getValue();

        assertNull(updated.getViewCount(), "编辑文章不应把旧 viewCount 写回数据库");
        assertEquals(Boolean.TRUE, updated.getIsTop(), "未传 isTop 时应保留原置顶状态");
        assertEquals(Boolean.FALSE, updated.getStatus(), "未传 status 时应保留原草稿状态");
    }

    @Test
    @DisplayName("删除文章时同步清理关联标签与评论，避免仪表盘残留幽灵评论数")
    void testDeleteArticleCleansUpCommentsAndTags() {
        when(blogArticleMapper.deleteById(10L)).thenReturn(1);

        articleService.deleteArticle(10L);

        verify(blogArticleTagMapper).delete(any());
        verify(blogCommentMapper).delete(any());
    }

    @Test
    @DisplayName("多选标签按交集筛选：去重后调用全匹配查询，无交集时直接返回空页")
    void testPageArticlesMultiTagIntersectionEmpty() {
        when(blogArticleTagMapper.selectArticleIdsByAllTags(List.of(1L, 2L), 2)).thenReturn(List.of());

        PageResult<ArticleVO> result = articleService.pageArticles(1L, 10L, null, true, 1L, List.of(1L, 2L, 1L), false);

        assertEquals(0L, result.getTotal());
        assertTrue(result.getRecords().isEmpty());
        verify(blogArticleTagMapper).selectArticleIdsByAllTags(List.of(1L, 2L), 2);
        verify(blogArticleMapper, never()).selectPage(any(), any());
    }
}
