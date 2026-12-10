/*
 * Copyright (c) 2026, WSO2 LLC. (http://www.wso2.com).
 *
 * WSO2 LLC. licenses this file to you under the Apache License,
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

package org.wso2.identity.integration.test.rest.api.server.branding.preference.management.v1;

import io.restassured.response.Response;
import org.apache.commons.lang3.StringUtils;
import org.apache.http.HttpHeaders;
import org.apache.http.HttpStatus;
import org.json.JSONObject;
import org.testng.Assert;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Factory;
import org.testng.annotations.Test;
import org.wso2.carbon.automation.engine.context.TestUserMode;
import org.wso2.identity.integration.test.restclients.OAuth2RestClient;
import org.wso2.identity.integration.test.restclients.OrgMgtRestClient;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.awaitility.Awaitility.await;
import static org.hamcrest.CoreMatchers.containsString;
import static org.hamcrest.CoreMatchers.equalTo;
import static org.hamcrest.core.IsNull.notNullValue;
import static org.hamcrest.core.IsNull.nullValue;
import static org.wso2.identity.integration.test.util.Utils.areJSONObjectsEqual;

/**
 * Tests for the happy paths of managing application level custom text using the Branding Preference Management
 * REST API. Covers adding, getting, updating and deleting the custom text of an application, and resolving it from
 * the application, the organization and the parent organization's shared application.
 */
public class AppCustomTextPreferenceManagementSuccessTest extends AppBrandingPreferenceManagementTestBase {

    private static final String ADD_APP_CUSTOM_TEXT_RESOURCE_FILE = "add-app-custom-text.json";
    private static final String UPDATE_APP_CUSTOM_TEXT_RESOURCE_FILE = "update-app-custom-text.json";
    private static final String ADD_ORG_CUSTOM_TEXT_RESOURCE_FILE = "add-custom-text.json";
    private static final String CUSTOM_TEXT_RESOLVE_PATH = "/branding-preference/text/resolve";
    private static final String APP_CUSTOM_TEXT_DELETE_ALL_QUERY_PARAMS = "?type=%s&name=%s";
    private static final String L1_ORG_NAME = "app-custom-text-l1-org";
    private static final String OTHER_APP_NAME = "app-custom-text-other-app";
    private static final long APP_SHARE_WAIT_SECONDS = 30L;

    private OrgMgtRestClient orgMgtRestClient;
    private String rootAppId;
    private String otherAppId;
    private String level1AppId;
    private String level1OrgId;

    @Factory(dataProvider = "restAPIUserConfigProvider")
    public AppCustomTextPreferenceManagementSuccessTest(TestUserMode userMode) throws Exception {

        super.init(userMode);
        this.context = isServer;
        this.authenticatingUserName = context.getContextTenant().getTenantAdmin().getUserName();
        this.authenticatingCredential = context.getContextTenant().getTenantAdmin().getPassword();
        this.tenant = context.getContextTenant().getDomain();
    }

    @DataProvider(name = "restAPIUserConfigProvider")
    public static Object[][] restAPIUserConfigProvider() {

        return new Object[][]{
                {TestUserMode.SUPER_TENANT_ADMIN},
                {TestUserMode.TENANT_ADMIN}
        };
    }

    @BeforeClass(alwaysRun = true)
    public void init() throws Exception {

        super.testInit(API_VERSION, swaggerDefinition, tenant);
        oAuth2RestClient = new OAuth2RestClient(serverURL, tenantInfo);
        orgMgtRestClient = new OrgMgtRestClient(context, tenantInfo, serverURL,
                new JSONObject(readResource("organization-self-service-apis.json")));

        // Create a child organization and an application shared with it.
        level1OrgId = orgMgtRestClient.addOrganization(L1_ORG_NAME);
        rootAppId = createTestApp();
        otherAppId = createTestApp(OTHER_APP_NAME);
        shareAppWithAllChildren(rootAppId);
        level1AppId = waitForSharedAppId(TEST_APP_NAME, level1OrgId);
    }

