package com.liuyang.myblog.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.liuyang.myblog.common.BusinessException;
import com.liuyang.myblog.domain.dto.ArticleTagDTO;
import com.liuyang.myblog.domain.po.BlogArticle;
import com.liuyang.myblog.domain.po.BlogArticleTag;
import com.liuyang.myblog.domain.po.BlogTag;
import com.liuyang.myblog.mapper.BlogArticleMapper;
import com.liuyang.myblog.mapper.BlogArticleTagMapper;
import com.liuyang.myblog.mapper.BlogTagMapper;
import com.liuyang.myblog.service.ArticleTagService;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
/**
 * 文章标签关联业务逻辑接口实现类
 */
public class ArticleTagServiceImpl implements ArticleTagService {
    private final BlogArticleTagMapper blogArticleTagMapper;
    private final BlogArticleMapper blogArticleMapper;
    private final BlogTagMapper blogTagMapper;

    public ArticleTagServiceImpl(BlogArticleTagMapper blogArticleTagMapper,
                                 BlogArticleMapper blogArticleMapper,
                                 BlogTagMapper blogTagMapper) {
        this.blogArticleTagMapper = blogArticleTagMapper;
        this.blogArticleMapper = blogArticleMapper;
        this.blogTagMapper = blogTagMapper;
    }
    /**
     * 列表查询By文章Id
     */

    @Override
    public List<BlogArticleTag> listByArticleId(Long articleId) {
        if (articleId == null) {
            throw BusinessException.badRequest("article id is required");
        }
        return blogArticleTagMapper.selectList(new LambdaQueryWrapper<BlogArticleTag>()
                .eq(BlogArticleTag::getArticleId, articleId));
    }
    /**
     * 创建Relation
     */

    @Override
    public Long createRelation(ArticleTagDTO articleTagDTO) {
        if (articleTagDTO == null || articleTagDTO.getArticleId() == null || articleTagDTO.getTagId() == null) {
            throw BusinessException.badRequest("article id and tag id are required");
        }
        Long articleCount = blogArticleMapper.selectCount(new LambdaQueryWrapper<BlogArticle>()
                .eq(BlogArticle::getId, articleTagDTO.getArticleId()));
        if (articleCount == null || articleCount == 0) {
            throw BusinessException.notFound("article not found");
        }
        Long tagCount = blogTagMapper.selectCount(new LambdaQueryWrapper<BlogTag>()
                .eq(BlogTag::getId, articleTagDTO.getTagId()));
        if (tagCount == null || tagCount == 0) {
            throw BusinessException.notFound("tag not found");
        }
        BlogArticleTag relation = new BlogArticleTag();
        relation.setArticleId(articleTagDTO.getArticleId());
        relation.setTagId(articleTagDTO.getTagId());
        blogArticleTagMapper.insert(relation);
        return relation.getId();
    }
    /**
     * 删除Relation
     */

    @Override
    public void deleteRelation(Long id) {
        if (blogArticleTagMapper.deleteById(id) == 0) {
            throw BusinessException.notFound("article tag relation not found");
        }
    }
}
