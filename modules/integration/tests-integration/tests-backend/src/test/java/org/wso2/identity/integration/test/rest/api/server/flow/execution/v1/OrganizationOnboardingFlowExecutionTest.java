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

package org.wso2.identity.integration.test.rest.api.server.flow.execution.v1;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import org.apache.http.HttpHeaders;
import org.apache.http.HttpStatus;
import org.json.JSONObject;
import org.json.simple.JSONArray;
import org.testng.Assert;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Factory;
import org.testng.annotations.Test;
import org.wso2.carbon.automation.engine.context.TestUserMode;
import org.wso2.identity.integration.test.rest.api.server.flow.execution.v1.model.FlowConfig;
import org.wso2.identity.integration.test.rest.api.server.flow.execution.v1.model.FlowExecutionRequest;
import org.wso2.identity.integration.test.rest.api.server.flow.execution.v1.model.FlowExecutionResponse;
import org.wso2.identity.integration.test.rest.api.server.flow.management.v1.model.FlowRequest;
import org.wso2.identity.integration.test.rest.api.server.flow.management.v1.model.Step;
import org.wso2.identity.integration.test.restclients.AuthenticatorRestClient;
import org.wso2.identity.integration.test.restclients.FlowExecutionClient;
import org.wso2.identity.integration.test.restclients.FlowManagementClient;
import org.wso2.identity.integration.test.restclients.OrgMgtRestClient;
import org.wso2.identity.integration.test.restclients.SCIM2RestClient;
import org.wso2.identity.integration.test.utils.UserUtil;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.wso2.identity.integration.test.rest.api.server.flow.execution.v1.FlowExecutionTestBase.FlowTypes.REGISTRATION;

/**
 * Test class for organization onboarding through the Flow Execution API.
 */
public class OrganizationOnboardingFlowExecutionTest extends FlowExecutionTestBase {

    private static final String ORGANIZATION_ONBOARDING_FLOW = "organization-onboarding-flow.json";
    private static final String AUTHORIZED_APIS = "organization-onboarding-authorized-apis.json";
    private static final String ACTION_ID = "button_org_submit";
    private static final String END_STEP_ID = "END";
    private static final String PROVISION_TARGET = "provisionTarget";
    private static final String NEW_ORGANIZATION = "NEW_ORGANIZATION";
    private static final String ORGANIZATION_ONBOARDING_EXECUTOR = "ProvisioningDispatchExecutor";
    private static final String USERNAME_CLAIM = "http://wso2.org/claims/username";
    private static final String EMAIL_CLAIM = "http://wso2.org/claims/emailaddress";
    private static final String GIVEN_NAME_CLAIM = "http://wso2.org/claims/givenname";
    private static final String LAST_NAME_CLAIM = "http://wso2.org/claims/lastname";
    private static final String PASSWORD_INPUT = "password";
    private static final String ORG_NAME_INPUT = "organizationName";
    private static final String ORG_HANDLE_INPUT = "organizationHandle";
    private static final String ORG_DESCRIPTION_INPUT = "organizationDescription";
    private static final String INDUSTRY_INPUT = "industry";
    private static final String REGION_INPUT = "region";
    private static final String USER_PASSWORD = "Wso2@1234";
    private static final String ORGANIZATION_API_PATH = "/organizations";
    private static final String ORGANIZATION_STATUS_ACTIVE = "ACTIVE";
    private static final String ORGANIZATION_TYPE_TENANT = "TENANT";

    private FlowExecutionClient flowExecutionClient;
    private FlowManagementClient flowManagementClient;
    private OrgMgtRestClient orgMgtRestClient;
    private SCIM2RestClient scim2RestClient;
    private AuthenticatorRestClient authenticatorRestClient;
    private String m2mToken;
    private final List<String> createdOrganizationIds = new ArrayList<>();
    private final List<String> createdUserIds = new ArrayList<>();

    @DataProvider(name = "restAPIUserConfigProvider")
    public static Object[][] restAPIUserConfigProvider() {

        return new Object[][]{
                {TestUserMode.SUPER_TENANT_ADMIN},
                {TestUserMode.TENANT_ADMIN}
        };
    }