    @AfterClass(alwaysRun = true)
    public void testConclude() throws Exception {

        requestBasePath = basePath;
        try {
            // Remove any custom text left behind by a failed test.
            getResponseOfDelete(CUSTOM_TEXT_API_BASE_PATH +
                    String.format(APP_CUSTOM_TEXT_DELETE_ALL_QUERY_PARAMS, APPLICATION_TYPE, rootAppId));
            getResponseOfDelete(CUSTOM_TEXT_API_BASE_PATH +
                    String.format(APP_CUSTOM_TEXT_DELETE_ALL_QUERY_PARAMS, APPLICATION_TYPE, otherAppId));
            getResponseOfDelete(CUSTOM_TEXT_API_BASE_PATH);

            super.conclude();
            deleteTestApp(rootAppId);
            deleteTestApp(otherAppId);
            orgMgtRestClient.deleteOrganization(level1OrgId);
        } finally {
            oAuth2RestClient.closeHttpClient();
            orgMgtRestClient.closeHttpClient();
        }
    }

    @Test(description = "Add custom text for an application.")
    public void testAddAppCustomText() throws Exception {

        String body = readResource(ADD_APP_CUSTOM_TEXT_RESOURCE_FILE).replace(APP_ID_PLACEHOLDER, rootAppId);
        Response response = getResponseOfPost(CUSTOM_TEXT_API_BASE_PATH, body);

        response.then()
                .log().ifValidationFails()
                .assertThat()
                .statusCode(HttpStatus.SC_CREATED)
                .header(HttpHeaders.LOCATION, notNullValue())
                .header(HttpHeaders.LOCATION, containsString(String.format(TYPE_QUERY_PARAM, APPLICATION_TYPE)))
                .header(HttpHeaders.LOCATION, containsString(String.format(NAME_QUERY_PARAM, rootAppId)))
                .body("type", equalTo(APPLICATION_TYPE))
                .body("name", equalTo(rootAppId))
                .body("screen", equalTo(LOGIN_SCREEN))
                .body("locale", equalTo(DEFAULT_LOCALE));
        assertCustomTextPreference(ADD_APP_CUSTOM_TEXT_RESOURCE_FILE, response);
    }

    @Test(description = "Get the custom text of an application.",
            dependsOnMethods = {"testAddAppCustomText"})
    public void testGetAppCustomText() throws Exception {

        Response response = getAppCustomText(rootAppId);
        response.then()
                .log().ifValidationFails()
                .assertThat()
                .statusCode(HttpStatus.SC_OK)
                .body("type", equalTo(APPLICATION_TYPE))
                .body("name", equalTo(rootAppId))
                .body("screen", equalTo(LOGIN_SCREEN))
                .body("locale", equalTo(DEFAULT_LOCALE));
        assertCustomTextPreference(ADD_APP_CUSTOM_TEXT_RESOURCE_FILE, response);
    }

    @Test(description = "Update the custom text of an application.",
            dependsOnMethods = {"testGetAppCustomText"})
    public void testUpdateAppCustomText() throws Exception {

        String body = readResource(UPDATE_APP_CUSTOM_TEXT_RESOURCE_FILE).replace(APP_ID_PLACEHOLDER, rootAppId);
        Response response = getResponseOfPut(CUSTOM_TEXT_API_BASE_PATH, body);
        response.then()
                .log().ifValidationFails()
                .assertThat()
                .statusCode(HttpStatus.SC_OK)
                .body("type", equalTo(APPLICATION_TYPE))
                .body("name", equalTo(rootAppId));
        assertCustomTextPreference(UPDATE_APP_CUSTOM_TEXT_RESOURCE_FILE, response);

        response = getAppCustomText(rootAppId);
        response.then()
                .log().ifValidationFails()
                .assertThat()
                .statusCode(HttpStatus.SC_OK);
        assertCustomTextPreference(UPDATE_APP_CUSTOM_TEXT_RESOURCE_FILE, response);
    }

