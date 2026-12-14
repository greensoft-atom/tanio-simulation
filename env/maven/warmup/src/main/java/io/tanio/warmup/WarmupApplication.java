package io.tanio.warmup;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Exists only so the full build lifecycle (compile, test, repackage) runs during env/m2-fill.sh. */
@SpringBootApplication
public class WarmupApplication {
    public static void main(String[] args) {
        SpringApplication.run(WarmupApplication.class, args);
    }
}
