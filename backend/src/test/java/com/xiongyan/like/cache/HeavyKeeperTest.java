package com.xiongyan.like.cache;

import com.xiongyan.like.config.ThumbCacheProperties.HotKeys;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HeavyKeeperTest {

    @Test
    void replacesFingerprintOnlyAfterCollisionDecaysCountToZero() {
        double[] draw = {0.3};
        HeavyKeeper keeper = new HeavyKeeper(new HotKeys(2, 1, 1, 2), () -> draw[0]);
        ThumbStatusKey first = new ThumbStatusKey(1, 1);
        ThumbStatusKey second = new ThumbStatusKey(1, 2);
        keeper.record(first);
        keeper.record(first);

        keeper.record(second); // 0.3 >= 2^-2，原计数保持 2。
        assertFalse(keeper.contains(second));
        draw[0] = 0.2;
        keeper.record(second); // 计数减到 1，指纹保留。
        assertFalse(keeper.contains(second));
        keeper.record(second); // 计数减到 0，换成 second 的指纹。
        assertTrue(keeper.contains(second));
    }

    @Test
    void updatesHeapOrderWhenExistingCandidateGetsMoreAccesses() {
        HeavyKeeper keeper = new HeavyKeeper(new HotKeys(2, 4, 2048, 1.08));
        ThumbStatusKey first = new ThumbStatusKey(1, 1);
        ThumbStatusKey second = new ThumbStatusKey(1, 2);
        ThumbStatusKey third = new ThumbStatusKey(1, 3);
        keeper.record(first);
        keeper.record(second);
        keeper.record(first);
        keeper.record(first);
        keeper.record(third);
        keeper.record(third);

        assertTrue(keeper.contains(first));
        assertFalse(keeper.contains(second));
        assertTrue(keeper.contains(third));
    }
}