    @Test(description = "Resolve the custom text of an application that has both application and organization " +
            "custom text.", dependsOnMethods = {"testUpdateAppCustomText"})
    public void testResolveAppCustomTextFromApp() throws Exception {

        addOrgCustomText();

        Response response = resolveAppCustomText(rootAppId);
        response.then()
                .log().ifValidationFails()
                .assertThat()
                .statusCode(HttpStatus.SC_OK)
                .body("type", equalTo(APPLICATION_TYPE))
                .body("name", equalTo(rootAppId))
                .body("resolvedFrom.type", equalTo(APPLICATION_TYPE))
                .body("resolvedFrom.organization", equalTo(tenant))
                .body("resolvedFrom.application", equalTo(rootAppId));
        assertCustomTextPreference(UPDATE_APP_CUSTOM_TEXT_RESOURCE_FILE, response);
    }

    @Test(description = "Resolve the custom text of a shared application in a child organization from the parent " +
            "organization's application.", dependsOnMethods = {"testResolveAppCustomTextFromApp"})
    public void testResolveSharedAppCustomTextFromParentApp() throws Exception {

        requestBasePath = PATH_SEPARATOR + ORGANIZATION_PATH + level1OrgId + PATH_SEPARATOR + API_SERVER_BASE_PATH;
        Response response = getResponseOfGetWithOAuth2(CUSTOM_TEXT_RESOLVE_PATH + String.format(
                CUSTOM_TEXT_COMPONENT_WITH_QUERY_PARAM, APPLICATION_TYPE, level1AppId, LOGIN_SCREEN,
                DEFAULT_LOCALE), orgMgtRestClient.switchM2MToken(level1OrgId));
        response.then()
                .log().ifValidationFails()
                .assertThat()
                .statusCode(HttpStatus.SC_OK)
                .body("type", equalTo(APPLICATION_TYPE))
                .body("name", equalTo(level1AppId))
                .body("resolvedFrom.type", equalTo(APPLICATION_TYPE))
                .body("resolvedFrom.organization", equalTo(tenant))
                .body("resolvedFrom.application", equalTo(rootAppId));
        assertCustomTextPreference(UPDATE_APP_CUSTOM_TEXT_RESOURCE_FILE, response);
    }

    @Test(description = "Deleting all the custom text of the organization does not delete the application " +
            "custom text.", dependsOnMethods = {"testResolveSharedAppCustomTextFromParentApp"})
    public void testDeleteAllOrgCustomTextKeepsAppCustomText() throws Exception {

        Response response = getResponseOfDelete(CUSTOM_TEXT_API_BASE_PATH);
        response.then()
                .log().ifValidationFails()
                .assertThat()
                .statusCode(HttpStatus.SC_NO_CONTENT);

        response = getResponseOfGet(CUSTOM_TEXT_API_BASE_PATH + String.format(CUSTOM_TEXT_COMPONENT_WITH_QUERY_PARAM,
                ORGANIZATION_TYPE, tenant, LOGIN_SCREEN, DEFAULT_LOCALE));
        response.then()
                .log().ifValidationFails()
                .assertThat()
                .statusCode(HttpStatus.SC_NOT_FOUND);

        response = getAppCustomText(rootAppId);
        response.then()
                .log().ifValidationFails()
                .assertThat()
                .statusCode(HttpStatus.SC_OK)
                .body("type", equalTo(APPLICATION_TYPE))
                .body("name", equalTo(rootAppId));
        assertCustomTextPreference(UPDATE_APP_CUSTOM_TEXT_RESOURCE_FILE, response);
    }

    @Test(description = "Delete all the custom text of an application.",
            dependsOnMethods = {"testDeleteAllOrgCustomTextKeepsAppCustomText"})
    public void testDeleteAllAppCustomText() throws Exception {

        addOrgCustomText();
        // Add custom text for another application, which must not be deleted.
        Response response = getResponseOfPost(CUSTOM_TEXT_API_BASE_PATH,
                readResource(ADD_APP_CUSTOM_TEXT_RESOURCE_FILE).replace(APP_ID_PLACEHOLDER, otherAppId));
        response.then()
                .log().ifValidationFails()
                .assertThat()
                .statusCode(HttpStatus.SC_CREATED);

        response = getResponseOfDelete(CUSTOM_TEXT_API_BASE_PATH +
                String.format(APP_CUSTOM_TEXT_DELETE_ALL_QUERY_PARAMS, APPLICATION_TYPE, rootAppId));
        response.then()
                .log().ifValidationFails()
                .assertThat()
                .statusCode(HttpStatus.SC_NO_CONTENT);

        response = getAppCustomText(rootAppId);
        response.then()
                .log().ifValidationFails()
                .assertThat()
                .statusCode(HttpStatus.SC_NOT_FOUND)
                .body("code", equalTo("BPM-60006"));

        response = getAppCustomText(otherAppId);
        response.then()
                .log().ifValidationFails()
                .assertThat()
                .statusCode(HttpStatus.SC_OK)
                .body("type", equalTo(APPLICATION_TYPE))
                .body("name", equalTo(otherAppId));
        assertCustomTextPreference(ADD_APP_CUSTOM_TEXT_RESOURCE_FILE, response);
    }

