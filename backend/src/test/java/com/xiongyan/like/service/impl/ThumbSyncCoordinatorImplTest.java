package com.xiongyan.like.service.impl;

import com.xiongyan.like.common.thumb.ThumbRedisKeys;
import com.xiongyan.like.service.ThumbTimeSliceService;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.mockito.InOrder;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ThumbSyncCoordinatorImplTest {

    /** Redis 扫描返回乱序 key 时，也必须先同步旧片；旧片失败后不能继续处理新片。 */
    @Test
    void syncsOldestFirstAndStopsAfterFailure() throws Exception {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        ThumbTimeSliceService batchSync = mock(ThumbTimeSliceService.class);
        Connection connection = mock(Connection.class);
        Statement statement = mock(Statement.class);
        ResultSet lockResult = mock(ResultSet.class);
        @SuppressWarnings("unchecked")
        Cursor<String> cursor = mock(Cursor.class);

        // 模拟成功取得 MySQL 命名锁，以及 Redis SCAN 先返回新片、再返回旧片。
        when(jdbc.execute(any(ConnectionCallback.class))).thenAnswer(call -> {
            ConnectionCallback<?> callback = call.getArgument(0);
            return callback.doInConnection(connection);
        });
        when(connection.createStatement()).thenReturn(statement);
        when(statement.executeQuery(any(String.class))).thenReturn(lockResult);
        when(lockResult.next()).thenReturn(true);
        when(lockResult.getInt(1)).thenReturn(1);
        when(redis.scan(any(ScanOptions.class))).thenReturn(cursor);
        String older = ThumbRedisKeys.tempThumbKey(Instant.now().minusSeconds(40), 10);
        String newer = ThumbRedisKeys.tempThumbKey(Instant.now().minusSeconds(30), 10);
        when(cursor.hasNext()).thenReturn(true, true, false);
        when(cursor.next()).thenReturn(newer, older);
        when(batchSync.syncTimeSlice(older)).thenThrow(new IllegalStateException("模拟落库失败"));

        ThumbSyncCoordinatorImpl coordinator = new ThumbSyncCoordinatorImpl(redis, jdbc, batchSync, 10);
        assertThrows(IllegalStateException.class, () -> coordinator.syncClosedSlices(2));

        // 只调用旧片；即使失败，仍要释放 MySQL 命名锁。
        verify(batchSync).syncTimeSlice(older);
        org.mockito.Mockito.verifyNoMoreInteractions(batchSync);
        verify(statement).execute("SELECT RELEASE_LOCK('like_system.thumb_sync')");
    }

    /** 成功时按时间处理所有已关闭片，并返回实际落库的片数。 */
    @Test
    void syncsClosedSlicesInTimeOrder() throws Exception {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        ThumbTimeSliceService batchSync = mock(ThumbTimeSliceService.class);
        Connection connection = mock(Connection.class);
        Statement statement = mock(Statement.class);
        ResultSet lockResult = mock(ResultSet.class);
        @SuppressWarnings("unchecked")
        Cursor<String> cursor = mock(Cursor.class);

        when(jdbc.execute(any(ConnectionCallback.class))).thenAnswer(call -> {
            ConnectionCallback<?> callback = call.getArgument(0);
            return callback.doInConnection(connection);
        });
        when(connection.createStatement()).thenReturn(statement);
        when(statement.executeQuery(any(String.class))).thenReturn(lockResult);
        when(lockResult.next()).thenReturn(true);
        when(lockResult.getInt(1)).thenReturn(1);
        when(redis.scan(any(ScanOptions.class))).thenReturn(cursor);
        String older = ThumbRedisKeys.tempThumbKey(Instant.now().minusSeconds(40), 10);
        String newer = ThumbRedisKeys.tempThumbKey(Instant.now().minusSeconds(30), 10);
        when(cursor.hasNext()).thenReturn(true, true, false);
        when(cursor.next()).thenReturn(newer, older);
        when(batchSync.syncTimeSlice(older)).thenReturn(true);
        when(batchSync.syncTimeSlice(newer)).thenReturn(true);

        ThumbSyncCoordinatorImpl coordinator = new ThumbSyncCoordinatorImpl(redis, jdbc, batchSync, 10);
        assertEquals(2, coordinator.syncClosedSlices(2));
        InOrder order = inOrder(batchSync);
        order.verify(batchSync).syncTimeSlice(older);
        order.verify(batchSync).syncTimeSlice(newer);
    }
}
