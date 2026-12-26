package nimbasms.keycloak.authenticator;

import lombok.experimental.UtilityClass;

@UtilityClass
public class SmsConstants {
	public String CODE = "code";
	public String CODE_ATTEMPTS = "smsCodeAttempts";
	public String CODE_SENDS = "smsCodeSends";
	public String CODE_LENGTH = "length";
	public String CODE_TTL = "ttl";
	public String SENDER_ID = "senderId";
	public String SERVICE_ID = "serviceId";
	public String SECRET_TOKEN = "secretToken";
	public String SIMULATION_MODE = "simulation";
}
