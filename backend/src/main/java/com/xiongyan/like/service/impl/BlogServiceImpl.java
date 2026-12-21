package com.xiongyan.like.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xiongyan.like.model.dto.BlogPageRequest;
import com.xiongyan.like.model.dto.BlogRequest;
import com.xiongyan.like.model.entity.Blog;
import com.xiongyan.like.model.vo.BlogVO;
import com.xiongyan.like.model.vo.BlogPageVO;
import com.xiongyan.like.mapper.BlogMapper;
import com.xiongyan.like.service.BlogService;
import com.xiongyan.like.service.ThumbService;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
public class BlogServiceImpl extends ServiceImpl<BlogMapper, Blog> implements BlogService {

    private final ThumbService thumbService;

    public BlogServiceImpl(ThumbService thumbService) {
        this.thumbService = thumbService;
    }

    /**
     * 创建博客，并记录当前登录用户为发布者。
     */
    @Override
    public BlogVO createBlog(BlogRequest request, Long userId) {
        if (request == null || request.getTitle() == null || request.getTitle().isBlank()) {
            throw new IllegalArgumentException("博客标题不能为空");
        }
        Blog blog = new Blog();
        blog.setUserId(userId);
        blog.setTitle(request.getTitle());
        blog.setContent(request.getContent());
        blog.setLikeCount(0L);
        save(blog);
        return toBlogVO(blog, userId, false);
    }

    /**
     * 修改博客；只有博客发布者可以修改。
     */
    @Override
    public BlogVO updateBlog(Long blogId, BlogRequest request, Long userId) {
        if (request == null || request.getTitle() == null || request.getTitle().isBlank()) {
            throw new IllegalArgumentException("博客标题不能为空");
        }
        Blog blog = getById(blogId);
        if (blog == null || !userId.equals(blog.getUserId())) {
            return null;
        }
        blog.setTitle(request.getTitle());
        blog.setContent(request.getContent());
        return updateById(blog) ? toBlogVO(blog, userId, false) : null;
    }

    /**
     * 删除博客；只有博客发布者可以删除。
     */
    @Override
    public boolean deleteBlog(Long blogId, Long userId) {
        Blog blog = getById(blogId);
        if (blog == null || !userId.equals(blog.getUserId())) {
            return false;
        }
        return removeById(blogId);
    }

    /**
     * 分页查询博客，分页参数由 MyBatis-Plus 分页插件处理。
     */
    @Override
    public BlogPageVO pageBlogs(BlogPageRequest request, Long userId) {
        // 统一设置每页 10 条，前端只需要传入页码即可。
        LambdaQueryWrapper<Blog> query = new LambdaQueryWrapper<Blog>().orderByDesc(Blog::getId);
        String title = request.getTitle();
        if (title != null && !title.isBlank()) {
            // 按字面匹配标题片段，包括百分号和下划线等普通字符。
            query.apply("LOCATE({0}, title) > 0", title.strip());
        }
        Page<Blog> page = page(new Page<>(request.getCurrent(), 10), query);
        // 收集当前页 ID，批量查询点赞状态，避免逐篇查询造成 N+1 次访问。
        List<Long> blogIds = page.getRecords().stream().map(Blog::getId).toList();
        Map<Long, Boolean> thumbStatus = thumbService.batchHasThumb(blogIds, userId);
        return new BlogPageVO(
                page.getRecords().stream()
                        .map(blog -> toBlogVO(blog, userId, thumbStatus.getOrDefault(blog.getId(), false)))
                        .toList(),
                page.getCurrent(),
                page.getSize(),
                page.getTotal(),
                page.getPages()
        );
    }

    /**
     * 查询博客详情并转换为只面向前端的展示对象。
     */
    @Override
    public BlogVO getBlogVOById(Long blogId, Long userId) {
        Blog blog = getById(blogId);
        return blog == null ? null : toBlogVO(blog, userId, thumbService.hasThumb(blog.getId(), userId));
    }

    /** 使用已批量查出的点赞状态组装展示对象，不再重复查询缓存。 */
    private BlogVO toBlogVO(Blog blog, Long userId, boolean hasThumb) {
        BlogVO blogVO = new BlogVO();
        blogVO.setId(blog.getId());
        blogVO.setTitle(blog.getTitle());
        blogVO.setContent(blog.getContent());
        blogVO.setLikeCount(blog.getLikeCount());
        blogVO.setHasThumb(hasThumb);
        blogVO.setEditable(userId != null && userId.equals(blog.getUserId()));
        blogVO.setCreateTime(blog.getCreateTime());
        return blogVO;
    }

}
