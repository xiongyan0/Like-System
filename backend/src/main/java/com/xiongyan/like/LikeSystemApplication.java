package com.xiongyan.like;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("com.xiongyan.like.mapper")
public class LikeSystemApplication {

    public static void main(String[] args) {
        SpringApplication.run(LikeSystemApplication.class, args);
    }
}
