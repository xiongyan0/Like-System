package com.xiongyan.like.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xiongyan.like.common.BaseResponse;
import com.xiongyan.like.common.ErrorCode;
import com.xiongyan.like.common.ResultUtils;
import com.xiongyan.like.model.dto.BlogRequest;
import com.xiongyan.like.model.entity.Blog;
import com.xiongyan.like.model.entity.User;
import com.xiongyan.like.service.BlogService;
import com.xiongyan.like.service.UserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 博客增删改查接口。
 */
@Validated
@RestController
@RequestMapping("/blog")
public class BlogController {

    private final BlogService blogService;
    private final UserService userService;

    public BlogController(BlogService blogService, UserService userService) {
        this.blogService = blogService;
        this.userService = userService;
    }

    /**
     * 新增博客，发布者从登录 Token 中获取，不信任前端传入的 userId。
     */
    @PostMapping
    public BaseResponse<Blog> create(@Valid @RequestBody BlogRequest request,
                                     @RequestHeader(value = "Authorization", required = false)
                                     String authorization) {
        User user = userService.getLoginUser(authorization);
        if (user == null) {
            return ResultUtils.error(ErrorCode.UNAUTHORIZED);
        }
        return ResultUtils.success(blogService.createBlog(request, user.getId()));
    }

    /**
     * 根据 ID 查询博客详情。
     */
    @GetMapping("/{id}")
    public BaseResponse<Blog> getById(@PathVariable Long id) {
        Blog blog = blogService.getById(id);
        return blog == null
                ? ResultUtils.error(ErrorCode.BLOG_NOT_FOUND)
                : ResultUtils.success(blog);
    }

    /**
     * 分页查询博客。
     */
    @GetMapping("/page")
    public BaseResponse<Page<Blog>> page(
            @RequestParam(defaultValue = "1") @Min(value = 1, message = "页码必须大于 0") long current,
            @RequestParam(defaultValue = "10") @Min(value = 1, message = "每页数量必须大于 0") long size) {
        return ResultUtils.success(blogService.pageBlogs(current, size));
    }

    /**
     * 修改博客，只有发布者本人可以修改。
     */
    @PutMapping("/{id}")
    public BaseResponse<Blog> update(@PathVariable Long id,
                                     @Valid @RequestBody BlogRequest request,
                                     @RequestHeader(value = "Authorization", required = false)
                                     String authorization) {
        User user = userService.getLoginUser(authorization);
        if (user == null) {
            return ResultUtils.error(ErrorCode.UNAUTHORIZED);
        }
        if (!blogService.updateBlog(id, request, user.getId())) {
            return ResultUtils.error(ErrorCode.BLOG_NOT_FOUND);
        }
        return ResultUtils.success(blogService.getById(id));
    }

    /**
     * 删除博客，只有发布者本人可以删除。
     */
    @DeleteMapping("/{id}")
    public BaseResponse<Void> delete(@PathVariable Long id,
                                     @RequestHeader(value = "Authorization", required = false)
                                     String authorization) {
        User user = userService.getLoginUser(authorization);
        if (user == null) {
            return ResultUtils.error(ErrorCode.UNAUTHORIZED);
        }
        if (!blogService.deleteBlog(id, user.getId())) {
            return ResultUtils.error(ErrorCode.BLOG_NOT_FOUND);
        }
        return ResultUtils.success();
    }
}
