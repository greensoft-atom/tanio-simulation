package io.tanio.gameserver;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** The game-server (realtime-and-rooms.md). Spring reads the settings and connects the parts; Netty and the room workers do the rest. */
@SpringBootApplication
public class GameServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(GameServerApplication.class, args);
    }
}
