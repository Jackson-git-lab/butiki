package ci.butiki.jekosim;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class JekoSimApplication {

    public static void main(String[] args) {
        SpringApplication.run(JekoSimApplication.class, args);
    }
}
