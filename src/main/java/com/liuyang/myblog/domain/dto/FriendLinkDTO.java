package com.liuyang.myblog.domain.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class FriendLinkDTO {
    @NotBlank(message = "友链名称不能为空")
    @Size(max = 100, message = "友链名称长度不能超过 100 个字符")
    private String name;

    @NotBlank(message = "友链地址不能为空")
    @Size(max = 255, message = "友链地址长度不能超过 255 个字符")
    @Pattern(regexp = "^https?://.*$", message = "友链地址必须以 http:// 或 https:// 开头")
    private String url;

    @Size(max = 255, message = "头像地址长度不能超过 255 个字符")
    @Pattern(regexp = "^$|^(https?://|/).*$", message = "头像地址必须为 http(s) 链接或站内相对路径")
    private String avatar;

    @Size(max = 255, message = "友链描述长度不能超过 255 个字符")
    private String description;

    private Integer sort;
    private Boolean status;
}
