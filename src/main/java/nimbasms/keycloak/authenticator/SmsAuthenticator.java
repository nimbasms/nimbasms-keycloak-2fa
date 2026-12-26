package nimbasms.keycloak.authenticator;

import nimbasms.keycloak.authenticator.gateway.SmsService;
import nimbasms.keycloak.authenticator.gateway.SmsServiceFactory;
import jakarta.ws.rs.core.Response;
import lombok.extern.slf4j.Slf4j;
import org.keycloak.authentication.AuthenticationFlowContext;
import org.keycloak.authentication.AuthenticationFlowError;
import org.keycloak.authentication.Authenticator;
import org.keycloak.common.util.SecretGenerator;
import org.keycloak.events.Errors;
import org.keycloak.forms.login.LoginFormsProvider;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.RealmModel;
import org.keycloak.models.UserModel;
import org.keycloak.sessions.AuthenticationSessionModel;
import org.keycloak.theme.Theme;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/**
 * @author Harouna Diallo, @hadpro24
 */
@Slf4j
public class SmsAuthenticator implements Authenticator {

	static final int MIN_CODE_LENGTH = 6;
	static final int MAX_ATTEMPTS = 5;
	static final int MAX_SENDS = 3;

	private static final String MOBILE_NUMBER_FIELD = "mobile_number";
	private static final String TPL_CODE = "login-sms.ftl";

	private final Function<Map<String, String>, SmsService> gateway;

	public SmsAuthenticator() {
		this(SmsServiceFactory::get);
	}

	SmsAuthenticator(Function<Map<String, String>, SmsService> gateway) {
		this.gateway = gateway;
	}

	@Override
	public void authenticate(AuthenticationFlowContext context) {
		AuthenticationSessionModel authSession = context.getAuthenticationSession();
		if (count(authSession, SmsConstants.CODE_ATTEMPTS) >= MAX_ATTEMPTS) {
			refuse(context, AuthenticationFlowError.ACCESS_DENIED, "smsAuthTooManyAttempts");
			return;
		}
		// Reloading the page comes back here: the code already sent stays valid.
		if (authSession.getAuthNote(SmsConstants.CODE) != null && !isExpired(authSession)) {
			context.challenge(codeForm(context, null));
			return;
		}
		if (count(authSession, SmsConstants.CODE_SENDS) >= MAX_SENDS) {
			refuse(context, AuthenticationFlowError.ACCESS_DENIED, "smsAuthTooManyAttempts");
			return;
		}
		sendCode(context);
	}

	private void sendCode(AuthenticationFlowContext context) {
		AuthenticationSessionModel authSession = context.getAuthenticationSession();
		try {
			Map<String, String> config = context.getAuthenticatorConfig().getConfig();
			int length = Math.max(MIN_CODE_LENGTH, Integer.parseInt(config.get(SmsConstants.CODE_LENGTH)));
			int ttl = Integer.parseInt(config.get(SmsConstants.CODE_TTL));
			String code = SecretGenerator.getInstance().randomString(length, SecretGenerator.DIGITS);

			increment(authSession, SmsConstants.CODE_SENDS);
			gateway.apply(config).send(context.getUser().getFirstAttribute(MOBILE_NUMBER_FIELD),
					smsText(context, code, ttl));

			authSession.setAuthNote(SmsConstants.CODE, code);
			authSession.setAuthNote(SmsConstants.CODE_TTL, Long.toString(System.currentTimeMillis() + (ttl * 1000L)));
			context.challenge(codeForm(context, null));
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			refuse(context, AuthenticationFlowError.INTERNAL_ERROR, "smsAuthSmsNotSent");
		} catch (Exception e) {
			log.error("The SMS code could not be sent", e);
			refuse(context, AuthenticationFlowError.INTERNAL_ERROR, "smsAuthSmsNotSent");
		}
	}

