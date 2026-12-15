-- V4: 为用户表增加令牌版本号以支持登出/改密后 JWT 主动失效，并补齐高频查询组合索引

ALTER TABLE `blog_user`
    ADD COLUMN `token_version` INT NOT NULL DEFAULT 0 COMMENT '令牌版本号（登出或改密时递增，使历史JWT立即失效）';

-- 文章列表高频查询：WHERE deleted = 0 AND status = 1 ORDER BY is_top DESC, create_time DESC
CREATE INDEX idx_article_del_status_top_time ON blog_article (deleted, status, is_top, create_time);

-- 公开评论分页：WHERE article_id = ? AND approved = 1 ORDER BY create_time DESC
CREATE INDEX idx_comment_article_approved_time ON blog_comment (article_id, approved, create_time);

-- 后台评论审核分页：WHERE approved = ? ORDER BY create_time DESC
CREATE INDEX idx_comment_approved_time ON blog_comment (approved, create_time);

-- 孤儿文件定时清理：WHERE create_time < ?
CREATE INDEX idx_file_create_time ON blog_file (create_time);

-- 友链公开展示：WHERE status = 1 ORDER BY sort ASC, id ASC
CREATE INDEX idx_friend_link_status_sort ON blog_friend_link (status, sort, id);

-- 独立页面公开查询：WHERE status = 1
CREATE INDEX idx_page_status ON blog_page (status);
