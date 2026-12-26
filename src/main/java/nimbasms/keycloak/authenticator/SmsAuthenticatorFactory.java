package nimbasms.keycloak.authenticator;

import com.google.auto.service.AutoService;
import org.keycloak.Config;
import org.keycloak.authentication.Authenticator;
import org.keycloak.authentication.AuthenticatorFactory;
import org.keycloak.models.AuthenticationExecutionModel;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.KeycloakSessionFactory;
import org.keycloak.provider.ProviderConfigProperty;

import java.util.List;

/**
 * @author Harouna Diallo, @hadpro24
 */
@AutoService(AuthenticatorFactory.class)
public class SmsAuthenticatorFactory implements AuthenticatorFactory {

	public static final String PROVIDER_ID = "sms-authenticator";

	private static final SmsAuthenticator SINGLETON = new SmsAuthenticator();

	@Override
	public String getId() {
		return PROVIDER_ID;
	}

	@Override
	public String getDisplayType() {
		return "Nimba SMS Authentication";
	}

	@Override
	public String getHelpText() {
		return "Validates an OTP sent via SMS to the users mobile phone via Nimba SMS.";
	}

	@Override
	public String getReferenceCategory() {
		return "otp";
	}

	@Override
	public boolean isConfigurable() {
		return true;
	}

	@Override
	public boolean isUserSetupAllowed() {
		// `true` would let users without a mobile number skip the second factor.
		return false;
	}

	@Override
	public AuthenticationExecutionModel.Requirement[] getRequirementChoices() {
		return REQUIREMENT_CHOICES;
	}

	@Override
	public List<ProviderConfigProperty> getConfigProperties() {
		return List.of(
				new ProviderConfigProperty(SmsConstants.CODE_LENGTH, "Code length",
						"The number of digits of the generated code (minimum 6).",
						ProviderConfigProperty.STRING_TYPE, "6"),
				new ProviderConfigProperty(SmsConstants.CODE_TTL, "Time-to-live",
						"The time to live in seconds for the code to be valid.", ProviderConfigProperty.STRING_TYPE,
						"300"),
				new ProviderConfigProperty(SmsConstants.SENDER_ID, "Sender Name",
						"The sender ID is displayed as the message sender on the receiving device.",
						ProviderConfigProperty.STRING_TYPE, "SMS 9080"),
				new ProviderConfigProperty(SmsConstants.SERVICE_ID, "Service Id",
						"Unique identifier to identify your client application.",
						ProviderConfigProperty.STRING_TYPE, ""),
				new ProviderConfigProperty(SmsConstants.SECRET_TOKEN, "Secret Token",
						"A secret known only to the application and the authorization server.",
						ProviderConfigProperty.PASSWORD, "", true),
				new ProviderConfigProperty(SmsConstants.SIMULATION_MODE, "Simulation mode",
						"For tests only: the SMS won't be sent, but printed with its code to the server logs",
						ProviderConfigProperty.BOOLEAN_TYPE, false));
	}

	@Override
	public Authenticator create(KeycloakSession session) {
		return SINGLETON;
	}

	@Override
	public void init(Config.Scope config) {
	}

	@Override
	public void postInit(KeycloakSessionFactory factory) {
	}

	@Override
	public void close() {
	}

}
