package com.xiongyan.like.cache;

import com.xiongyan.like.config.ThumbCacheProperties.HotKeys;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.DoubleSupplier;

/** 近似统计本实例的 Top K，调用方负责同步访问。 */
final class HeavyKeeper {

    private final long[][] fingerprints;
    private final long[][] counts;
    private final double decayBase;
    private final DoubleSupplier random;
    private final Candidate[] heap;
    private final Map<ThumbStatusKey, Candidate> candidates = new HashMap<>();
    private int size;

    HeavyKeeper(HotKeys settings) {
        this(settings, () -> ThreadLocalRandom.current().nextDouble());
    }

    HeavyKeeper(HotKeys settings, DoubleSupplier random) {
        fingerprints = new long[settings.depth()][settings.width()];
        counts = new long[settings.depth()][settings.width()];
        decayBase = settings.decayBase();
        heap = new Candidate[settings.topK()];
        this.random = random;
    }

    void record(ThumbStatusKey key) {
        long hash = mix(key.userId() ^ Long.rotateLeft(mix(key.blogId()), 32));
        long estimate = 0;
        for (int row = 0; row < counts.length; row++) {
            long[] rowCounts = counts[row];
            long[] rowFingerprints = fingerprints[row];
            int bucket = (int) Long.remainderUnsigned(mix(hash + row + 1L), rowCounts.length);
            long count = rowCounts[bucket];
            if (count > 0 && rowFingerprints[bucket] != hash) {
                if (random.getAsDouble() >= Math.pow(decayBase, -(double) count)) {
                    continue;
                }
                rowCounts[bucket] = --count;
                if (count > 0) {
                    continue;
                }
            }
            rowFingerprints[bucket] = hash;
            rowCounts[bucket] = count == Long.MAX_VALUE ? count : count + 1;
            estimate = Math.max(estimate, rowCounts[bucket]);
        }
        updateTopK(key, estimate);
    }

    boolean contains(ThumbStatusKey key) {
        return candidates.containsKey(key);
    }

    private void updateTopK(ThumbStatusKey key, long estimate) {
        Candidate candidate = candidates.get(key);
        if (candidate != null) {
            // 碰撞可能降低桶里的估计值。堆记录该候选键已观察到的最大估计。
            if (estimate > candidate.count) {
                candidate.count = estimate;
                siftDown(candidate);
            }
            return;
        }
        if (estimate == 0) {
            return;
        }
        if (size < heap.length) {
            candidate = new Candidate(key, estimate, size++);
            candidates.put(key, candidate);
            siftUp(candidate);
        } else if (estimate > heap[0].count) {
            candidates.remove(heap[0].key);
            candidate = new Candidate(key, estimate, 0);
            candidates.put(key, candidate);
            siftDown(candidate);
        }
    }

    private void siftUp(Candidate candidate) {
        int index = candidate.index;
        while (index > 0) {
            int parentIndex = (index - 1) / 2;
            Candidate parent = heap[parentIndex];
            if (parent.count <= candidate.count) {
                break;
            }
            place(index, parent);
            index = parentIndex;
        }
        place(index, candidate);
    }

    private void siftDown(Candidate candidate) {
        int index = candidate.index;
        while (index < size / 2) {
            int child = index * 2 + 1;
            int right = child + 1;
            if (right < size && heap[right].count < heap[child].count) {
                child = right;
            }
            if (heap[child].count >= candidate.count) {
                break;
            }
            place(index, heap[child]);
            index = child;
        }
        place(index, candidate);
    }

    private void place(int index, Candidate candidate) {
        heap[index] = candidate;
        candidate.index = index;
    }

    /** 将两个 ID 的组合和各行桶位置分散到 64 位哈希空间。 */
    private static long mix(long value) {
        value = (value ^ (value >>> 30)) * 0xbf58476d1ce4e5b9L;
        value = (value ^ (value >>> 27)) * 0x94d049bb133111ebL;
        return value ^ (value >>> 31);
    }

    private static final class Candidate {
        private final ThumbStatusKey key;
        private long count;
        private int index;

        private Candidate(ThumbStatusKey key, long count, int index) {
            this.key = key;
            this.count = count;
            this.index = index;
        }
    }
}
