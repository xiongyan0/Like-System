package com.xiongyan.like.controller;

import com.xiongyan.like.common.BaseResponse;
import com.xiongyan.like.common.ErrorCode;
import com.xiongyan.like.common.ResultUtils;
import com.xiongyan.like.model.dto.BlogRequest;
import com.xiongyan.like.model.dto.BlogPageRequest;
import com.xiongyan.like.model.vo.BlogVO;
import com.xiongyan.like.model.vo.BlogPageVO;
import com.xiongyan.like.model.entity.User;
import com.xiongyan.like.service.BlogService;
import com.xiongyan.like.service.UserService;
import com.xiongyan.like.service.ThumbService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 博客增删改查接口。
 */
@RestController
@RequestMapping("/blog")
public class BlogController {

    private final BlogService blogService;
    private final UserService userService;
    private final ThumbService thumbService;

    public BlogController(BlogService blogService, UserService userService, ThumbService thumbService) {
        this.blogService = blogService;
        this.userService = userService;
        this.thumbService = thumbService;
    }

    /**
     * 新增博客，发布者从登录 Token 中获取，不信任前端传入的 userId。
     */
    @PostMapping
    public BaseResponse<BlogVO> createBlog(@RequestBody BlogRequest request,
                                     @RequestHeader(value = "Authorization", required = false)
                                     String authorization) {
        User user = userService.getLoginUser(authorization);
        if (user == null) {
            return ResultUtils.error(ErrorCode.UNAUTHORIZED);
        }
        return ResultUtils.success(blogService.createBlog(request, user.getId()));
    }

    /**
     * 修改博客，只有发布者本人可以修改。x
     */
    @PutMapping("/{blogId}")
    public BaseResponse<BlogVO> updateBlog(@PathVariable Long blogId,
                                         @RequestBody BlogRequest request,
                                         @RequestHeader(value = "Authorization", required = false)
                                         String authorization) {
        User user = userService.getLoginUser(authorization);
        if (user == null) {
            return ResultUtils.error(ErrorCode.UNAUTHORIZED);
        }
        BlogVO blog = blogService.updateBlog(blogId, request, user.getId());
        return blog == null
                ? ResultUtils.error(ErrorCode.BLOG_NOT_FOUND)
                : ResultUtils.success(blog);
    }

    /**
     * 删除博客，只有发布者本人可以删除。
     */
    @DeleteMapping("/{blogId}")
    public BaseResponse<Void> deleteBlog(@PathVariable Long blogId,
                                     @RequestHeader(value = "Authorization", required = false)
                                     String authorization) {
        User user = userService.getLoginUser(authorization);
        if (user == null) {
            return ResultUtils.error(ErrorCode.UNAUTHORIZED);
        }
        if (!blogService.deleteBlog(blogId, user.getId())) {
            return ResultUtils.error(ErrorCode.BLOG_NOT_FOUND);
        }
        return ResultUtils.success();
    }

    /**
     * 点赞博客。
     */
    @PostMapping("/{blogId}/thumb")
    public BaseResponse<Void> createThumb(@PathVariable Long blogId,
                                    @RequestHeader(value = "Authorization", required = false)
                                    String authorization) {
        User user = userService.getLoginUser(authorization);
        if (user == null) {
            return ResultUtils.error(ErrorCode.UNAUTHORIZED);
        }
        ErrorCode errorCode = thumbService.createThumb(blogId, user.getId());
        return errorCode == null
                ? ResultUtils.success()
                : ResultUtils.error(errorCode);
    }

    /**
     * 取消点赞博客。
     */
    @DeleteMapping("/{blogId}/thumb")
    public BaseResponse<Void> cancelThumb(@PathVariable Long blogId,
                                          @RequestHeader(value = "Authorization", required = false)
                                          String authorization) {
        User user = userService.getLoginUser(authorization);
        if (user == null) {
            return ResultUtils.error(ErrorCode.UNAUTHORIZED);
        }
        ErrorCode errorCode = thumbService.cancelThumb(blogId, user.getId());
        return errorCode == null
                ? ResultUtils.success()
                : ResultUtils.error(errorCode);
    }

    /**
     * 根据 ID 查询博客详情。
     */
    @GetMapping("/{blogId}")
    public BaseResponse<BlogVO> getBlogById(@PathVariable Long blogId) {
        BlogVO blog = blogService.getBlogVOById(blogId);
        return blog == null
                ? ResultUtils.error(ErrorCode.BLOG_NOT_FOUND)
                : ResultUtils.success(blog);
    }

    /**
     * 分页查询博客。
     */
    @GetMapping("/page")
    public BaseResponse<BlogPageVO> pageBlogs(
            @Valid BlogPageRequest request) {
        return ResultUtils.success(blogService.pageBlogs(request));
    }
}
