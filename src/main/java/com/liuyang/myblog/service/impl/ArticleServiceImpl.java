package com.liuyang.myblog.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.liuyang.myblog.common.BusinessException;
import com.liuyang.myblog.common.PageResult;
import com.liuyang.myblog.domain.dto.ArticleDTO;
import com.liuyang.myblog.domain.po.BlogArticle;
import com.liuyang.myblog.domain.po.BlogArticleTag;
import com.liuyang.myblog.domain.po.BlogCategory;
import com.liuyang.myblog.domain.po.BlogComment;
import com.liuyang.myblog.domain.po.BlogTag;
import com.liuyang.myblog.domain.vo.ArchiveVO;
import com.liuyang.myblog.domain.vo.ArticleImportItemVO;
import com.liuyang.myblog.domain.vo.ArticleImportVO;
import com.liuyang.myblog.domain.vo.ArticleVO;
import com.liuyang.myblog.mapper.BlogArticleMapper;
import com.liuyang.myblog.mapper.BlogArticleTagMapper;
import com.liuyang.myblog.mapper.BlogCategoryMapper;
import com.liuyang.myblog.mapper.BlogCommentMapper;
import com.liuyang.myblog.mapper.BlogTagMapper;
import com.liuyang.myblog.service.ArticleService;
import com.liuyang.myblog.util.MarkdownParser;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Service
/**
 * 文章业务逻辑接口实现类
 */
public class ArticleServiceImpl implements ArticleService {
    private static final int MAX_IMPORT_FILES = 50;

    private final BlogArticleMapper blogArticleMapper;
    private final BlogArticleTagMapper blogArticleTagMapper;
    private final BlogTagMapper blogTagMapper;
    private final BlogCategoryMapper blogCategoryMapper;
    private final BlogCommentMapper blogCommentMapper;
    private final TransactionTemplate transactionTemplate;

    public ArticleServiceImpl(BlogArticleMapper blogArticleMapper,
                              BlogArticleTagMapper blogArticleTagMapper,
                              BlogTagMapper blogTagMapper,
                              BlogCategoryMapper blogCategoryMapper,
                              BlogCommentMapper blogCommentMapper,
                              TransactionTemplate transactionTemplate) {
        this.blogArticleMapper = blogArticleMapper;
        this.blogArticleTagMapper = blogArticleTagMapper;
        this.blogTagMapper = blogTagMapper;
        this.blogCategoryMapper = blogCategoryMapper;
        this.blogCommentMapper = blogCommentMapper;
        this.transactionTemplate = transactionTemplate;
    }
    /**
     * 分页查询文章
     */

    @Override
    public PageResult<ArticleVO> pageArticles(Long page, Long size, String keyword, Boolean status,
                                               Long categoryId, List<Long> tagIds, boolean includeContent) {
        long pageNo = page == null || page < 1 ? 1 : page;
        long pageSize = size == null || size < 1 ? 10 : Math.min(size, 100);
        LambdaQueryWrapper<BlogArticle> wrapper = new LambdaQueryWrapper<BlogArticle>()
                .orderByDesc(BlogArticle::getIsTop)
                .orderByDesc(BlogArticle::getCreateTime);
        if (StringUtils.hasText(keyword)) {
            wrapper.and(item -> item.like(BlogArticle::getTitle, keyword)
                    .or()
                    .like(BlogArticle::getSummary, keyword));
        }
        if (status != null) {
            wrapper.eq(BlogArticle::getStatus, status);
        }
        if (categoryId != null) {
            wrapper.eq(BlogArticle::getCategoryId, categoryId);
        }
        List<Long> distinctTagIds = tagIds == null ? Collections.emptyList() : tagIds.stream()
                .filter(java.util.Objects::nonNull)
                .distinct()
                .toList();
        if (!distinctTagIds.isEmpty()) {
            List<Long> articleIds;
            if (distinctTagIds.size() == 1) {
                articleIds = blogArticleTagMapper.selectList(new LambdaQueryWrapper<BlogArticleTag>()
                                .eq(BlogArticleTag::getTagId, distinctTagIds.get(0)))
                        .stream()
                        .map(BlogArticleTag::getArticleId)
                        .distinct()
                        .toList();
            } else {
                articleIds = blogArticleTagMapper.selectArticleIdsByAllTags(distinctTagIds, distinctTagIds.size());
            }
            if (articleIds == null || articleIds.isEmpty()) {
                return new PageResult<>(0L, pageNo, pageSize, Collections.emptyList());
            }
            wrapper.in(BlogArticle::getId, articleIds);
        }
        if (!includeContent) {
            // 连数据库都不去取正文：content 是 longtext，20 篇文章正文可能有上百 KB，
            // 列表页只需要摘要，没必要把它们从 MySQL 一路拖到 JVM 再丢掉。
            wrapper.select(BlogArticle.class, field -> !"content".equals(field.getColumn()));
        }

        Page<BlogArticle> result = blogArticleMapper.selectPage(new Page<>(pageNo, pageSize), wrapper);
        List<ArticleVO> records = fillTags(result.getRecords(), includeContent);
        return new PageResult<>(result.getTotal(), result.getCurrent(), result.getSize(), records);
    }
    /**
     * 获取文章
     */

