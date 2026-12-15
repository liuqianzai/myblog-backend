package com.liuyang.myblog.domain.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class ArticleTagDTO {
    @NotNull(message = "文章 ID 不能为空")
    private Long articleId;

    @NotNull(message = "标签 ID 不能为空")
    private Long tagId;
}