	private static String smsText(AuthenticationFlowContext context, String code, int ttl) throws IOException {
		KeycloakSession session = context.getSession();
		Locale locale = session.getContext().resolveLocale(context.getUser());
		String text = session.theme().getTheme(Theme.Type.LOGIN).getMessages(locale).getProperty("smsAuthText");
		return String.format(text, code, Math.floorDiv(ttl, 60));
	}

	@Override
	public void action(AuthenticationFlowContext context) {
		String enteredCode = context.getHttpRequest().getDecodedFormParameters().getFirst(SmsConstants.CODE);
		AuthenticationSessionModel authSession = context.getAuthenticationSession();
		String code = authSession.getAuthNote(SmsConstants.CODE);

		if (code == null) {
			refuse(context, AuthenticationFlowError.EXPIRED_CODE, "smsAuthCodeExpired");
		} else if (isExpired(authSession)) {
			clearCode(authSession);
			refuse(context, AuthenticationFlowError.EXPIRED_CODE, "smsAuthCodeExpired");
		} else if (matches(code, enteredCode)) {
			clearCode(authSession);
			context.success();
		} else {
			rejectCode(context);
		}
	}

	private void rejectCode(AuthenticationFlowContext context) {
		AuthenticationSessionModel authSession = context.getAuthenticationSession();
		context.getEvent().user(context.getUser()).error(Errors.INVALID_USER_CREDENTIALS);
		if (increment(authSession, SmsConstants.CODE_ATTEMPTS) >= MAX_ATTEMPTS) {
			clearCode(authSession);
			refuse(context, AuthenticationFlowError.INVALID_CREDENTIALS, "smsAuthTooManyAttempts");
			return;
		}
		context.failureChallenge(AuthenticationFlowError.INVALID_CREDENTIALS,
				codeForm(context, "smsAuthCodeInvalid"));
	}

	private static Response codeForm(AuthenticationFlowContext context, String error) {
		LoginFormsProvider form = context.form().setAttribute("realm", context.getRealm());
		return (error == null ? form : form.setError(error)).createForm(TPL_CODE);
	}

	private static void refuse(AuthenticationFlowContext context, AuthenticationFlowError error, String message) {
		Response.Status status = error == AuthenticationFlowError.INTERNAL_ERROR
				? Response.Status.INTERNAL_SERVER_ERROR
				: Response.Status.BAD_REQUEST;
		context.failureChallenge(error, context.form().setError(message).createErrorPage(status));
	}

	private static boolean matches(String expected, String entered) {
		return entered != null && MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
				entered.trim().getBytes(StandardCharsets.UTF_8));
	}

	private static boolean isExpired(AuthenticationSessionModel authSession) {
		String expiresAt = authSession.getAuthNote(SmsConstants.CODE_TTL);
		return expiresAt == null || Long.parseLong(expiresAt) < System.currentTimeMillis();
	}

	private static void clearCode(AuthenticationSessionModel authSession) {
		authSession.removeAuthNote(SmsConstants.CODE);
		authSession.removeAuthNote(SmsConstants.CODE_TTL);
	}

	private static int count(AuthenticationSessionModel authSession, String note) {
		String value = authSession.getAuthNote(note);
		return value == null ? 0 : Integer.parseInt(value);
	}

	private static int increment(AuthenticationSessionModel authSession, String note) {
		int value = count(authSession, note) + 1;
		authSession.setAuthNote(note, Integer.toString(value));
		return value;
	}

	@Override
	public boolean requiresUser() {
		return true;
	}

	@Override
	public boolean configuredFor(KeycloakSession session, RealmModel realm, UserModel user) {
		String mobileNumber = user.getFirstAttribute(MOBILE_NUMBER_FIELD);
		return mobileNumber != null && !mobileNumber.isBlank();
	}

	@Override
	public void setRequiredActions(KeycloakSession session, RealmModel realm, UserModel user) {
		// this will only work if you have the required action from here configured:
		// https://github.com/dasniko/keycloak-extensions-demo/tree/main/requiredaction
		// user.addRequiredAction("mobile-number-ra");
	}

	@Override
	public void close() {
	}

}
