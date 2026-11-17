package cn.edu.sdu.assistant;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@MapperScan("cn.edu.sdu.assistant.**.mapper")
public class SduAssistantApplication {
    public static void main(String[] args) { SpringApplication.run(SduAssistantApplication.class, args); }
}

