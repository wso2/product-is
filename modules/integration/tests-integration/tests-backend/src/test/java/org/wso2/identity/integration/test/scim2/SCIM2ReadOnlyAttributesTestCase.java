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

package org.wso2.identity.integration.test.scim2;

import org.json.simple.JSONArray;
import org.json.simple.JSONObject;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Factory;
import org.testng.annotations.Test;
import org.wso2.carbon.automation.engine.context.TestUserMode;
import org.wso2.identity.integration.test.oauth2.OAuth2ServiceAbstractIntegrationTest;
import org.wso2.identity.integration.test.rest.api.server.application.management.v1.model.ApplicationResponseModel;
import org.wso2.identity.integration.test.rest.api.server.application.management.v1.model.OpenIDConnectConfiguration;
import org.wso2.identity.integration.test.rest.api.server.roles.v2.model.Permission;
import org.wso2.identity.integration.test.rest.api.user.common.model.Email;
import org.wso2.identity.integration.test.rest.api.user.common.model.Name;
import org.wso2.identity.integration.test.rest.api.user.common.model.PatchOperationRequestObject;
import org.wso2.identity.integration.test.rest.api.user.common.model.UserItemAddGroupobj;
import org.wso2.identity.integration.test.rest.api.user.common.model.UserObject;
import org.wso2.identity.integration.test.restclients.ClaimManagementRestClient;
import org.wso2.identity.integration.test.restclients.SCIM2RestClient;
import org.wso2.identity.integration.test.restclients.ServerConfigRestClient;
import org.wso2.identity.integration.test.utils.CarbonUtils;
import org.wso2.identity.integration.test.utils.OAuth2Constant;

import java.util.Arrays;
import java.util.Collections;

import javax.servlet.http.HttpServletResponse;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertNull;

/**
 * Test cases for enforcing the attribute profile read-only configurations on SCIM2 user updates.
 */
public class SCIM2ReadOnlyAttributesTestCase extends OAuth2ServiceAbstractIntegrationTest {

    private static final String USERNAME = "scim2ReadOnlyAttributesUser";
    private static final String PASSWORD = "Wso2@test123";
    private static final String EMAIL = "scim2ReadOnlyAttributesUser@wso2.com";
    private static final String GIVEN_NAME = "readOnly";
    private static final String FAMILY_NAME = "attributes";
    private static final String SCIM2_ME_API = "/scim2/Me";
    private static final String INTERNAL_LOGIN = "internal_login";
    private static final String INTERNAL_USER_MANAGEMENT_UPDATE = "internal_user_mgt_update";
    private static final String LOCAL_CLAIM_DIALECT = "local";
    private static final String NICK_NAME_CLAIM_ID = "aHR0cDovL3dzbzIub3JnL2NsYWltcy9uaWNrbmFtZQ";
    private static final String CORE_USER_SCHEMA = "urn:ietf:params:scim:schemas:core:2.0:User";
    private static final String WSO2_USER_SCHEMA = "urn:scim:wso2:schema";
    private static final String NICK_NAME = "nickName";
    private static final String DISPLAY_NAME = "displayName";
    private static final String PHONE_VERIFIED = "phoneVerified";
    private static final String MUTABILITY_ERROR = "mutability";
    private static final String ENFORCE_READ_ONLY_ATTRIBUTES_SETTING =
            "{\"scim2\":{\"enforceReadOnlyAttributes\":\"%s\"}}";

    private final TestUserMode userMode;

    private SCIM2RestClient scim2RestClient;
    private ClaimManagementRestClient claimManagementRestClient;
    private ServerConfigRestClient serverConfigRestClient;
    private String applicationId;
    private String userId;
    private String userAccessToken;
    private String nickNameClaim;

    @Factory(dataProvider = "testExecutionContextProvider")
    public SCIM2ReadOnlyAttributesTestCase(TestUserMode userMode) {

        this.userMode = userMode;
    }

    @DataProvider(name = "testExecutionContextProvider")
    public static Object[][] getTestExecutionContext() {

        return new Object[][]{
                {TestUserMode.SUPER_TENANT_ADMIN},
                {TestUserMode.TENANT_ADMIN}
        };
    }

