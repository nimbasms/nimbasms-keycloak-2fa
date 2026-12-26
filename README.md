# Keycloak 2FA Nimba SMS Authenticator

Keycloak Authentication Provider implementation to get a 2nd-factor authentication with a OTP/code/token send via Nimba SMS.

# Build and Installation

```sh
mvn compile & mvn package
```

# Deployement - Your can download last release

```sh
cp -r ./target/*.jar /opt/keycloak/providers/
```

# Setup

    1 - Duplicate browser authenticator flow
    2 - In current flow add new step
    3 - In list select and add `Nimba SMS Authentication`
    4 - Now you can configure authenticator parameters : `Sender Name`, `Service Id`, `Secret Token`

# Security

- Set the execution to `Required`. Users without a `mobile_number` attribute are
  refused: fill it in before enabling the flow, and do not let users edit it freely.
- A code has at least 6 digits, works once and is revoked after 5 wrong attempts.
- Turn on `Realm settings > Security defenses > Brute force detection`: the limits
  above apply to one sign-in session, this one applies to the account.
- Keep `Simulation mode` off in production: it writes the codes to the server logs.

# Upgrading from 1.0

- `Simulation mode` was on by default and `Code length` was 4: check both in the
  existing configuration. Shorter lengths now produce 6 digits.
- Enter the `Secret Token` again if it was visible to other administrators.

# Credit
Nimba SMS