package nimbasms.keycloak.authenticator;

import jakarta.ws.rs.core.MultivaluedHashMap;
import jakarta.ws.rs.core.Response;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.keycloak.authentication.AuthenticationFlowContext;
import org.keycloak.authentication.AuthenticationFlowError;
import org.keycloak.events.EventBuilder;
import org.keycloak.forms.login.LoginFormsProvider;
import org.keycloak.http.HttpRequest;
import org.keycloak.models.AuthenticatorConfigModel;
import org.keycloak.models.UserModel;
import org.keycloak.provider.ProviderConfigProperty;
import org.keycloak.sessions.AuthenticationSessionModel;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class SmsAuthenticatorTest {

	private final AuthenticationFlowContext context = mock(AuthenticationFlowContext.class, RETURNS_DEEP_STUBS);
	private final LoginFormsProvider form = mock(LoginFormsProvider.class, RETURNS_SELF);
	private final UserModel user = mock(UserModel.class);
	private final Map<String, String> notes = new HashMap<>();
	private final Map<String, String> config = new HashMap<>(Map.of("length", "4", "ttl", "300"));
	private final List<String> sent = new ArrayList<>();
	private final SmsAuthenticator authenticator = new SmsAuthenticator(c -> (phone, text) -> sent.add(text));

	@BeforeEach
	void setUp() throws Exception {
		AuthenticationSessionModel authSession = mock(AuthenticationSessionModel.class);
		when(authSession.getAuthNote(anyString())).thenAnswer(call -> notes.get(call.<String>getArgument(0)));
		doAnswer(call -> notes.put(call.getArgument(0), call.getArgument(1)))
				.when(authSession).setAuthNote(anyString(), anyString());
		doAnswer(call -> notes.remove(call.<String>getArgument(0))).when(authSession).removeAuthNote(anyString());
		AuthenticatorConfigModel model = new AuthenticatorConfigModel();
		model.setConfig(config);
		Properties messages = new Properties();
		messages.setProperty("smsAuthText", "%1$s");

		doReturn(authSession).when(context).getAuthenticationSession();
		doReturn(model).when(context).getAuthenticatorConfig();
		doReturn(user).when(context).getUser();
		doReturn(form).when(context).form();
		doReturn(mock(EventBuilder.class, RETURNS_SELF)).when(context).getEvent();
		when(context.getSession().theme().getTheme(any()).getMessages(any())).thenReturn(messages);
		doReturn(mock(Response.class)).when(form).createForm(anyString());
		doReturn(mock(Response.class)).when(form).createErrorPage(any());
		when(user.getFirstAttribute("mobile_number")).thenReturn("224620000000");
	}

	private void submit(String code) {
		HttpRequest request = mock(HttpRequest.class);
		MultivaluedHashMap<String, String> parameters = new MultivaluedHashMap<>();
		if (code != null) {
			parameters.putSingle(SmsConstants.CODE, code);
		}
		when(request.getDecodedFormParameters()).thenReturn(parameters);
		doReturn(request).when(context).getHttpRequest();
		authenticator.action(context);
	}

	@Test
	void codeHasAtLeastSixDigits() {
		authenticator.authenticate(context);
		assertTrue(sent.get(0).matches("\\d{6}"));
	}

	@Test
	void validCodeWorksOnce() {
		authenticator.authenticate(context);
		submit(sent.get(0));
		submit(sent.get(0));
		verify(context, times(1)).success();
	}

	@Test
	void missingCodeIsRejected() {
		authenticator.authenticate(context);
		submit(null);
		verify(context).failureChallenge(eq(AuthenticationFlowError.INVALID_CREDENTIALS), any());
	}

	@Test
	void codeIsRevokedAfterTooManyAttempts() {
		authenticator.authenticate(context);
		for (int i = 0; i < SmsAuthenticator.MAX_ATTEMPTS; i++) {
			submit("wrong");
		}
		submit(sent.get(0));
		authenticator.authenticate(context);
		verify(context, never()).success();
		assertEquals(1, sent.size());
	}

	@Test
	void reloadingThePageDoesNotSendAgainOrResetAttempts() {
		authenticator.authenticate(context);
		submit("wrong");
		authenticator.authenticate(context);
		assertEquals(1, sent.size());
		assertEquals("1", notes.get(SmsConstants.CODE_ATTEMPTS));
	}

	@Test
	void expiredCodeIsRefusedAndSendsAreLimited() {
		config.put("ttl", "-1");
		for (int i = 0; i <= SmsAuthenticator.MAX_SENDS; i++) {
			authenticator.authenticate(context);
		}
		assertEquals(SmsAuthenticator.MAX_SENDS, sent.size());
		submit(sent.get(sent.size() - 1));
		verify(context, never()).success();
	}

	@Test
	void sendingFailureIsReportedWithoutDetails() {
		new SmsAuthenticator(c -> (phone, text) -> {
			throw new IOException("internal detail");
		}).authenticate(context);
		verify(context).failureChallenge(eq(AuthenticationFlowError.INTERNAL_ERROR), any());
		verify(form).setError("smsAuthSmsNotSent");
		assertNull(notes.get(SmsConstants.CODE));
	}

	@Test
	void userWithoutMobileNumberCannotSkipTheStep() {
		when(user.getFirstAttribute("mobile_number")).thenReturn(" ");
		assertFalse(authenticator.configuredFor(null, null, user));
		assertFalse(new SmsAuthenticatorFactory().isUserSetupAllowed());
	}

	@Test
	void defaultsAreSafe() {
		Map<String, ProviderConfigProperty> properties = new HashMap<>();
		new SmsAuthenticatorFactory().getConfigProperties().forEach(p -> properties.put(p.getName(), p));
		assertEquals(false, properties.get(SmsConstants.SIMULATION_MODE).getDefaultValue());
		assertEquals("6", properties.get(SmsConstants.CODE_LENGTH).getDefaultValue());
		assertEquals(ProviderConfigProperty.PASSWORD, properties.get(SmsConstants.SECRET_TOKEN).getType());
		assertTrue(properties.get(SmsConstants.SECRET_TOKEN).isSecret());
	}
}
