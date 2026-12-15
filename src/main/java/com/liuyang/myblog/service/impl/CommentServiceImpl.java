package com.liuyang.myblog.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.liuyang.myblog.common.BusinessException;
import com.liuyang.myblog.common.PageResult;
import com.liuyang.myblog.domain.dto.CommentDTO;
import com.liuyang.myblog.domain.dto.CommentReviewDTO;
import com.liuyang.myblog.domain.po.BlogArticle;
import com.liuyang.myblog.domain.po.BlogComment;
import com.liuyang.myblog.domain.vo.CommentVO;
import com.liuyang.myblog.mapper.BlogArticleMapper;
import com.liuyang.myblog.mapper.BlogCommentMapper;
import com.liuyang.myblog.service.CommentService;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;

@Service
/**
 * 评论业务逻辑接口实现类
 */
public class CommentServiceImpl implements CommentService {
    private final BlogCommentMapper blogCommentMapper;
    private final BlogArticleMapper blogArticleMapper;

    public CommentServiceImpl(BlogCommentMapper blogCommentMapper, BlogArticleMapper blogArticleMapper) {
        this.blogCommentMapper = blogCommentMapper;
        this.blogArticleMapper = blogArticleMapper;
    }
    /**
     * 分页查询Public评论
     */

    @Override
    public PageResult<CommentVO> pagePublicComments(Long articleId, Long page, Long size) {
        if (articleId == null) {
            throw BusinessException.badRequest("article id is required");
        }
        long pageNo = page == null || page < 1 ? 1 : page;
        long pageSize = size == null || size < 1 ? 10 : Math.min(size, 100);
        // 仅允许查询已发布且未删除文章的公开评论，防止草稿或已删文章的评论泄露
        Long visibleArticleCount = blogArticleMapper.selectCount(new LambdaQueryWrapper<BlogArticle>()
                .eq(BlogArticle::getId, articleId)
                .eq(BlogArticle::getStatus, Boolean.TRUE));
        if (visibleArticleCount == null || visibleArticleCount == 0) {
            return new PageResult<>(0L, pageNo, pageSize, List.of());
        }
        PageResult<BlogComment> source = pageComments(articleId, Boolean.TRUE, pageNo, pageSize);
        // 转成 VO 输出：实体里的 email 属于评论者个人信息，不能随公开列表返回
        List<CommentVO> records = source.getRecords().stream().map(comment -> {
            CommentVO vo = new CommentVO();
            vo.setId(comment.getId());
            vo.setArticleId(comment.getArticleId());
            vo.setNickname(comment.getNickname());
            vo.setContent(comment.getContent());
            vo.setCreateTime(comment.getCreateTime());
            return vo;
        }).toList();
        return new PageResult<>(source.getTotal(), source.getPage(), source.getSize(), records);
    }
    /**
     * 分页查询Admin评论
     */

    @Override
    public PageResult<BlogComment> pageAdminComments(Long articleId, Boolean approved, Long page, Long size) {
        return pageComments(articleId, approved, page, size);
    }
    /**
     * 创建评论
     */

    @Override
    public Long createComment(CommentDTO commentDTO) {
        if (commentDTO == null || commentDTO.getArticleId() == null
                || !StringUtils.hasText(commentDTO.getNickname())
                || !StringUtils.hasText(commentDTO.getContent())) {
            throw BusinessException.badRequest("article id, nickname and content are required");
        }
        Long articleCount = blogArticleMapper.selectCount(new LambdaQueryWrapper<BlogArticle>()
                .eq(BlogArticle::getId, commentDTO.getArticleId())
                .eq(BlogArticle::getStatus, Boolean.TRUE));
        if (articleCount == null || articleCount == 0) {
            throw BusinessException.notFound("article not found");
        }

        BlogComment comment = new BlogComment();
        comment.setArticleId(commentDTO.getArticleId());
        comment.setNickname(commentDTO.getNickname());
        comment.setEmail(commentDTO.getEmail());
        comment.setContent(commentDTO.getContent());
        comment.setApproved(Boolean.FALSE);
        blogCommentMapper.insert(comment);
        return comment.getId();
    }
    /**
     * review评论
     */

    @Override
    public void reviewComment(Long id, CommentReviewDTO reviewDTO) {
        if (reviewDTO == null || reviewDTO.getApproved() == null) {
            throw BusinessException.badRequest("approved is required");
        }
        BlogComment comment = blogCommentMapper.selectById(id);
        if (comment == null) {
            throw BusinessException.notFound("comment not found");
        }
        comment.setApproved(reviewDTO.getApproved());
        blogCommentMapper.updateById(comment);
    }
    /**
     * 删除评论
     */

    @Override
    public void deleteComment(Long id) {
        if (blogCommentMapper.deleteById(id) == 0) {
            throw BusinessException.notFound("comment not found");
        }
    }    /**
     * 分页查询评论
     */


    private PageResult<BlogComment> pageComments(Long articleId, Boolean approved, Long page, Long size) {
        long pageNo = page == null || page < 1 ? 1 : page;
        long pageSize = size == null || size < 1 ? 10 : Math.min(size, 100);
        LambdaQueryWrapper<BlogComment> wrapper = new LambdaQueryWrapper<BlogComment>()
                .orderByDesc(BlogComment::getCreateTime);
        if (articleId != null) {
            wrapper.eq(BlogComment::getArticleId, articleId);
        }
        if (approved != null) {
            wrapper.eq(BlogComment::getApproved, approved);
        }
        Page<BlogComment> result = blogCommentMapper.selectPage(new Page<>(pageNo, pageSize), wrapper);
        return new PageResult<>(result.getTotal(), result.getCurrent(), result.getSize(), result.getRecords());
    }
}
