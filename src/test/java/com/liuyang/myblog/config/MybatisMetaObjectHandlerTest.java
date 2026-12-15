package com.liuyang.myblog.config;

import com.liuyang.myblog.domain.po.BlogArticle;
import org.apache.ibatis.reflection.MetaObject;
import org.apache.ibatis.reflection.SystemMetaObject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class MybatisMetaObjectHandlerTest {

    private final MybatisMetaObjectHandler handler = new MybatisMetaObjectHandler();

    @Test
    @DisplayName("更新已有 updateTime 的实体时，updateFill 应将其刷新为当前时间")
    void testUpdateFillOverwritesStaleUpdateTime() {
        LocalDateTime oldTime = LocalDateTime.of(2025, 1, 1, 0, 0);
        BlogArticle article = new BlogArticle();
        article.setUpdateTime(oldTime);

        MetaObject metaObject = SystemMetaObject.forObject(article);
        handler.updateFill(metaObject);

        assertNotNull(article.getUpdateTime());
        assertTrue(article.getUpdateTime().isAfter(oldTime));
    }
}
