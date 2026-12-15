package com.liuyang.myblog.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.liuyang.myblog.domain.po.BlogTag;
import com.liuyang.myblog.domain.vo.CategoryTagVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface BlogTagMapper extends BaseMapper<BlogTag> {

    @Select("""
            SELECT t.id, t.name, t.color, COUNT(*) AS articleCount
            FROM blog_article a
            INNER JOIN blog_article_tag bat ON a.id = bat.article_id
            INNER JOIN blog_tag t ON bat.tag_id = t.id
            WHERE a.category_id = #{categoryId}
              AND a.status = 1
              AND a.deleted = 0
            GROUP BY t.id, t.name, t.color
            ORDER BY articleCount DESC, t.id ASC
            """)
    List<CategoryTagVO> selectTagsByCategoryId(@Param("categoryId") Long categoryId);
}