    @Factory(dataProvider = "restAPIUserConfigProvider")
    public OrganizationOnboardingFlowExecutionTest(TestUserMode userMode) throws Exception {

        super.init(userMode);
        this.context = isServer;
        this.authenticatingUserName = context.getContextTenant().getTenantAdmin().getUserName();
        this.authenticatingCredential = context.getContextTenant().getTenantAdmin().getPassword();
        this.tenant = context.getContextTenant().getDomain();
    }

    @BeforeClass(alwaysRun = true)
    public void setupClass() throws Exception {

        super.testInit(API_VERSION, swaggerDefinition, tenantInfo.getDomain());
        flowExecutionClient = new FlowExecutionClient(serverURL, tenantInfo);
        flowManagementClient = new FlowManagementClient(serverURL, tenantInfo);
        scim2RestClient = new SCIM2RestClient(serverURL, tenantInfo);
        authenticatorRestClient = new AuthenticatorRestClient(serverURL, tenantInfo);
        orgMgtRestClient = new OrgMgtRestClient(isServer, tenantInfo, serverURL,
                new JSONObject(readResource(AUTHORIZED_APIS)));
        m2mToken = orgMgtRestClient.getM2MAccessToken();
        enableRegistrationFlow();
    }

    @AfterClass(alwaysRun = true)
    public void tearDownClass() throws Exception {

        requestBasePath = basePath;
        disableFlow(REGISTRATION, flowManagementClient);
        deleteUsers();
        deleteOrganizations();
        authenticatorRestClient.closeHttpClient();
        flowExecutionClient.closeHttpClient();
        flowManagementClient.closeHttpClient();
        scim2RestClient.closeHttpClient();
        orgMgtRestClient.closeHttpClient();
    }

    @Test
    public void testOnboardOrganizationInCurrentOrganization() throws Exception {

        String suffix = uniqueSuffix();
        String username = "onboarduser" + suffix;
        String organizationName = "Onboarding Org " + suffix;
        String organizationHandle = "onboard-" + suffix + ".com";
        String organizationDescription = "Onboarded through registration flow " + suffix;
        String industry = "Technology";

        Map<String, String> inputs = buildOnboardingInputs(username, organizationName, organizationHandle,
                organizationDescription, industry, "");
        inputs.put(GIVEN_NAME_CLAIM, "Onboard");
        inputs.put(LAST_NAME_CLAIM, "User");

        Object responseObj = executeOrganizationOnboardingFlow(null, inputs);
        Assert.assertTrue(responseObj instanceof FlowExecutionResponse,
                "Expected FlowExecutionResponse but got: " + responseObj);
        FlowExecutionResponse response = (FlowExecutionResponse) responseObj;
        Assert.assertEquals(response.getFlowStatus(), STATUS_COMPLETE);
        Assert.assertEquals(response.getType().toString(), TYPE_REDIRECTION);

        String organizationId = findOrganizationIdByName(organizationName);
        Assert.assertNotNull(organizationId, "Organization was not created through the onboarding flow.");
        createdOrganizationIds.add(organizationId);
        assertOrganizationDetails(organizationId, organizationName, organizationHandle, organizationDescription,
                industry);

        org.json.simple.JSONObject authenticationResponse = authenticatorRestClient.login(username, USER_PASSWORD);
        Assert.assertNotNull(authenticationResponse.get("token"),
                "Authentication failed for user provisioned in the current organization: " + username);
        createdUserIds.add(UserUtil.getUserId(username, context.getContextTenant()));
    }

