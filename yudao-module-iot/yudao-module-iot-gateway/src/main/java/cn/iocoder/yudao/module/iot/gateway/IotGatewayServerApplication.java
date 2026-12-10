package cn.iocoder.yudao.module.iot.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * IoT 网关的启动类：独立部署网关时使用
 */
@SpringBootApplication
public class IotGatewayServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(IotGatewayServerApplication.class, args);
    }

}