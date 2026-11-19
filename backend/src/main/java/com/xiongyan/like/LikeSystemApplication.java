package com.xiongyan.like;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@MapperScan("com.xiongyan.like.mapper")
@EnableScheduling // 启用定时任务能力
public class LikeSystemApplication {

    public static void main(String[] args) {
        SpringApplication.run(LikeSystemApplication.class, args);
    }
}