    @Test
    public void testOnboardOrganizationInNewOrganization() throws Exception {

        String suffix = uniqueSuffix();
        String username = "neworguser" + suffix;
        String organizationName = "Onboarding Child Org " + suffix;
        String organizationHandle = "onboard-child-" + suffix + ".com";
        String organizationDescription = "Child organization onboarded through registration flow " + suffix;
        String industry = "Finance";

        Map<String, String> inputs = buildOnboardingInputs(username, organizationName, organizationHandle,
                organizationDescription, industry, "");
        inputs.put(GIVEN_NAME_CLAIM, "Child");
        inputs.put(LAST_NAME_CLAIM, "User");

        Object responseObj = executeOrganizationOnboardingFlow(NEW_ORGANIZATION, inputs);
        Assert.assertTrue(responseObj instanceof FlowExecutionResponse,
                "Expected FlowExecutionResponse but got: " + responseObj);
        FlowExecutionResponse response = (FlowExecutionResponse) responseObj;
        Assert.assertEquals(response.getFlowStatus(), STATUS_COMPLETE);
        Assert.assertEquals(response.getType().toString(), TYPE_REDIRECTION);

        String organizationId = findOrganizationIdByName(organizationName);
        Assert.assertNotNull(organizationId, "Organization was not created through the onboarding flow.");
        createdOrganizationIds.add(organizationId);
        assertOrganizationDetails(organizationId, organizationName, organizationHandle, organizationDescription,
                industry);

        String switchedM2MToken = orgMgtRestClient.switchM2MToken(organizationId);
        JsonObject searchRequest = new JsonObject();
        JsonArray schemas = new JsonArray();
        schemas.add("urn:ietf:params:scim:api:messages:2.0:SearchRequest");
        searchRequest.add("schemas", schemas);
        searchRequest.addProperty("filter", "userName eq " + username);
        org.json.simple.JSONObject searchResponse = scim2RestClient
                .searchSubOrgUser(searchRequest.toString(), switchedM2MToken);
        JSONArray resources = (JSONArray) searchResponse.get("Resources");
        Assert.assertNotNull(resources, "User was not provisioned inside the new organization: " + username);
        Assert.assertFalse(resources.isEmpty(), "User was not provisioned inside the new organization: " + username);
    }

    @Test
    public void testOnboardOrganizationWithoutHandleFallsBackToOrganizationId() throws Exception {

        String suffix = uniqueSuffix();
        String username = "nohandleuser" + suffix;
        String organizationName = "Onboarding No Handle Org " + suffix;
        String organizationDescription = "Organization onboarded without a handle " + suffix;
        String industry = "Retail";

        Map<String, String> inputs = buildOnboardingInputs(username, organizationName, null,
                organizationDescription, industry, null);

        Object responseObj = executeOrganizationOnboardingFlow(null, inputs);
        Assert.assertTrue(responseObj instanceof FlowExecutionResponse,
                "Expected FlowExecutionResponse but got: " + responseObj);
        FlowExecutionResponse response = (FlowExecutionResponse) responseObj;
        Assert.assertEquals(response.getFlowStatus(), STATUS_COMPLETE);

        String organizationId = findOrganizationIdByName(organizationName);
        Assert.assertNotNull(organizationId, "Organization was not created through the onboarding flow.");
        createdOrganizationIds.add(organizationId);
        assertOrganizationDetails(organizationId, organizationName, organizationId, organizationDescription,
                industry);
    }

    @Test
    public void testOnboardOrganizationRejectsReservedName() throws Exception {

        String suffix = uniqueSuffix();
        String username = "reserveduser" + suffix;
        String organizationHandle = "reserved-" + suffix + ".com";

        Map<String, String> inputs = buildOnboardingInputs(username, "super", organizationHandle,
                "Reserved organization name", "Technology", null);

        Object responseObj = executeOrganizationOnboardingFlow(null, inputs);
        assertValidationFailure(responseObj, "reserved");
    }

    @Test
    public void testOnboardOrganizationRejectsDuplicateHandle() throws Exception {

        String suffix = uniqueSuffix();
        String existingOrganizationName = "Existing Org " + suffix;
        String organizationHandle = "duplicate-" + suffix + ".com";
        createOrganization(existingOrganizationName, organizationHandle);

        String username = "duphandleuser" + suffix;
        String newOrganizationName = "Duplicate Handle Org " + suffix;
        Map<String, String> inputs = buildOnboardingInputs(username, newOrganizationName, organizationHandle,
                "Organization with duplicate handle", "Technology", null);

        Object responseObj = executeOrganizationOnboardingFlow(null, inputs);
        assertValidationFailure(responseObj, "already exists");
        Assert.assertNull(findOrganizationIdByName(newOrganizationName),
                "Organization should not be created when the handle is already in use.");
    }

