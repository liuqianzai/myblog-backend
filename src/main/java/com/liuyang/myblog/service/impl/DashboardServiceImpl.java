package com.liuyang.myblog.service.impl;

import com.liuyang.myblog.domain.vo.DashboardStatsVO;
import com.liuyang.myblog.mapper.BlogArticleMapper;
import com.liuyang.myblog.mapper.BlogCategoryMapper;
import com.liuyang.myblog.mapper.BlogCommentMapper;
import com.liuyang.myblog.mapper.BlogTagMapper;
import com.liuyang.myblog.service.DashboardService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

@Service
/**
 * 仪表盘数据统计业务逻辑接口实现类
 */
public class DashboardServiceImpl implements DashboardService {
    private final BlogArticleMapper blogArticleMapper;
    private final BlogTagMapper blogTagMapper;
    private final BlogCommentMapper blogCommentMapper;
    private final BlogCategoryMapper blogCategoryMapper;

    public DashboardServiceImpl(BlogArticleMapper blogArticleMapper,
                                BlogTagMapper blogTagMapper,
                                BlogCommentMapper blogCommentMapper,
                                BlogCategoryMapper blogCategoryMapper) {
        this.blogArticleMapper = blogArticleMapper;
        this.blogTagMapper = blogTagMapper;
        this.blogCommentMapper = blogCommentMapper;
        this.blogCategoryMapper = blogCategoryMapper;
    }

    /**
     * 获取统计数据（按表条件聚合，将原 8 条 SQL 合并为 4 条并在只读事务中保证快照一致）
     */
    @Override
    @Transactional(readOnly = true)
    public DashboardStatsVO getStats() {
        Map<String, Object> articleStats = blogArticleMapper.selectArticleStats();
        Map<String, Object> commentStats = blogCommentMapper.selectCommentStats();

        long totalArticles = extractLong(articleStats, "totalArticles");
        long publishedArticles = extractLong(articleStats, "publishedArticles");
        long hiddenArticles = extractLong(articleStats, "hiddenArticles");
        long totalViews = extractLong(articleStats, "totalViews");

        long totalComments = extractLong(commentStats, "totalComments");
        long pendingComments = extractLong(commentStats, "pendingComments");

        long totalTags = blogTagMapper.selectCount(null);
        long totalCategories = blogCategoryMapper.selectCount(null);

        return new DashboardStatsVO(
                totalArticles,
                publishedArticles,
                hiddenArticles,
                totalTags,
                totalCategories,
                totalComments,
                pendingComments,
                totalViews
        );
    }

    private long extractLong(Map<String, Object> row, String key) {
        if (row == null) {
            return 0L;
        }
        Object value = row.get(key);
        if (value == null) {
            // 兼容不同数据库驱动返回小写列名的情况
            for (Map.Entry<String, Object> entry : row.entrySet()) {
                if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(key)) {
                    value = entry.getValue();
                    break;
                }
            }
        }
        if (value == null) {
            return 0L;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        return Long.parseLong(value.toString());
    }
}
