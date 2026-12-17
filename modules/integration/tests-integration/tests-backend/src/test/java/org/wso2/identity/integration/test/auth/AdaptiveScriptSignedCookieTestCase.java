/*
 * Copyright (c) 2026, Choreo Labs LLC. (https://www.choreolabs.com).
 *
 * Choreo Labs licenses this file to you under the Apache License,
 * Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */

package org.wso2.identity.integration.test.auth;

import org.apache.commons.io.IOUtils;
import org.apache.http.Header;
import org.apache.http.HttpResponse;
import org.apache.http.client.config.CookieSpecs;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.config.Lookup;
import org.apache.http.config.RegistryBuilder;
import org.apache.http.cookie.CookieSpecProvider;
import org.apache.http.impl.client.BasicCookieStore;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClientBuilder;
import org.apache.http.impl.cookie.RFC6265CookieSpecProvider;
import org.apache.http.util.EntityUtils;
import org.json.simple.JSONObject;
import org.json.simple.parser.JSONParser;
import org.testng.Assert;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;
import org.wso2.carbon.automation.engine.context.beans.Tenant;
import org.wso2.carbon.automation.engine.context.beans.User;
import org.wso2.identity.integration.test.oauth2.OAuth2ServiceAbstractIntegrationTest;
import org.wso2.identity.integration.test.rest.api.server.application.management.v1.model.ApplicationModel;
import org.wso2.identity.integration.test.rest.api.server.application.management.v1.model.AuthenticationSequence;
import org.wso2.identity.integration.test.rest.api.server.application.management.v1.model.AuthenticationStep;
import org.wso2.identity.integration.test.rest.api.server.application.management.v1.model.Authenticator;
import org.wso2.identity.integration.test.rest.api.server.application.management.v1.model.InboundProtocols;
import org.wso2.identity.integration.test.rest.api.server.application.management.v1.model.OpenIDConnectConfiguration;
import org.wso2.identity.integration.test.rest.api.server.tenant.management.v1.model.Owner;
import org.wso2.identity.integration.test.rest.api.server.tenant.management.v1.model.TenantModel;
import org.wso2.identity.integration.test.rest.api.user.common.model.Email;
import org.wso2.identity.integration.test.rest.api.user.common.model.UserObject;
import org.wso2.identity.integration.test.restclients.OAuth2RestClient;
import org.wso2.identity.integration.test.restclients.SCIM2RestClient;
import org.wso2.identity.integration.test.restclients.TenantMgtRestClient;
import org.wso2.identity.integration.test.utils.DataExtractUtil;
import org.wso2.identity.integration.test.utils.OAuth2Constant;

import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;

/**
 * Tests adaptive script setCookie with sign and encrypt in a new tenant, where the cookie context key store has not
 * been generated yet, and reads the cookie back with getCookieValue.
 */
public class AdaptiveScriptSignedCookieTestCase extends OAuth2ServiceAbstractIntegrationTest {

    private static final String TENANT_DOMAIN = "adaptivecookie.com";
    private static final String TENANT_ADMIN_USERNAME = "admin@adaptivecookie.com";
    private static final String TENANT_ADMIN_PASSWORD = "Admin@123";
    private static final String TENANT_ADMIN_TENANT_AWARE_USERNAME = "admin";
    private static final String TEST_USER_USERNAME = "cookieTestUser";
    private static final String TEST_USER_PASSWORD = "Cookie@User123";
    private static final String TEST_USER_EMAIL = "cookieTestUser@wso2.com";
    private static final String APPLICATION_NAME = "AdaptiveSignedCookieApp";
    private static final String SCRIPT_FILE = "AdaptiveScriptSignedCookieTestCase.js";
    private static final String TENANT_AUTHORIZE_URL =
            "https://localhost:9853/t/" + TENANT_DOMAIN + "/oauth2/authorize";
    private static final String SIGNED_COOKIE = "signedcookie";
    private static final String VERIFIED_COOKIE = "signedcookieverified";
    private static final String SIGNED_COOKIE_PLAIN_VALUE = "signed-cookie-value";
    private static final int MAX_REDIRECTS = 5;

    private TenantMgtRestClient tenantMgtRestClient;
    private OAuth2RestClient oAuth2RestClient;
    private SCIM2RestClient scim2RestClient;
    private CloseableHttpClient httpClient;
    private String applicationId;
    private String userId;
    private String clientId;

