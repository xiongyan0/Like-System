package com.xiongyan.like.mapper;

import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlogMapperSqlTest {

    /** 验证 XML 能加载，并为不同博客分别绑定其 ID 和净变化量。 */
    @Test
    void batchUpdateLikeCountBindsEachBlogDelta() {
        Configuration configuration = new Configuration();
        String resource = "mapper/BlogMapper.xml";
        try (InputStream input = getClass().getClassLoader().getResourceAsStream(resource)) {
            XMLMapperBuilder builder = new XMLMapperBuilder(input, configuration, resource,
                    configuration.getSqlFragments());
            builder.parse();
        } catch (Exception e) {
            throw new AssertionError("BlogMapper.xml 加载失败", e);
        }

        // 两篇博客的变化量不同，检查生成的 CASE 和参数绑定数量。
        Map<Long, Long> changes = new LinkedHashMap<>();
        changes.put(11L, 2L);
        changes.put(22L, -1L);
        BoundSql sql = configuration.getMappedStatement(
                "com.xiongyan.like.mapper.BlogMapper.batchUpdateLikeCount")
                .getBoundSql(Map.of("changes", changes));

        assertTrue(sql.getSql().contains("WHEN ? THEN ?"));
        assertTrue(sql.getSql().contains("WHERE id IN"));
        assertTrue(sql.getSql().contains("END >= 0"));
        // 两个 CASE 各绑定 4 个参数，IN 再绑定 2 个参数。
        assertEquals(10, sql.getParameterMappings().size());
        assertEquals(11L, sql.getAdditionalParameter(sql.getParameterMappings().get(0).getProperty()));
        assertEquals(2L, sql.getAdditionalParameter(sql.getParameterMappings().get(1).getProperty()));
        assertEquals(22L, sql.getAdditionalParameter(sql.getParameterMappings().get(2).getProperty()));
        assertEquals(-1L, sql.getAdditionalParameter(sql.getParameterMappings().get(3).getProperty()));
    }
}