    @Override
    public ArticleVO getArticle(Long id, boolean increaseViewCount, Boolean status) {
        BlogArticle article = blogArticleMapper.selectById(id);
        if (article == null) {
            throw BusinessException.notFound("article not found");
        }
        if (status != null && !status.equals(article.getStatus())) {
            throw BusinessException.notFound("article not found");
        }
        if (increaseViewCount) {
            // 原子自增：把 "读出来 + 1 再写回去" 交给数据库一条 UPDATE 完成。
            // 原来的 read-modify-write 在并发访问下会互相覆盖，阅读量总是偏小。
            blogArticleMapper.update(null, new LambdaUpdateWrapper<BlogArticle>()
                    .eq(BlogArticle::getId, id)
                    .setSql("view_count = COALESCE(view_count, 0) + 1"));
            article.setViewCount(article.getViewCount() == null ? 1 : article.getViewCount() + 1);
        }
        ArticleVO articleVO = toVO(article);
        articleVO.setTags(getTags(id));
        return articleVO;
    }
    /**
     * 创建文章
     */

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createArticle(ArticleDTO articleDTO) {
        validateArticle(articleDTO);
        BlogArticle article = new BlogArticle();
        copy(articleDTO, article, true);
        if (article.getViewCount() == null) {
            article.setViewCount(0);
        }
        blogArticleMapper.insert(article);
        saveArticleTags(article.getId(), articleDTO.getTagIds());
        return article.getId();
    }
    /**
     * 更新文章
     */

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateArticle(Long id, ArticleDTO articleDTO) {
        validateArticle(articleDTO);
        BlogArticle article = blogArticleMapper.selectById(id);
        if (article == null) {
            throw BusinessException.notFound("article not found");
        }
        copy(articleDTO, article, false);
        // 编辑文章不覆盖 view_count，避免把并发阅读产生的原子自增冲掉
        article.setViewCount(null);
        blogArticleMapper.updateById(article);
        saveArticleTags(id, articleDTO.getTagIds());
    }
    /**
     * 删除文章
     */

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteArticle(Long id) {
        if (blogArticleMapper.deleteById(id) == 0) {
            throw BusinessException.notFound("article not found");
        }
        blogArticleTagMapper.delete(new LambdaQueryWrapper<BlogArticleTag>().eq(BlogArticleTag::getArticleId, id));
        // 同步清理关联评论，避免仪表盘与评论列表出现已删文章的孤儿评论统计
        blogCommentMapper.delete(new LambdaQueryWrapper<BlogComment>().eq(BlogComment::getArticleId, id));
    }    /**
     * validate文章
     */


    private void validateArticle(ArticleDTO articleDTO) {
        if (articleDTO == null || !StringUtils.hasText(articleDTO.getTitle()) || !StringUtils.hasText(articleDTO.getContent())) {
            throw BusinessException.badRequest("title and content are required");
        }
    }    /**
     * copy
     */