    @BeforeClass(alwaysRun = true)
    public void testInit() throws Exception {

        super.init();
        tenantMgtRestClient = new TenantMgtRestClient(serverURL, tenantInfo);
        addTenant();

        Tenant tenant = getTenantInfo();
        oAuth2RestClient = new OAuth2RestClient(serverURL, tenant);
        scim2RestClient = new SCIM2RestClient(serverURL, tenant);

        applicationId = oAuth2RestClient.createApplication(getApplicationModel());
        clientId = oAuth2RestClient.getOIDCInboundDetails(applicationId).getClientId();
        Assert.assertNotNull(clientId, "Client ID of the test application is null.");

        UserObject user = new UserObject();
        user.setUserName(TEST_USER_USERNAME);
        user.setPassword(TEST_USER_PASSWORD);
        user.addEmail(new Email().value(TEST_USER_EMAIL));
        userId = scim2RestClient.createUser(user);

        Lookup<CookieSpecProvider> cookieSpecRegistry = RegistryBuilder.<CookieSpecProvider>create()
                .register(CookieSpecs.DEFAULT, new RFC6265CookieSpecProvider())
                .build();
        httpClient = HttpClientBuilder.create()
                .setDefaultCookieStore(new BasicCookieStore())
                .setDefaultRequestConfig(RequestConfig.custom().setCookieSpec(CookieSpecs.DEFAULT).build())
                .setDefaultCookieSpecRegistry(cookieSpecRegistry)
                .disableRedirectHandling()
                .build();
    }

    @AfterClass(alwaysRun = true)
    public void testClear() throws Exception {

        if (userId != null) {
            scim2RestClient.deleteUser(userId);
        }
        if (applicationId != null) {
            oAuth2RestClient.deleteApplication(applicationId);
        }
        oAuth2RestClient.closeHttpClient();
        scim2RestClient.closeHttpClient();
        tenantMgtRestClient.closeHttpClient();
        httpClient.close();
    }

    @Test(description = "Login to an app whose adaptive script sets a signed and encrypted cookie in a new tenant. "
            + "This generates the tenant cookie context key store on first use.")
    public void testSignedAndEncryptedCookieIsSet() throws Exception {

        List<String> setCookieHeaders = login(false);
        String cookieValue = getCookieValue(setCookieHeaders, SIGNED_COOKIE);
        Assert.assertNotNull(cookieValue, "Signed and encrypted cookie '" + SIGNED_COOKIE + "' was not set by the "
                + "adaptive script. Set-Cookie headers: " + setCookieHeaders);

        JSONObject cookieJson = (JSONObject) new JSONParser().parse(
                new String(Base64.getMimeDecoder().decode(cookieValue), StandardCharsets.UTF_8));
        Assert.assertNotNull(cookieJson.get("signature"), "Cookie value is not signed: " + cookieJson);
        Assert.assertNotEquals(cookieJson.get("value"), SIGNED_COOKIE_PLAIN_VALUE,
                "Cookie value is not encrypted: " + cookieJson);
    }

    @Test(description = "Login again with the signed cookie and verify the adaptive script can decrypt it and "
            + "validate its signature.", dependsOnMethods = "testSignedAndEncryptedCookieIsSet")
    public void testSignedAndEncryptedCookieIsReadBack() throws Exception {

        List<String> setCookieHeaders = login(true);
        Assert.assertNotNull(getCookieValue(setCookieHeaders, VERIFIED_COOKIE), "Adaptive script could not decrypt "
                + "and validate the signed cookie. Set-Cookie headers: " + setCookieHeaders);
    }

    /**
     * Runs an authorization code login for the test user and collects the Set-Cookie headers set on the way.
     *
     * @param forceLogin Whether to send prompt=login so the script runs again with an existing session.
     * @return Set-Cookie header values returned during the login.
     * @throws Exception If the login flow fails.
     */
    private List<String> login(boolean forceLogin) throws Exception {

        String authorizeUrl = TENANT_AUTHORIZE_URL + "?response_type=code&client_id=" + clientId
                + "&redirect_uri=" + URLEncoder.encode(OAuth2Constant.CALLBACK_URL, StandardCharsets.UTF_8.name())
                + "&scope=openid" + (forceLogin ? "&prompt=login" : "");
        HttpResponse response = sendGetRequest(httpClient, authorizeUrl);
        String location = getLocation(response);
        String sessionDataKey = DataExtractUtil.getParamFromURIString(location, "sessionDataKey");
        Assert.assertNotNull(sessionDataKey, "sessionDataKey not found in the authorize redirect: " + location);

        List<String> setCookieHeaders = new ArrayList<>();
        response = sendLoginPostForCustomUsers(httpClient, sessionDataKey, TEST_USER_USERNAME, TEST_USER_PASSWORD,
                TENANT_DOMAIN);
        collectSetCookieHeaders(response, setCookieHeaders);
        location = getLocation(response);

        // Follow the redirects until the flow leaves the server for the callback or ends on a page.
        for (int i = 0; i < MAX_REDIRECTS && location != null && !location.startsWith(OAuth2Constant.CALLBACK_URL);
             i++) {
            response = sendGetRequest(httpClient, location);
            collectSetCookieHeaders(response, setCookieHeaders);
            Header locationHeader = response.getFirstHeader(OAuth2Constant.HTTP_RESPONSE_HEADER_LOCATION);
            location = locationHeader != null ? locationHeader.getValue() : null;
            EntityUtils.consume(response.getEntity());
        }
        return setCookieHeaders;
    }