    @BeforeClass(alwaysRun = true)
    public void testInit() throws Exception {

        super.init(userMode);
        scim2RestClient = new SCIM2RestClient(serverURL, tenantInfo);
        claimManagementRestClient = new ClaimManagementRestClient(serverURL, tenantInfo);
        serverConfigRestClient = new ServerConfigRestClient(serverURL, tenantInfo);

        ApplicationResponseModel application =
                addApplicationWithGrantType(OAuth2Constant.OAUTH2_GRANT_TYPE_RESOURCE_OWNER);
        applicationId = application.getId();
        OpenIDConnectConfiguration oidcConfig = getOIDCInboundDetailsOfApplication(applicationId);
        if (!CarbonUtils.isLegacyAuthzRuntimeEnabled()) {
            authorizeSystemAPIs(applicationId, Collections.singletonList(SCIM2_ME_API));
        }

        UserObject userInfo = new UserObject()
                .userName(USERNAME)
                .password(PASSWORD)
                .name(new Name().givenName(GIVEN_NAME).familyName(FAMILY_NAME))
                .addEmail(new Email().value(EMAIL));
        userId = scim2RestClient.createUser(userInfo);
        userAccessToken = requestAccessToken(oidcConfig.getClientId(), oidcConfig.getClientSecret(),
                getTenantQualifiedURL(OAuth2Constant.ACCESS_TOKEN_ENDPOINT, tenantInfo.getDomain()), USERNAME,
                PASSWORD, Arrays.asList(new Permission(INTERNAL_LOGIN),
                        new Permission(INTERNAL_USER_MANAGEMENT_UPDATE)));

        // Make the nickname read-only in both the Console and End-User profiles.
        JSONObject claim = claimManagementRestClient.getLocalClaim(NICK_NAME_CLAIM_ID);
        claim.remove("id");
        claim.remove("dialectURI");
        nickNameClaim = claim.toJSONString();
        JSONObject readOnlyProfile = new JSONObject();
        readOnlyProfile.put("readOnly", true);
        JSONObject profiles = new JSONObject();
        profiles.put("console", readOnlyProfile);
        profiles.put("endUser", readOnlyProfile);
        claim.put("profiles", profiles);
        claimManagementRestClient.updateClaim(LOCAL_CLAIM_DIALECT, NICK_NAME_CLAIM_ID, claim.toJSONString());

        setEnforceReadOnlyAttributes(false);
    }

    @AfterClass(alwaysRun = true)
    public void atEnd() throws Exception {

        setEnforceReadOnlyAttributes(false);
        claimManagementRestClient.updateClaim(LOCAL_CLAIM_DIALECT, NICK_NAME_CLAIM_ID, nickNameClaim);
        scim2RestClient.deleteUser(userId);
        deleteApp(applicationId);
        scim2RestClient.closeHttpClient();
        claimManagementRestClient.closeHttpClient();
        serverConfigRestClient.closeHttpClient();
        restClient.closeHttpClient();
    }

    @Test(description = "Update a read-only attribute when the read-only attributes are not enforced.")
    public void testUpdateReadOnlyAttributeWhenNotEnforced() throws Exception {

        scim2RestClient.updateUserAndReturnResponse(getReplaceRequest(NICK_NAME, "usersPatch"), userId);
        assertEquals(getAttribute(NICK_NAME), "usersPatch");

        scim2RestClient.updateUserMeWithToken(getReplaceRequest(NICK_NAME, "mePatch"), userAccessToken);
        assertEquals(getAttribute(NICK_NAME), "mePatch");

        scim2RestClient.replaceUserAndReturnResponse(getUser(NICK_NAME, "usersPut"), userId);
        assertEquals(getAttribute(NICK_NAME), "usersPut");

        scim2RestClient.replaceUserMeWithToken(getUser(NICK_NAME, "mePut"), userAccessToken);
        assertEquals(getAttribute(NICK_NAME), "mePut");
    }

    @Test(dependsOnMethods = "testUpdateReadOnlyAttributeWhenNotEnforced",
            description = "Update an editable attribute when the read-only attributes are not enforced.")
    public void testUpdateEditableAttributeWhenNotEnforced() throws Exception {

        scim2RestClient.updateUserAndReturnResponse(getReplaceRequest(DISPLAY_NAME, "usersPatch"), userId);
        assertEquals(getAttribute(DISPLAY_NAME), "usersPatch");

        scim2RestClient.updateUserMeWithToken(getReplaceRequest(DISPLAY_NAME, "mePatch"), userAccessToken);
        assertEquals(getAttribute(DISPLAY_NAME), "mePatch");
    }

    @Test(dependsOnMethods = "testUpdateEditableAttributeWhenNotEnforced",
            description = "Update an attribute blocked for /scim2/Me when the read-only attributes are not enforced.")
    public void testUpdateBlockedAttributeWhenNotEnforced() throws Exception {

        JSONObject response = scim2RestClient.updateUserMeWithToken(
                getReplaceRequest(WSO2_USER_SCHEMA + ":" + PHONE_VERIFIED, false), userAccessToken);
        assertError(response);

        response = scim2RestClient.replaceUserMeWithToken(getUser(PHONE_VERIFIED, false), userAccessToken);
        assertError(response);
        assertNull(getPhoneVerified());
    }

