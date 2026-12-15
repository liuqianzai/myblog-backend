package com.liuyang.myblog.config;

import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import org.apache.ibatis.reflection.MetaObject;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Component
public class MybatisMetaObjectHandler implements MetaObjectHandler {

    @Override
    public void insertFill(MetaObject metaObject) {
        LocalDateTime now = LocalDateTime.now();
        strictInsertFill(metaObject, "createTime", LocalDateTime.class, now);
        strictInsertFill(metaObject, "updateTime", LocalDateTime.class, now);
    }

    @Override
    public void updateFill(MetaObject metaObject) {
        // 业务更新多为 selectById 后再 updateById，原对象 updateTime 非空；
        // strictUpdateFill 仅在字段为 null 时生效，会导致 update_time 永远停留在旧值，
        // 故这里显式覆盖为当前时间。
        setFieldValByName("updateTime", LocalDateTime.now(), metaObject);
    }
}