    private String getLocation(HttpResponse response) throws Exception {

        Header locationHeader = response.getFirstHeader(OAuth2Constant.HTTP_RESPONSE_HEADER_LOCATION);
        EntityUtils.consume(response.getEntity());
        Assert.assertNotNull(locationHeader, "Location header not found. Status: " + response.getStatusLine());
        return locationHeader.getValue();
    }

    private void collectSetCookieHeaders(HttpResponse response, List<String> setCookieHeaders) {

        for (Header header : response.getHeaders("Set-Cookie")) {
            setCookieHeaders.add(header.getValue());
        }
    }

    private String getCookieValue(List<String> setCookieHeaders, String cookieName) {

        for (String header : setCookieHeaders) {
            String nameValue = header.split(";", 2)[0].trim();
            if (nameValue.startsWith(cookieName + "=")) {
                return nameValue.substring(cookieName.length() + 1);
            }
        }
        return null;
    }

    private void addTenant() throws Exception {

        Owner owner = new Owner();
        owner.setUsername(TENANT_ADMIN_TENANT_AWARE_USERNAME);
        owner.setPassword(TENANT_ADMIN_PASSWORD);
        owner.setEmail(TENANT_ADMIN_USERNAME);
        owner.setFirstname("FirstName");
        owner.setLastname("LastName");
        owner.setProvisioningMethod("inline-password");

        TenantModel tenantModel = new TenantModel();
        tenantModel.setDomain(TENANT_DOMAIN);
        tenantModel.addOwnersItem(owner);
        Assert.assertNotNull(tenantMgtRestClient.addTenant(tenantModel), "Tenant creation failed for "
                + TENANT_DOMAIN);
    }

    private Tenant getTenantInfo() {

        User tenantAdmin = new User();
        tenantAdmin.setUserName(TENANT_ADMIN_USERNAME);
        tenantAdmin.setPassword(TENANT_ADMIN_PASSWORD);

        Tenant tenant = new Tenant();
        tenant.setDomain(TENANT_DOMAIN);
        tenant.setContextUser(tenantAdmin);
        return tenant;
    }

    private ApplicationModel getApplicationModel() throws Exception {

        OpenIDConnectConfiguration oidcConfig = new OpenIDConnectConfiguration();
        oidcConfig.setGrantTypes(Collections.singletonList(OAuth2Constant.OAUTH2_GRANT_TYPE_AUTHORIZATION_CODE));
        oidcConfig.setCallbackURLs(Collections.singletonList(OAuth2Constant.CALLBACK_URL));

        InboundProtocols inboundProtocols = new InboundProtocols();
        inboundProtocols.setOidc(oidcConfig);

        AuthenticationStep step = new AuthenticationStep();
        step.setId(1);
        step.addOptionsItem(new Authenticator().idp("LOCAL").authenticator("BasicAuthenticator"));

        AuthenticationSequence authSequence = new AuthenticationSequence();
        authSequence.setType(AuthenticationSequence.TypeEnum.USER_DEFINED);
        authSequence.addStepsItem(step);
        authSequence.setSubjectStepId(1);
        authSequence.setAttributeStepId(1);
        authSequence.setScript(readScript());

        ApplicationModel application = new ApplicationModel();
        application.setName(APPLICATION_NAME);
        application.setInboundProtocolConfiguration(inboundProtocols);
        application.setAuthenticationSequence(authSequence);
        return application;
    }

    private String readScript() throws Exception {

        try (InputStream inputStream = getClass().getResourceAsStream(SCRIPT_FILE)) {
            Assert.assertNotNull(inputStream, "Adaptive script resource not found: " + SCRIPT_FILE);
            return IOUtils.toString(inputStream, StandardCharsets.UTF_8);
        }
    }
}
