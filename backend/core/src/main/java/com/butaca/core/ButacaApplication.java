package com.butaca.core;

import java.util.TimeZone;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class ButacaApplication {

    public static void main(String[] args) {
        // The PostgreSQL driver sends this zone when it connects, and the server rejects old aliases
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        SpringApplication.run(ButacaApplication.class, args);
    }
}
