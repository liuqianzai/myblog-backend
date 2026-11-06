package com.liuyang.myblog.domain.vo;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 公开评论视图对象
 *
 * 数据来源单表：blog_comment（去除了 email 隐私字段）
 */
@Data
@TableName("blog_comment")
public class CommentVO {
    private Long id;
    private Long articleId;
    private String nickname;
    private String content;
    private LocalDateTime createTime;
}
