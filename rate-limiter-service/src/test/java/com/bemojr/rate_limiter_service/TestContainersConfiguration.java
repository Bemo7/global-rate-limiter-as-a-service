package com.bemojr.rate_limiter_service;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;
import static org.junit.jupiter.api.Assertions.*;

@Testcontainers
//@TestConfiguration(proxyBeanMethods = false)
public class TestContainersConfiguration {

	// will be shared between test methods
	@Container
	private static final KafkaContainer kafkaContainer = new KafkaContainer(DockerImageName.parse("apache/kafka:4.1.1"));


	// will be shared between test methods
	@Container
	private static final PostgreSQLContainer postgresqlContainer = (PostgreSQLContainer) new PostgreSQLContainer(DockerImageName.parse("postgres:18"))
			.withDatabaseName("global_rate_limiter")
			.withUsername("user")
			.withPassword("password")
			.withExposedPorts(5432);

	// will be shared between test methods
	@Container
	private static final GenericContainer<?> redisContainer = new GenericContainer<>(DockerImageName.parse("redis:8.6-alpine"))
			.withExposedPorts(6379);

	@DynamicPropertySource
	static void configure(DynamicPropertyRegistry registry) {
		registry.add("spring.datasource.url", postgresqlContainer::getJdbcUrl);
		registry.add("spring.datasource.username", postgresqlContainer::getUsername);
		registry.add("spring.datasource.password", postgresqlContainer::getPassword);

		registry.add("spring.data.redis.host", redisContainer::getHost);
		registry.add("spring.data.redis.port", () -> redisContainer.getMappedPort(6379));

		registry.add("spring.kafka.bootstrap-servers", kafkaContainer::getBootstrapServers);
	}

	@Test
	void canEstablishConnection() {
		assertTrue(postgresqlContainer.isCreated());
		assertTrue(postgresqlContainer.isRunning());

		assertTrue(redisContainer.isCreated());
		assertTrue(redisContainer.isRunning());

		assertTrue(kafkaContainer.isCreated());
		assertTrue(kafkaContainer.isRunning());
	}

}