    @Test(description = "Resolve the custom text of an application without application custom text.",
            dependsOnMethods = {"testDeleteAllAppCustomText"})
    public void testResolveAppCustomTextFallsBackToOrg() throws Exception {

        Response response = resolveAppCustomText(rootAppId);
        response.then()
                .log().ifValidationFails()
                .assertThat()
                .statusCode(HttpStatus.SC_OK)
                .body("type", equalTo(APPLICATION_TYPE))
                .body("name", equalTo(rootAppId))
                .body("resolvedFrom.type", equalTo(ORGANIZATION_TYPE))
                .body("resolvedFrom.organization", equalTo(tenant))
                .body("resolvedFrom.application", nullValue());
        assertCustomTextPreference(ADD_ORG_CUSTOM_TEXT_RESOURCE_FILE, response);
    }

    /**
     * Poll the child organization until the shared application is available there.
     *
     * @param appName Name of the application shared from the root organization.
     * @param orgId   ID of the child organization.
     * @return ID of the shared application in the child organization.
     */
    private String waitForSharedAppId(String appName, String orgId) throws Exception {

        String switchedM2MToken = orgMgtRestClient.switchM2MToken(orgId);
        AtomicReference<String> sharedAppId = new AtomicReference<>();
        await("shared application '" + appName + "' in organization: " + orgId)
                .atMost(APP_SHARE_WAIT_SECONDS, TimeUnit.SECONDS)
                .pollInterval(1, TimeUnit.SECONDS)
                .ignoreExceptions()
                .until(() -> {
                    String appId = oAuth2RestClient.getAppIdUsingAppNameInOrganization(appName, switchedM2MToken);
                    if (StringUtils.isBlank(appId)) {
                        return false;
                    }
                    sharedAppId.set(appId);
                    return true;
                });
        return sharedAppId.get();
    }

    private Response getAppCustomText(String appId) {

        return getResponseOfGet(CUSTOM_TEXT_API_BASE_PATH + String.format(CUSTOM_TEXT_COMPONENT_WITH_QUERY_PARAM,
                APPLICATION_TYPE, appId, LOGIN_SCREEN, DEFAULT_LOCALE));
    }

    private Response resolveAppCustomText(String appId) {

        return getResponseOfGet(CUSTOM_TEXT_RESOLVE_PATH + String.format(CUSTOM_TEXT_COMPONENT_WITH_QUERY_PARAM,
                APPLICATION_TYPE, appId, LOGIN_SCREEN, DEFAULT_LOCALE));
    }

    private void addOrgCustomText() throws Exception {

        Response response = getResponseOfPost(CUSTOM_TEXT_API_BASE_PATH,
                readResource(ADD_ORG_CUSTOM_TEXT_RESOURCE_FILE));
        response.then()
                .log().ifValidationFails()
                .assertThat()
                .statusCode(HttpStatus.SC_CREATED);
    }

    private void assertCustomTextPreference(String expectedResourceFile, Response response) throws Exception {

        String expectedBody = readResource(expectedResourceFile).replace(APP_ID_PLACEHOLDER, rootAppId);
        JSONObject expectedPreference = new JSONObject(expectedBody).getJSONObject("preference");
        JSONObject receivedPreference = new JSONObject(response.asString()).getJSONObject("preference");
        Assert.assertTrue(areJSONObjectsEqual(expectedPreference, receivedPreference),
                "The custom text preference in the response is incorrect.");
    }
}