    private void copy(ArticleDTO source, BlogArticle target, boolean isCreate) {
        if (source.getCategoryId() != null && blogCategoryMapper.selectById(source.getCategoryId()) == null) {
            throw BusinessException.badRequest("category does not exist");
        }
        target.setTitle(source.getTitle());
        target.setSummary(source.getSummary());
        target.setContent(source.getContent());
        target.setCover(source.getCover());
        target.setCategoryId(source.getCategoryId());
        if (source.getIsTop() != null) {
            target.setIsTop(source.getIsTop());
        } else if (isCreate) {
            target.setIsTop(Boolean.FALSE);
        }
        if (source.getStatus() != null) {
            target.setStatus(source.getStatus());
        } else if (isCreate) {
            target.setStatus(Boolean.TRUE);
        }
    }    /**
     * 创建文章标签
     */


    private void saveArticleTags(Long articleId, List<Long> tagIds) {
        blogArticleTagMapper.delete(new LambdaQueryWrapper<BlogArticleTag>().eq(BlogArticleTag::getArticleId, articleId));
        if (tagIds == null || tagIds.isEmpty()) {
            return;
        }
        List<Long> distinctTagIds = tagIds.stream().distinct().toList();
        if (blogTagMapper.selectBatchIds(distinctTagIds).size() != distinctTagIds.size()) {
            throw BusinessException.badRequest("some tags do not exist");
        }
        for (Long tagId : distinctTagIds) {
            BlogArticleTag relation = new BlogArticleTag();
            relation.setArticleId(articleId);
            relation.setTagId(tagId);
            blogArticleTagMapper.insert(relation);
        }
    }    /**
     * fill标签
     */


