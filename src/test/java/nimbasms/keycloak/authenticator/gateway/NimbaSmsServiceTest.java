package nimbasms.keycloak.authenticator.gateway;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.keycloak.util.JsonSerialization;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class NimbaSmsServiceTest {

	private HttpServer server;
	private NimbaSmsService service;
	private byte[] received;
	private int status = 201;

	@BeforeEach
	void start() throws IOException {
		server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
		server.createContext("/", exchange -> {
			received = exchange.getRequestBody().readAllBytes();
			exchange.sendResponseHeaders(status, -1);
			exchange.close();
		});
		server.start();
		service = new NimbaSmsService(Map.of("senderId", "NIMBA", "serviceId", "s", "secretToken", "t"),
				URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/"));
	}

	@AfterEach
	void stop() {
		server.stop(0);
	}

	@Test
	void phoneNumberCannotInjectRecipients() throws Exception {
		String phone = "1\"], \"to\": [\"2";
		service.send(phone, "Code \"1\"\n");
		assertEquals(Map.of("sender_name", "NIMBA", "to", List.of(phone), "message", "Code \"1\"\n"),
				JsonSerialization.readValue(received, Map.class));
	}

	@Test
	void refusedMessageIsAnError() {
		status = 401;
		assertThrows(IOException.class, () -> service.send("1", "x"));
	}
}
