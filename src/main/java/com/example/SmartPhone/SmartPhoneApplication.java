package com.example.SmartPhone;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@EnableCaching     // Enable caching for live data (1 hour cache)
@EnableAsync       // Enable async for FAST parallel loading
public class SmartPhoneApplication {

	public static void main(String[] args) {
		SpringApplication.run(SmartPhoneApplication.class, args);
	}
}