    private void enableRegistrationFlow() throws Exception {

        FlowConfig flowConfig = new FlowConfig();
        flowConfig.setFlowType(REGISTRATION);
        flowConfig.setIsEnabled(true);
        Map<String, String> completionConfigs = new HashMap<>();
        completionConfigs.put("isEmailVerificationEnabled", "false");
        completionConfigs.put("isAccountLockOnCreationEnabled", "false");
        flowConfig.setFlowCompletionConfigs(completionConfigs);
        flowManagementClient.updateFlowConfig(flowConfig);
    }

    private void addOrganizationOnboardingFlow(String provisionTarget) throws Exception {

        FlowRequest flowRequest = new ObjectMapper()
                .readValue(readResource(ORGANIZATION_ONBOARDING_FLOW), FlowRequest.class);
        if (NEW_ORGANIZATION.equals(provisionTarget)) {
            for (Step step : flowRequest.getSteps()) {
                if (END_STEP_ID.equals(step.getId())) {
                    Assert.assertEquals(step.getData().getAction().getExecutor().getName(),
                            ORGANIZATION_ONBOARDING_EXECUTOR);
                    step.getData().getAction().getExecutor().setMeta(
                            Collections.singletonMap(PROVISION_TARGET, NEW_ORGANIZATION));
                }
            }
        }
        flowManagementClient.putFlow(flowRequest);
    }

    private Object executeOrganizationOnboardingFlow(String provisionTarget, Map<String, String> inputs)
            throws Exception {

        addOrganizationOnboardingFlow(provisionTarget);
        Object initiationResponseObj = flowExecutionClient.initiateFlowExecution(REGISTRATION);
        Assert.assertTrue(initiationResponseObj instanceof FlowExecutionResponse,
                "Expected FlowExecutionResponse when initiating flow but got: " + initiationResponseObj);
        FlowExecutionResponse initiationResponse = (FlowExecutionResponse) initiationResponseObj;
        Assert.assertNotNull(initiationResponse.getFlowId());
        Assert.assertEquals(initiationResponse.getFlowStatus(), STATUS_INCOMPLETE);
        Assert.assertEquals(initiationResponse.getType().toString(), TYPE_VIEW);

        FlowExecutionRequest flowExecutionRequest = new FlowExecutionRequest();
        flowExecutionRequest.setFlowId(initiationResponse.getFlowId());
        flowExecutionRequest.setFlowType(REGISTRATION);
        flowExecutionRequest.setActionId(ACTION_ID);
        flowExecutionRequest.setInputs(inputs);
        return flowExecutionClient.executeFlow(flowExecutionRequest);
    }

    private Map<String, String> buildOnboardingInputs(String username, String organizationName,
                                                       String organizationHandle, String organizationDescription,
                                                       String industry, String region) {

        Map<String, String> inputs = new HashMap<>();
        inputs.put(USERNAME_CLAIM, username);
        inputs.put(EMAIL_CLAIM, username + "@example.com");
        inputs.put(PASSWORD_INPUT, USER_PASSWORD);
        inputs.put(ORG_NAME_INPUT, organizationName);
        inputs.put(ORG_DESCRIPTION_INPUT, organizationDescription);
        if (organizationHandle != null) {
            inputs.put(ORG_HANDLE_INPUT, organizationHandle);
        }
        if (industry != null) {
            inputs.put(INDUSTRY_INPUT, industry);
        }
        if (region != null) {
            inputs.put(REGION_INPUT, region);
        }
        return inputs;
    }

    private void assertValidationFailure(Object responseObj, String expectedErrorPart) {

        Assert.assertTrue(responseObj instanceof FlowExecutionResponse,
                "Expected FlowExecutionResponse for validation failure but got: " + responseObj);
        FlowExecutionResponse response = (FlowExecutionResponse) responseObj;
        Assert.assertEquals(response.getFlowStatus(), STATUS_INCOMPLETE);
        Assert.assertNotNull(response.getData());
        Assert.assertNotNull(response.getData().getAdditionalData());
        Object error = response.getData().getAdditionalData().get("error");
        Assert.assertNotNull(error, "Validation failure response did not contain an error.");
        Assert.assertTrue(error.toString().toLowerCase().contains(expectedErrorPart.toLowerCase()),
                "Expected validation error to contain: " + expectedErrorPart + ", but was: " + error);
    }

