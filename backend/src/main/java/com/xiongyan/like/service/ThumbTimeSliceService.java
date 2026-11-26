package com.xiongyan.like.service;

/** 将已关闭的点赞时间片同步到 MySQL，供正常任务和补偿任务复用。 */
public interface ThumbTimeSliceService {

    /**
     * 同步一个已结束的临时 Hash；同一批次重复调用不会重复修改数据库。
     * @param tempThumbKey 待同步时间片 key，例如 thumb:temp:20261120022030
     * @return true 表示本次落库；false 表示没有记录或批次已处理
     */
    boolean syncTimeSlice(String tempThumbKey);
}
