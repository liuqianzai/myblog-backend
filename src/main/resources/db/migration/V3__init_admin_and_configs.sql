-- 初始化基础数据脚本
-- 
-- 1) 初始化默认管理员账号（若不存在）：
--    默认用户名：admin
--    初始密码：admin123
--    密码哈希采用 BCrypt (strength=10)
--
-- 2) 初始化基础公开配置项（若不存在）

INSERT INTO `blog_user` (`username`, `password`, `nickname`, `role`, `status`)
SELECT 'admin', '$2a$10$HbTLJbjs/bgV.L6bL25JLuTuE7XJ5NV9L0s1VwJhPViGl4ZRcHb.6', '管理员', 'admin', 1
WHERE NOT EXISTS (
    SELECT 1 FROM `blog_user` WHERE `username` = 'admin'
);

INSERT INTO `blog_config` (`config_key`, `config_value`, `remark`)
SELECT 'site_title', '我的个人博客', '站点主标题'
WHERE NOT EXISTS (
    SELECT 1 FROM `blog_config` WHERE `config_key` = 'site_title'
);

INSERT INTO `blog_config` (`config_key`, `config_value`, `remark`)
SELECT 'site_description', '基于 Spring Boot + Vue 开发的个人技术博客', '站点描述'
WHERE NOT EXISTS (
    SELECT 1 FROM `blog_config` WHERE `config_key` = 'site_description'
);
