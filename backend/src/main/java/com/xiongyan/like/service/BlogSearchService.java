package com.xiongyan.like.service;

import com.xiongyan.like.model.vo.BlogHotSearchVO;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class BlogSearchService {

    private final JdbcTemplate jdbcTemplate;

    public BlogSearchService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void recordSearch(String title) {
        jdbcTemplate.update("""
                INSERT INTO blog_search_daily (search_day, keyword, search_count, last_searched_at)
                SELECT CURRENT_DATE, ?, 1, CURRENT_TIMESTAMP(6)
                WHERE EXISTS (SELECT 1 FROM blog WHERE LOCATE(?, title) > 0)
                ON DUPLICATE KEY UPDATE search_count = search_count + 1,
                    last_searched_at = CURRENT_TIMESTAMP(6)
                """, title, title);
    }

    public List<BlogHotSearchVO> hotSearches() {
        return jdbcTemplate.query("""
                SELECT keyword, SUM(search_count) AS total_count
                FROM blog_search_daily AS searches
                WHERE search_day BETWEEN CURRENT_DATE - INTERVAL 6 DAY AND CURRENT_DATE
                  AND EXISTS (SELECT 1 FROM blog WHERE LOCATE(searches.keyword, blog.title) > 0)
                GROUP BY keyword
                ORDER BY total_count DESC, MAX(last_searched_at) DESC, keyword ASC
                LIMIT 5
                """, (row, rowNumber) -> new BlogHotSearchVO(row.getString("keyword"), row.getLong("total_count")));
    }
}
