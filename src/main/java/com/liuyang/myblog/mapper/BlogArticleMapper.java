package com.liuyang.myblog.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.liuyang.myblog.domain.po.BlogArticle;
import com.liuyang.myblog.domain.vo.ArchiveVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

@Mapper
public interface BlogArticleMapper extends BaseMapper<BlogArticle> {
    @Select("""
            SELECT DATE_FORMAT(create_time, '%Y-%m') AS month, COUNT(*) AS count
            FROM blog_article
            WHERE status = 1 AND deleted = 0
            GROUP BY DATE_FORMAT(create_time, '%Y-%m')
            ORDER BY month DESC
            """)
    List<ArchiveVO> selectArchives();

    @Select("""
            SELECT COUNT(*) AS totalArticles,
                   COALESCE(SUM(CASE WHEN status = 1 THEN 1 ELSE 0 END), 0) AS publishedArticles,
                   COALESCE(SUM(CASE WHEN status = 0 THEN 1 ELSE 0 END), 0) AS hiddenArticles,
                   COALESCE(SUM(COALESCE(view_count, 0)), 0) AS totalViews
            FROM blog_article
            WHERE deleted = 0
            """)
    Map<String, Object> selectArticleStats();
}
