package com.fourdspace.admin.controller.demo;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.hutool.core.date.DateUtil;
import cn.hutool.core.util.IdUtil;
import com.fourdspace.admin.common.api.R;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

/**
 * Redis 操作演示接口，同时演示 Hutool 与 Apache Commons Lang3 的使用。
 *
 * @author 4dspace
 */
@SaCheckLogin
@Tag(name = "Redis 演示", description = "Redis 读写与常用工具类演示")
@RestController
@RequestMapping("/redis")
@RequiredArgsConstructor
public class RedisDemoController {

    private final RedisTemplate<String, Object> redisTemplate;

    @Operation(summary = "写入缓存")
    @PostMapping("/set")
    public R<String> set(@RequestParam String key,
                         @RequestParam String value,
                         @RequestParam(defaultValue = "300") long seconds) {
        redisTemplate.opsForValue().set(key, value, Duration.ofSeconds(seconds));
        return R.ok("写入成功", key);
    }

    @Operation(summary = "读取缓存")
    @GetMapping("/get/{key}")
    public R<Object> get(@PathVariable String key) {
        return R.ok(redisTemplate.opsForValue().get(key));
    }

    @Operation(summary = "工具类演示：生成 UUID 与当前时间（Hutool + Commons-Lang3）")
    @GetMapping("/tools")
    public R<Map<String, Object>> tools() {
        Map<String, Object> data = new HashMap<>(4);
        // Hutool：生成简单 UUID、格式化当前时间
        data.put("uuid", IdUtil.simpleUUID());
        data.put("now", DateUtil.now());
        // Apache Commons Lang3：字符串处理
        data.put("blankCheck", StringUtils.isBlank("  ") ? "空白字符串" : "非空");
        return R.ok(data);
    }
}
