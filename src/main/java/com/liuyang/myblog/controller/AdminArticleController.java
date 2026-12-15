package com.liuyang.myblog.controller;

import com.liuyang.myblog.common.ApiResponse;
import com.liuyang.myblog.common.PageResult;
import com.liuyang.myblog.domain.dto.ArticleDTO;
import com.liuyang.myblog.domain.vo.ArticleImportVO;
import com.liuyang.myblog.domain.vo.ArticleVO;
import com.liuyang.myblog.service.ArticleService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/admin/articles")
/**
 * 后台文章管理控制器
 */
public class AdminArticleController {
    private final ArticleService articleService;

    public AdminArticleController(ArticleService articleService) {
        this.articleService = articleService;
    }

    @GetMapping
    public ApiResponse<PageResult<ArticleVO>> pageArticles(@RequestParam(required = false) Long page,
                                                           @RequestParam(required = false) Long size,
                                                           @RequestParam(required = false) String keyword,
                                                           @RequestParam(required = false) Boolean status,
                                                           @RequestParam(required = false) Long categoryId,
                                                           @RequestParam(required = false) Long tagId,
                                                           @RequestParam(required = false) List<Long> tagIds) {
        List<Long> mergedTagIds = tagIds;
        if (tagId != null) {
            mergedTagIds = new ArrayList<>();
            mergedTagIds.add(tagId);
            if (tagIds != null) {
                mergedTagIds.addAll(tagIds);
            }
        }
        return ApiResponse.ok(articleService.pageArticles(page, size, keyword, status, categoryId, mergedTagIds, true));
    }
    /**
     * 获取文章
     */

    @GetMapping("/{id}")
    public ApiResponse<ArticleVO> getArticle(@PathVariable Long id) {
        return ApiResponse.ok(articleService.getArticle(id, false, null));
    }
    /**
     * 创建文章
     */

    @PostMapping
    public ApiResponse<Long> createArticle(@Valid @RequestBody ArticleDTO articleDTO) {
        return ApiResponse.ok(articleService.createArticle(articleDTO));
    }

    /**
     * 批量导入 Markdown 文章
     */
    @PostMapping("/import-md")
    public ApiResponse<ArticleImportVO> importArticles(
            @RequestParam("files") List<MultipartFile> files,
            @RequestParam(value = "defaultCategoryId", required = false) Long defaultCategoryId) {
        return ApiResponse.ok(articleService.importArticles(files, defaultCategoryId));
    }

    /**
     * 更新文章
     */

    @PutMapping("/{id}")
    public ApiResponse<Void> updateArticle(@PathVariable Long id, @Valid @RequestBody ArticleDTO articleDTO) {
        articleService.updateArticle(id, articleDTO);
        return ApiResponse.ok();
    }
    /**
     * 删除文章
     */

    @DeleteMapping("/{id}")
    public ApiResponse<Void> deleteArticle(@PathVariable Long id) {
        articleService.deleteArticle(id);
        return ApiResponse.ok();
    }
}
