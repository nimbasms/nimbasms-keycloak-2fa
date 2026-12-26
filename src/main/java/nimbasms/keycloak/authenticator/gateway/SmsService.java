package nimbasms.keycloak.authenticator.gateway;

import java.io.IOException;

/**
 * @author Harouna Diallo, @hadpro24
 */
public interface SmsService {

	void send(String phoneNumber, String message) throws IOException, InterruptedException;

}
