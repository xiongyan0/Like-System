package com.xiongyan.like.controller;

import com.xiongyan.like.common.response.BaseResponse;
import com.xiongyan.like.common.response.ErrorCode;
import com.xiongyan.like.common.response.ResultUtils;
import com.xiongyan.like.model.dto.BlogRequest;
import com.xiongyan.like.model.dto.BlogPageRequest;
import com.xiongyan.like.model.dto.BlogSearchRequest;
import com.xiongyan.like.model.vo.BlogHotSearchVO;
import com.xiongyan.like.model.vo.BlogVO;
import com.xiongyan.like.model.vo.BlogPageVO;
import com.xiongyan.like.model.entity.User;
import com.xiongyan.like.service.BlogService;
import com.xiongyan.like.service.BlogSearchService;
import com.xiongyan.like.service.UserService;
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

import java.util.List;

/**
 * 博客增删改查接口。
 */
@RestController
@RequestMapping("/blog")
public class BlogController {

    private final BlogService blogService;
    private final UserService userService;
    private final BlogSearchService blogSearchService;

    public BlogController(BlogService blogService, UserService userService, BlogSearchService blogSearchService) {
        this.blogService = blogService;
        this.userService = userService;
        this.blogSearchService = blogSearchService;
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
     * 根据 ID 查询博客详情。
     */
    @GetMapping("/{blogId}")
    public BaseResponse<BlogVO> getBlogById(
            @PathVariable Long blogId,
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        User user = userService.getLoginUser(authorization);
        Long userId = user == null ? null : user.getId();
        BlogVO blog = blogService.getBlogVOById(blogId, userId);
        return blog == null
                ? ResultUtils.error(ErrorCode.BLOG_NOT_FOUND)
                : ResultUtils.success(blog);
    }

    /**
     * 分页查询博客。
     */
    @GetMapping("/page")
    public BaseResponse<BlogPageVO> pageBlogs(
            @Valid BlogPageRequest request,
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        User user = userService.getLoginUser(authorization);
        Long userId = user == null ? null : user.getId();
        return ResultUtils.success(blogService.pageBlogs(request, userId));
    }

    /** 用户主动提交一次搜索时计数，分页读取独立进行。 */
    @PostMapping("/search")
    public BaseResponse<BlogPageVO> searchBlogs(
            @Valid @RequestBody BlogSearchRequest request,
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        String title = request.title().strip();
        BlogPageRequest pageRequest = new BlogPageRequest();
        pageRequest.setTitle(title);
        BaseResponse<BlogPageVO> response = pageBlogs(pageRequest, authorization);
        blogSearchService.recordSearch(title);
        return response;
    }

    @GetMapping("/search/hot")
    public BaseResponse<List<BlogHotSearchVO>> hotSearches() {
        return ResultUtils.success(blogSearchService.hotSearches());
    }
}
