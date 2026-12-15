package com.liuyang.myblog.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.liuyang.myblog.domain.po.BlogArticleTag;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface BlogArticleTagMapper extends BaseMapper<BlogArticleTag> {

    /**
     * 查询同时包含所有指定标签的文章 ID（交集筛选，依赖 uk_article_tag 唯一约束保证无重复行）
     */
    @Select("""
            <script>
            SELECT article_id
            FROM blog_article_tag
            WHERE tag_id IN
            <foreach collection="tagIds" item="tagId" open="(" separator="," close=")">
                #{tagId}
            </foreach>
            GROUP BY article_id
            HAVING COUNT(*) = #{tagCount}
            </script>
            """)
    List<Long> selectArticleIdsByAllTags(@Param("tagIds") List<Long> tagIds, @Param("tagCount") int tagCount);
}