    private List<ArticleVO> fillTags(List<BlogArticle> articles, boolean includeContent) {
        if (articles == null || articles.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> articleIds = articles.stream().map(BlogArticle::getId).toList();
        List<BlogArticleTag> relations = blogArticleTagMapper.selectList(new LambdaQueryWrapper<BlogArticleTag>()
                .in(BlogArticleTag::getArticleId, articleIds));
        Map<Long, List<BlogArticleTag>> relationMap = relations.stream()
                .collect(Collectors.groupingBy(BlogArticleTag::getArticleId));
        List<Long> tagIds = relations.stream().map(BlogArticleTag::getTagId).distinct().toList();
        Map<Long, BlogTag> tagMap = tagIds.isEmpty()
                ? Collections.emptyMap()
                : blogTagMapper.selectBatchIds(tagIds).stream().collect(Collectors.toMap(BlogTag::getId, tag -> tag));

        // 分类同样一次性批量取出：原来在 toVO 里逐篇 selectById，
        // 一页 10 篇就是 11 次查询（1 次分页 + 10 次分类），典型的 N+1。
        List<Long> categoryIds = articles.stream()
                .map(BlogArticle::getCategoryId)
                .filter(java.util.Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, BlogCategory> categoryMap = categoryIds.isEmpty()
                ? Collections.emptyMap()
                : blogCategoryMapper.selectBatchIds(categoryIds).stream()
                .collect(Collectors.toMap(BlogCategory::getId, category -> category));

        return articles.stream().map(article -> {
            ArticleVO articleVO = toVO(article, categoryMap, includeContent);
            List<BlogTag> tags = relationMap.getOrDefault(article.getId(), Collections.emptyList()).stream()
                    .map(relation -> tagMap.get(relation.getTagId()))
                    .filter(tag -> tag != null)
                    .toList();
            articleVO.setTags(tags);
            return articleVO;
        }).toList();
    }    /**
     * 获取标签
     */


    private List<BlogTag> getTags(Long articleId) {
        List<BlogArticleTag> relations = blogArticleTagMapper.selectList(new LambdaQueryWrapper<BlogArticleTag>()
                .eq(BlogArticleTag::getArticleId, articleId));
        List<Long> tagIds = relations.stream().map(BlogArticleTag::getTagId).distinct().toList();
        if (tagIds.isEmpty()) {
            return Collections.emptyList();
        }
        return blogTagMapper.selectBatchIds(tagIds);
    }
    /**
     * 列表查询归档
     */

    @Override
    public List<ArchiveVO> listArchives() {
        return blogArticleMapper.selectArchives();
    }    /**
     * toVO
     */


    private ArticleVO toVO(BlogArticle article) {
        return toVO(article, null, true);
    }

    /**
     * 组装文章视图对象。
     *
     * @param categoryMap    预加载的分类表；传入时不再逐条查库（供列表批量装配使用），
     *                       传 null 则按需查询单条分类
     * @param includeContent 是否下发正文。列表页只需要摘要，正文是 longtext，
     *                       一页 10 篇就可能几百 KB，不该跟着列表一起传
     */
    private ArticleVO toVO(BlogArticle article, Map<Long, BlogCategory> categoryMap, boolean includeContent) {
        ArticleVO articleVO = new ArticleVO();
        articleVO.setId(article.getId());
        articleVO.setTitle(article.getTitle());
        articleVO.setSummary(article.getSummary());
        articleVO.setContent(includeContent ? article.getContent() : null);
        articleVO.setCover(article.getCover());
        articleVO.setCategoryId(article.getCategoryId());
        articleVO.setViewCount(article.getViewCount());
        articleVO.setIsTop(article.getIsTop());
        articleVO.setStatus(article.getStatus());
        articleVO.setCreateTime(article.getCreateTime());
        articleVO.setUpdateTime(article.getUpdateTime());
        if (article.getCategoryId() != null) {
            BlogCategory category = categoryMap != null
                    ? categoryMap.get(article.getCategoryId())
                    : blogCategoryMapper.selectById(article.getCategoryId());
            articleVO.setCategory(category);
        }
        return articleVO;
    }

    /**
     * 批量导入 Markdown 文章
     */
    @Override
    public ArticleImportVO importArticles(List<MultipartFile> files, Long defaultCategoryId) {
        if (files == null || files.isEmpty()) {
            throw BusinessException.badRequest("请选择需要上传的 Markdown 文件");
        }
        if (files.size() > MAX_IMPORT_FILES) {
            throw BusinessException.badRequest("单次最多批量导入 " + MAX_IMPORT_FILES + " 篇 Markdown 文档");
        }

        if (defaultCategoryId != null && blogCategoryMapper.selectById(defaultCategoryId) == null) {
            throw BusinessException.badRequest("默认分类不存在");
        }

        // 遵循性能优先原则：一次性查询现有分类与标签，在内存中完成映射匹配，避免循环逐条查询
        List<BlogCategory> allCategories = blogCategoryMapper.selectList(null);
        Map<String, Long> categoryMap = new HashMap<>(allCategories.stream()
                .filter(c -> StringUtils.hasText(c.getName()))
                .collect(Collectors.toMap(c -> c.getName().trim().toLowerCase(), BlogCategory::getId, (k1, k2) -> k1)));

        List<BlogTag> allTags = blogTagMapper.selectList(null);
        Map<String, Long> tagMap = new HashMap<>(allTags.stream()
                .filter(t -> StringUtils.hasText(t.getName()))
                .collect(Collectors.toMap(t -> t.getName().trim().toLowerCase(), BlogTag::getId, (k1, k2) -> k1)));

        List<ArticleImportItemVO> records = new ArrayList<>();
        int successCount = 0;
        int failCount = 0;

        for (MultipartFile file : files) {
            String originalFilename = file.getOriginalFilename();
            if (originalFilename == null || !originalFilename.toLowerCase().endsWith(".md")) {
                records.add(new ArticleImportItemVO(originalFilename, null, null, false, "文件格式不支持，仅支持 .md 文档"));
                failCount++;
                continue;
            }

            if (file.isEmpty()) {
                records.add(new ArticleImportItemVO(originalFilename, null, null, false, "文件内容为空"));
                failCount++;
                continue;
            }

            try {
                String rawText = new String(file.getBytes(), StandardCharsets.UTF_8);
                MarkdownParser.ParsedArticle parsed = MarkdownParser.parse(rawText, originalFilename);
                if (!StringUtils.hasText(parsed.getTitle()) || !StringUtils.hasText(parsed.getContent())) {
                    records.add(new ArticleImportItemVO(originalFilename, null, null, false, "文章标题或正文为空"));
                    failCount++;
                    continue;
                }

                // 每篇文章使用独立事务：单篇入库失败时自动回滚，不残留脏分类/脏标签，且不影响其他文件继续导入
                Map<String, Long> pendingNewCategories = new HashMap<>();
                Map<String, Long> pendingNewTags = new HashMap<>();

                BlogArticle imported = transactionTemplate.execute(status -> {
                    Long categoryId = defaultCategoryId;
                    if (StringUtils.hasText(parsed.getCategory())) {
                        String trimmedCat = truncate(parsed.getCategory().trim(), 50);
                        String catKey = trimmedCat.toLowerCase();
                        Long matchedCatId = categoryMap.get(catKey);
                        if (matchedCatId != null) {
                            categoryId = matchedCatId;
                        } else {
                            BlogCategory newCategory = new BlogCategory();
                            newCategory.setName(trimmedCat);
                            newCategory.setSlug(truncate(trimmedCat.toLowerCase().replace(" ", "-"), 80));
                            newCategory.setSort(0);
                            blogCategoryMapper.insert(newCategory);
                            pendingNewCategories.put(catKey, newCategory.getId());
                            categoryId = newCategory.getId();
                        }
                    }

                    // 组装并保存文章（默认草稿状态 status = false，阅读量 0）
                    BlogArticle article = new BlogArticle();
                    article.setTitle(truncate(parsed.getTitle().trim(), 255));
                    article.setSummary(truncate(parsed.getSummary(), 500));
                    article.setContent(parsed.getContent());
                    article.setCover(truncate(parsed.getCover(), 255));
                    article.setCategoryId(categoryId);
                    article.setIsTop(Boolean.TRUE.equals(parsed.getIsTop()));
                    article.setStatus(false);
                    article.setViewCount(0);
                    blogArticleMapper.insert(article);

                    // 匹配或创建标签并建立关联
                    if (parsed.getTags() != null && !parsed.getTags().isEmpty()) {
                        List<Long> tagIds = new ArrayList<>();
                        for (String tagName : parsed.getTags()) {
                            if (!StringUtils.hasText(tagName)) {
                                continue;
                            }
                            String trimmedTag = truncate(tagName.trim(), 50);
                            String tagKey = trimmedTag.toLowerCase();
                            Long matchedTagId = tagMap.containsKey(tagKey)
                                    ? tagMap.get(tagKey)
                                    : pendingNewTags.get(tagKey);
                            if (matchedTagId == null) {
                                BlogTag newTag = new BlogTag();
                                newTag.setName(trimmedTag);
                                newTag.setColor("#2563EB");
                                blogTagMapper.insert(newTag);
                                pendingNewTags.put(tagKey, newTag.getId());
                                matchedTagId = newTag.getId();
                            }
                            tagIds.add(matchedTagId);
                        }
                        saveArticleTags(article.getId(), tagIds);
                    }
                    return article;
                });

                // 仅在单篇事务提交成功后才合并新增分类/标签到本地缓存
                categoryMap.putAll(pendingNewCategories);
                tagMap.putAll(pendingNewTags);

                records.add(new ArticleImportItemVO(originalFilename, imported.getId(), imported.getTitle(), true, null));
                successCount++;
            } catch (BusinessException e) {
                records.add(new ArticleImportItemVO(originalFilename, null, null, false, "导入失败: " + e.getMessage()));
                failCount++;
            } catch (Exception e) {
                log.error("导入 Markdown 文件失败: {}", originalFilename, e);
                records.add(new ArticleImportItemVO(originalFilename, null, null, false, "导入失败: 文件解析或入库异常"));
                failCount++;
            }
        }

        return new ArticleImportVO(files.size(), successCount, failCount, records);
    }

    private String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }
}

