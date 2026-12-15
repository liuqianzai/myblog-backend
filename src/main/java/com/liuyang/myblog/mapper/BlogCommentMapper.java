package com.liuyang.myblog.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.liuyang.myblog.domain.po.BlogComment;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.Map;

@Mapper
public interface BlogCommentMapper extends BaseMapper<BlogComment> {
    @Select("""
            SELECT COUNT(*) AS totalComments,
                   COALESCE(SUM(CASE WHEN approved = 0 THEN 1 ELSE 0 END), 0) AS pendingComments
            FROM blog_comment
            """)
    Map<String, Object> selectCommentStats();
}
