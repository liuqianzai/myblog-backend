package com.liuyang.myblog.domain.vo;

import lombok.Data;

/**
 * 分类下关联标签统计视图对象
 *
 * blog_tag：id、name、color
 * 计算/逻辑/其他：articleCount
 */
@Data
public class CategoryTagVO {
    // ---- blog_tag ----
    private Long id;
    private String name;
    private String color;

    // ---- 计算/逻辑/其他 ----
    private Long articleCount;
}
