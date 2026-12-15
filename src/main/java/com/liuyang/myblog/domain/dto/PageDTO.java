package com.liuyang.myblog.domain.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class PageDTO {
    @NotBlank(message = "页面标题不能为空")
    @Size(max = 255, message = "页面标题长度不能超过 255 个字符")
    private String title;

    @NotBlank(message = "页面标识 slug 不能为空")
    @Size(max = 100, message = "页面标识长度不能超过 100 个字符")
    @Pattern(regexp = "^[a-zA-Z0-9_-]+$", message = "页面标识仅支持字母、数字、连字符和下划线")
    private String slug;

    @NotBlank(message = "页面内容不能为空")
    private String content;

    private Boolean status;
}
