package com.liuyang.myblog.service;

import com.liuyang.myblog.domain.vo.DashboardStatsVO;
import com.liuyang.myblog.mapper.BlogArticleMapper;
import com.liuyang.myblog.mapper.BlogCategoryMapper;
import com.liuyang.myblog.mapper.BlogCommentMapper;
import com.liuyang.myblog.mapper.BlogTagMapper;
import com.liuyang.myblog.service.impl.DashboardServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DashboardServiceImplTest {

    @Mock
    private BlogArticleMapper blogArticleMapper;
    @Mock
    private BlogTagMapper blogTagMapper;
    @Mock
    private BlogCommentMapper blogCommentMapper;
    @Mock
    private BlogCategoryMapper blogCategoryMapper;

    @Test
    @DisplayName("仪表盘通过聚合 SQL 正确汇总文章、评论、标签与分类统计")
    void testGetStatsAggregatesCorrectly() {
        when(blogArticleMapper.selectArticleStats()).thenReturn(Map.of(
                "totalArticles", 12L,
                "publishedArticles", new BigDecimal("10"),
                "hiddenArticles", new BigDecimal("2"),
                "totalViews", new BigDecimal("1580")
        ));
        when(blogCommentMapper.selectCommentStats()).thenReturn(Map.of(
                "totalComments", 25L,
                "pendingComments", new BigDecimal("4")
        ));
        when(blogTagMapper.selectCount(null)).thenReturn(8L);
        when(blogCategoryMapper.selectCount(null)).thenReturn(3L);

        DashboardServiceImpl service = new DashboardServiceImpl(
                blogArticleMapper, blogTagMapper, blogCommentMapper, blogCategoryMapper
        );
        DashboardStatsVO stats = service.getStats();

        assertEquals(12L, stats.getTotalArticles());
        assertEquals(10L, stats.getPublishedArticles());
        assertEquals(2L, stats.getHiddenArticles());
        assertEquals(1580L, stats.getTotalViews());
        assertEquals(25L, stats.getTotalComments());
        assertEquals(4L, stats.getPendingComments());
        assertEquals(8L, stats.getTotalTags());
        assertEquals(3L, stats.getTotalCategories());
    }
}
