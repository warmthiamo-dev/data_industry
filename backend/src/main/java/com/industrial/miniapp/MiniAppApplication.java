package com.industrial.miniapp;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@Slf4j
@SpringBootApplication
public class MiniAppApplication {

    public static void main(String[] args) {
        SpringApplication.run(MiniAppApplication.class, args);
    }

    @Bean
    public CommandLineRunner startupRunner() {
        return args -> {
            log.info("============================================================");
            log.info("  工业管理 MiniApp 后端启动完成");
            log.info("============================================================");
            log.info("  本地服务端口:   http://localhost:9090");
            log.info("  数据库:         MySQL (industrial_miniapp)");
            log.info("============================================================");
        };
    }
}