    @Test(dependsOnMethods = "testUpdateBlockedAttributeWhenNotEnforced",
            description = "Update a read-only attribute when the read-only attributes are enforced.")
    public void testUpdateReadOnlyAttributeWhenEnforced() throws Exception {

        setEnforceReadOnlyAttributes(true);

        JSONObject response =
                scim2RestClient.updateUserAndReturnResponse(getReplaceRequest(NICK_NAME, "usersPatch"), userId);
        assertError(response);

        response = scim2RestClient.updateUserMeWithToken(getReplaceRequest(NICK_NAME, "mePatch"), userAccessToken);
        assertError(response);

        // PUT requests ignore the read-only attributes and keep their existing values.
        response = scim2RestClient.replaceUserAndReturnResponse(getUser(NICK_NAME, "usersPut"), userId);
        assertEquals(response.get("id"), userId);
        assertEquals(getAttribute(NICK_NAME), "mePut");

        response = scim2RestClient.replaceUserMeWithToken(getUser(DISPLAY_NAME, "mePut"), userAccessToken);
        assertEquals(response.get("id"), userId);
        assertEquals(getAttribute(NICK_NAME), "mePut");
        assertEquals(getAttribute(DISPLAY_NAME), "mePut");
    }

    @Test(dependsOnMethods = "testUpdateReadOnlyAttributeWhenEnforced",
            description = "Update an editable attribute when the read-only attributes are enforced.")
    public void testUpdateEditableAttributeWhenEnforced() throws Exception {

        scim2RestClient.updateUserAndReturnResponse(getReplaceRequest(DISPLAY_NAME, "usersPatch"), userId);
        assertEquals(getAttribute(DISPLAY_NAME), "usersPatch");

        scim2RestClient.updateUserMeWithToken(getReplaceRequest(DISPLAY_NAME, "mePatch"), userAccessToken);
        assertEquals(getAttribute(DISPLAY_NAME), "mePatch");
    }

    @Test(dependsOnMethods = "testUpdateEditableAttributeWhenEnforced",
            description = "Update an attribute blocked for /scim2/Me when the read-only attributes are enforced.")
    public void testUpdateBlockedAttributeWhenEnforced() throws Exception {

        JSONObject response = scim2RestClient.updateUserMeWithToken(
                getReplaceRequest(WSO2_USER_SCHEMA + ":" + PHONE_VERIFIED, false), userAccessToken);
        assertError(response);

        response = scim2RestClient.replaceUserMeWithToken(getUser(PHONE_VERIFIED, false), userAccessToken);
        assertEquals(response.get("id"), userId);
        assertNull(getPhoneVerified());
    }

    private void setEnforceReadOnlyAttributes(boolean enforce) throws Exception {

        serverConfigRestClient.patchCompatibilitySettings(String.format(ENFORCE_READ_ONLY_ATTRIBUTES_SETTING, enforce));
    }

    private PatchOperationRequestObject getReplaceRequest(String path, Object value) {

        UserItemAddGroupobj userPatchOp = new UserItemAddGroupobj().op(UserItemAddGroupobj.OpEnum.REPLACE);
        userPatchOp.setPath(path);
        userPatchOp.setValue(value);
        return new PatchOperationRequestObject().addOperations(userPatchOp);
    }

    private String getUser(String attribute, Object value) {

        JSONObject name = new JSONObject();
        name.put("givenName", GIVEN_NAME);
        name.put("familyName", FAMILY_NAME);
        JSONObject email = new JSONObject();
        email.put("value", EMAIL);
        email.put("primary", true);
        JSONArray emails = new JSONArray();
        emails.add(email);
        JSONArray schemas = new JSONArray();
        schemas.add(CORE_USER_SCHEMA);
        schemas.add(WSO2_USER_SCHEMA);

        JSONObject user = new JSONObject();
        user.put("schemas", schemas);
        user.put("userName", USERNAME);
        user.put("name", name);
        user.put("emails", emails);
        if (PHONE_VERIFIED.equals(attribute)) {
            JSONObject wso2Schema = new JSONObject();
            wso2Schema.put(PHONE_VERIFIED, value);
            user.put(WSO2_USER_SCHEMA, wso2Schema);
        } else {
            user.put(attribute, value);
        }
        return user.toJSONString();
    }

    private Object getAttribute(String attribute) throws Exception {

        return scim2RestClient.getUser(userId, null).get(attribute);
    }

    private Object getPhoneVerified() throws Exception {

        JSONObject wso2Schema = (JSONObject) getAttribute(WSO2_USER_SCHEMA);
        return wso2Schema == null ? null : wso2Schema.get(PHONE_VERIFIED);
    }

    private void assertError(JSONObject response) {

        assertEquals(response.get("status").toString(), String.valueOf(HttpServletResponse.SC_BAD_REQUEST));
        assertEquals(response.get("scimType"), MUTABILITY_ERROR);
    }
}