    private void createOrganization(String organizationName, String organizationHandle) throws Exception {

        String body = String.format("{\"name\":\"%s\",\"orgHandle\":\"%s\"}", organizationName,
                organizationHandle);
        Response response = getResponseOfPostWithOAuth2(ORGANIZATION_API_PATH, body, m2mToken);
        response.then()
                .log().ifValidationFails()
                .assertThat()
                .statusCode(HttpStatus.SC_CREATED);
        String location = response.getHeader(HttpHeaders.LOCATION);
        Assert.assertNotNull(location, "Location header is missing in the organization creation response.");
        String organizationId = location.substring(location.lastIndexOf('/') + 1);
        Assert.assertNotNull(organizationId);
        createdOrganizationIds.add(organizationId);
    }

    private String findOrganizationIdByName(String organizationName) {

        Response response = given().auth().preemptive().oauth2(m2mToken)
                .contentType(ContentType.JSON)
                .queryParam("filter", "name co " + organizationName)
                .queryParam("limit", 10)
                .queryParam("recursive", false)
                .when()
                .get(ORGANIZATION_API_PATH);
        response.then()
                .log().ifValidationFails()
                .assertThat()
                .statusCode(HttpStatus.SC_OK);
        JsonObject responseBody = JsonParser.parseString(response.asString()).getAsJsonObject();
        if (!responseBody.has("organizations")) {
            return null;
        }
        JsonArray organizations = responseBody.getAsJsonArray("organizations");
        for (JsonElement organizationElement : organizations) {
            JsonObject organization = organizationElement.getAsJsonObject();
            if (organization.has("name") && organizationName.equals(organization.get("name").getAsString())) {
                return organization.get("id").getAsString();
            }
        }
        return null;
    }

    private void assertOrganizationDetails(String organizationId, String organizationName,
                                           String organizationHandle, String organizationDescription,
                                           String industry) {

        Response response = getResponseOfGetWithOAuth2(ORGANIZATION_API_PATH + "/" + organizationId, m2mToken);
        response.then()
                .log().ifValidationFails()
                .assertThat()
                .statusCode(HttpStatus.SC_OK);
        JsonObject organization = JsonParser.parseString(response.asString()).getAsJsonObject();
        Assert.assertEquals(organization.get("id").getAsString(), organizationId);
        Assert.assertEquals(organization.get("name").getAsString(), organizationName);
        Assert.assertEquals(organization.get("orgHandle").getAsString(), organizationHandle);
        Assert.assertEquals(organization.get("description").getAsString(), organizationDescription);
        Assert.assertEquals(organization.get("status").getAsString(), ORGANIZATION_STATUS_ACTIVE);
        Assert.assertEquals(organization.get("type").getAsString(), ORGANIZATION_TYPE_TENANT);
        Assert.assertEquals(getAttributeValue(organization, INDUSTRY_INPUT), industry);
        Assert.assertNull(getAttributeValue(organization, REGION_INPUT),
                "Blank custom organization attribute should not be stored.");
    }

    private String getAttributeValue(JsonObject organization, String attributeKey) {

        if (!organization.has("attributes")) {
            return null;
        }
        JsonArray attributes = organization.getAsJsonArray("attributes");
        for (JsonElement attributeElement : attributes) {
            JsonObject attribute = attributeElement.getAsJsonObject();
            if (attribute.has("key") && attributeKey.equals(attribute.get("key").getAsString())) {
                return attribute.get("value").getAsString();
            }
        }
        return null;
    }

    private void deleteUsers() throws Exception {

        for (String userId : createdUserIds) {
            if (userId != null) {
                scim2RestClient.deleteUser(userId);
            }
        }
    }

    private void deleteOrganizations() throws Exception {

        for (String organizationId : createdOrganizationIds) {
            if (organizationId != null) {
                Response response = getResponseOfDeleteWithOAuth2(ORGANIZATION_API_PATH + "/" + organizationId,
                        m2mToken);
                response.then()
                        .log().ifValidationFails()
                        .assertThat()
                        .statusCode(HttpStatus.SC_NO_CONTENT);
            }
        }
    }

    private static String uniqueSuffix() {

        return UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    }
}
