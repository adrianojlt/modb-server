package pt.adrianojlt.modb;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class ModbServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(ModbServerApplication.class, args);
    }
}
