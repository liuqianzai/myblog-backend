package com.liuyang.myblog.domain.vo;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 公开站点配置视图对象
 *
 * 数据来源单表：blog_config（仅暴露公开白名单内的配置键值）
 */
@Data
@TableName("blog_config")
public class PublicConfigVO {
    private String configKey;
    private String configValue;
}
