package com.fourdspace.admin.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.JdkSerializationRedisSerializer;
import org.springframework.data.redis.serializer.StringRedisSerializer;

/**
 * Redis 配置。
 *
 * <p>自定义 {@link RedisTemplate} 序列化方式：key 与 hashKey 使用字符串序列化（可读性好），
 * value 与 hashValue 使用 JDK 序列化（存储的对象需实现 {@link java.io.Serializable}）。</p>
 *
 * <p>说明：Spring Boot 4 默认使用 Jackson 3，为避免与 Spring Data Redis 内置的
 * Jackson 2 序列化器产生版本耦合，这里采用与 Jackson 无关的 JDK 序列化。
 * 如需 JSON 存储，可自行替换为对应的 JSON 序列化器。</p>
 *
 * @author 4dspace
 */
@Configuration
public class RedisConfig {

    @Bean
    public RedisTemplate<String, Object> redisTemplate(RedisConnectionFactory connectionFactory) {
        RedisTemplate<String, Object> template = new RedisTemplate<>();
        template.setConnectionFactory(connectionFactory);

        StringRedisSerializer keySerializer = new StringRedisSerializer();
        JdkSerializationRedisSerializer valueSerializer = new JdkSerializationRedisSerializer();

        template.setKeySerializer(keySerializer);
        template.setHashKeySerializer(keySerializer);
        template.setValueSerializer(valueSerializer);
        template.setHashValueSerializer(valueSerializer);

        template.afterPropertiesSet();
        return template;
    }
}
