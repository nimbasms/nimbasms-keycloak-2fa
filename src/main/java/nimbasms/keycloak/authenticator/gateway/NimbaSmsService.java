package nimbasms.keycloak.authenticator.gateway;

import nimbasms.keycloak.authenticator.SmsConstants;
import org.keycloak.util.JsonSerialization;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;

public class NimbaSmsService implements SmsService {

	private static final URI MESSAGES = URI.create("https://api.nimbasms.com/v1/messages");
	private static final Duration TIMEOUT = Duration.ofSeconds(10);
	private static final HttpClient CLIENT = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();

	private final String senderId;
	private final String authorization;
	private final URI target;

	NimbaSmsService(Map<String, String> config) {
		this(config, MESSAGES);
	}

	NimbaSmsService(Map<String, String> config, URI target) {
		String credentials = config.get(SmsConstants.SERVICE_ID) + ":" + config.get(SmsConstants.SECRET_TOKEN);
		this.senderId = config.getOrDefault(SmsConstants.SENDER_ID, "");
		this.authorization = "Basic "
				+ Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
		this.target = target;
	}

	@Override
	public void send(String phoneNumber, String message) throws IOException, InterruptedException {
		String body = JsonSerialization.writeValueAsString(
				Map.of("sender_name", senderId, "to", List.of(phoneNumber), "message", message));
		HttpRequest request = HttpRequest.newBuilder(target)
				.timeout(TIMEOUT)
				.header("Content-Type", "application/json")
				.header("Authorization", authorization)
				.POST(HttpRequest.BodyPublishers.ofString(body))
				.build();
		int status = CLIENT.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
		if (status / 100 != 2) {
			throw new IOException("Nimba SMS answered with status " + status);
		}
	}
}
