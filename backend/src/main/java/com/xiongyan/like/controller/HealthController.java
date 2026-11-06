package com.xiongyan.like.controller;

import com.xiongyan.like.common.BaseResponse;
import com.xiongyan.like.common.ResultUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/health")
public class HealthController {

    @GetMapping
    public BaseResponse<String> health() {
        return ResultUtils.success("like-system-backend is running");
    }
}
