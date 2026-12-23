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

import com.icegreen.greenmail.util.GreenMailUtil;
import jakarta.mail.Message;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.json.simple.JSONArray;
import org.json.simple.JSONObject;
import org.testng.Assert;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Factory;
import org.testng.annotations.Test;
import org.wso2.carbon.automation.engine.context.TestUserMode;
import org.wso2.identity.integration.test.base.MockSMSProvider;
import org.wso2.identity.integration.test.rest.api.server.application.management.v1.model.OpenIDConnectConfiguration;
import org.wso2.identity.integration.test.rest.api.server.flow.execution.v1.model.FlowExecutionRequest;
import org.wso2.identity.integration.test.rest.api.server.flow.execution.v1.model.FlowExecutionResponse;
import org.wso2.identity.integration.test.rest.api.server.identity.governance.v1.dto.ConnectorsPatchReq;
import org.wso2.identity.integration.test.rest.api.server.identity.governance.v1.dto.PropertyReq;
import org.wso2.identity.integration.test.rest.api.server.notification.sender.v1.model.Properties;
import org.wso2.identity.integration.test.rest.api.server.notification.sender.v1.model.SMSSender;
import org.wso2.identity.integration.test.rest.api.user.common.model.Email;
import org.wso2.identity.integration.test.rest.api.user.common.model.UserObject;
import org.wso2.identity.integration.test.restclients.FlowExecutionClient;
import org.wso2.identity.integration.test.restclients.FlowManagementClient;
import org.wso2.identity.integration.test.restclients.IdentityGovernanceRestClient;
import org.wso2.identity.integration.test.restclients.NotificationSenderRestClient;
import org.wso2.identity.integration.test.restclients.OAuth2RestClient;
import org.wso2.identity.integration.test.restclients.SCIM2RestClient;
import org.wso2.identity.integration.test.util.Utils;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.wso2.identity.integration.test.rest.api.server.flow.execution.v1.FlowExecutionTestBase.FlowTypes.PROFILE_UPDATE;

/**
 * Test class for verifying the email address and mobile number with OTP within the profile update flow.
 */
public class ProfileUpdateFlowOTPVerificationTest extends FlowExecutionTestBase {

    private static final String EMAIL_MOBILE_ACTION_ID = "button_c4hy";
    private static final String EMAIL_OTP_ACTION_ID = "button_r9zu";
    private static final String SMS_OTP_ACTION_ID = "button_e8pv";
    private static final String USER = "ProfileUpdateOTPTestUser";
    private static final String USER_PASSWORD = "Wso2@test";
    private static final String USER_EMAIL = "profile.update.otp@example.com";
    private static final String UPDATED_USER_EMAIL = "profile.update.otp.updated@example.com";
    private static final String UPDATED_USER_MOBILE = "+94771234567";
    private static final String SECOND_UPDATED_USER_EMAIL = "profile.update.otp.second@example.com";
    private static final String SECOND_UPDATED_USER_MOBILE = "+94777654321";
    private static final String APP_NAME = "ProfileUpdateOTPFlowTestApp";
    private static final String OTP = "otp";
    private static final String WSO2_SCIM_SCHEMA = "urn:scim:wso2:schema";
    private static final String OTHER_SETTINGS_CATEGORY_ID = "T3RoZXIgU2V0dGluZ3M";
    private static final String USER_CLAIM_UPDATE_CONNECTOR_ID = "dXNlci1jbGFpbS11cGRhdGU";
    private static final String ENABLE_EMAIL_VERIFICATION_ON_UPDATE = "UserClaimUpdate.Email.EnableVerification";
    private static final String ENABLE_MOBILE_VERIFICATION_ON_UPDATE =
            "UserClaimUpdate.MobileNumber.EnableVerification";
    private static final String SMS_SENDER_REQUEST_FORMAT = "{\"content\": {{body}}, \"to\": {{mobile}} }";
    private FlowExecutionClient flowExecutionClient;
    private FlowManagementClient flowManagementClient;
    private OAuth2RestClient oAuth2RestClient;
    private SCIM2RestClient scim2RestClient;
    private IdentityGovernanceRestClient identityGovernanceRestClient;
    private NotificationSenderRestClient notificationSenderRestClient;
    private MockSMSProvider mockSMSProvider;
    private CloseableHttpClient httpClient;
    private String userId;
    private String appId;
    private String clientId;
    private String clientSecret;
    private String flowId;

    @DataProvider(name = "restAPIUserConfigProvider")
    public static Object[][] restAPIUserConfigProvider() {

        return new Object[][]{
                {TestUserMode.SUPER_TENANT_ADMIN},
                {TestUserMode.TENANT_ADMIN}
        };
    }

    @Factory(dataProvider = "restAPIUserConfigProvider")
    public ProfileUpdateFlowOTPVerificationTest(TestUserMode userMode) throws Exception {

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
        oAuth2RestClient = new OAuth2RestClient(serverURL, tenantInfo);
        scim2RestClient = new SCIM2RestClient(serverURL, tenantInfo);
        identityGovernanceRestClient = new IdentityGovernanceRestClient(serverURL, tenantInfo);
        notificationSenderRestClient = new NotificationSenderRestClient(serverURL, tenantInfo);
        httpClient = HttpClients.createDefault();

        UserObject user = new UserObject()
                .userName(USER)
                .password(USER_PASSWORD)
                .addEmail(new Email().value(USER_EMAIL));
        userId = scim2RestClient.createUser(user);

        appId = createApplication(oAuth2RestClient, APP_NAME,
                Collections.singletonList(USER_VERIFICATION_AUDIENCE));
        OpenIDConnectConfiguration oidcConfig = oAuth2RestClient.getOIDCInboundDetails(appId);
        clientId = oidcConfig.getClientId();
        clientSecret = oidcConfig.getClientSecret();

        enableFlow(PROFILE_UPDATE, flowManagementClient);
        addProfileUpdateOTPFlow(flowManagementClient);

        mockSMSProvider = new MockSMSProvider();
        mockSMSProvider.start();
        try {
            notificationSenderRestClient.deleteSMSProvider();
        } catch (Throwable ignored) {
            // Sender not present.
        }
        notificationSenderRestClient.createSMSProvider(buildSMSSender());
        updateVerificationOnUpdate(true);
    }

    @AfterClass(alwaysRun = true)
    public void tearDownClass() throws Exception {

        disableFlow(PROFILE_UPDATE, flowManagementClient);
        updateVerificationOnUpdate(false);
        try {
            notificationSenderRestClient.deleteSMSProvider();
        } catch (Throwable ignored) {
            // Sender not present.
        }
        mockSMSProvider.stop();
        oAuth2RestClient.deleteApplication(appId);
        scim2RestClient.deleteUser(userId);
        flowExecutionClient.closeHttpClient();
        flowManagementClient.closeHttpClient();
        oAuth2RestClient.closeHttpClient();
        scim2RestClient.closeHttpClient();
        identityGovernanceRestClient.closeHttpClient();
        notificationSenderRestClient.closeHttpClient();
        httpClient.close();
    }

    @Test
    public void initiateFlowWithUserVerification() throws Exception {

        initiateFlow();
    }

    @Test(dependsOnMethods = "initiateFlowWithUserVerification")
    public void executeFlowWithEmailOTP() throws Exception {

        executeEmailOTPStep(UPDATED_USER_EMAIL, UPDATED_USER_MOBILE);
    }

    @Test(dependsOnMethods = "executeFlowWithEmailOTP")
    public void executeFlowWithSMSOTP() throws Exception {

        executeSMSOTPStep(UPDATED_USER_MOBILE);
    }

    @Test(dependsOnMethods = "executeFlowWithSMSOTP")
    public void verifyUpdatedProfile() throws Exception {

        assertVerifiedProfile(UPDATED_USER_EMAIL, UPDATED_USER_MOBILE);
    }

    @Test(dependsOnMethods = "verifyUpdatedProfile")
    public void initiateFlowAgainWithUserVerification() throws Exception {

        initiateFlow();
    }

    @Test(dependsOnMethods = "initiateFlowAgainWithUserVerification")
    public void executeFlowAgainWithEmailOTP() throws Exception {

        executeEmailOTPStep(SECOND_UPDATED_USER_EMAIL, SECOND_UPDATED_USER_MOBILE);
    }

    @Test(dependsOnMethods = "executeFlowAgainWithEmailOTP")
    public void executeFlowAgainWithSMSOTP() throws Exception {

        executeSMSOTPStep(SECOND_UPDATED_USER_MOBILE);
    }

    @Test(dependsOnMethods = "executeFlowAgainWithSMSOTP")
    public void verifyProfileUpdatedAgain() throws Exception {

        assertVerifiedProfile(SECOND_UPDATED_USER_EMAIL, SECOND_UPDATED_USER_MOBILE);
    }

    private void initiateFlow() throws Exception {

        Object responseObj = flowExecutionClient.executeFlow(getUserVerificationRequest(appId,
                getIdToken(httpClient, clientId, clientSecret, USER, USER_PASSWORD)));
        Assert.assertTrue(responseObj instanceof FlowExecutionResponse);
        FlowExecutionResponse response = (FlowExecutionResponse) responseObj;
        Assert.assertNotNull(response.getData());
        String handoffFlowId = getQueryParam(response.getData().getRedirectURL(), FLOW_ID);
        Assert.assertNotNull(handoffFlowId);

        responseObj = flowExecutionClient.executeFlow(getHandoffFlowExecutionRequest(handoffFlowId));
        Assert.assertTrue(responseObj instanceof FlowExecutionResponse);
        response = (FlowExecutionResponse) responseObj;
        Assert.assertNotNull(response.getFlowId());
        flowId = response.getFlowId();
        Assert.assertEquals(response.getType().toString(), TYPE_VIEW);
    }

    private void executeEmailOTPStep(String email, String mobile) throws Exception {

        Utils.getMailServer().purgeEmailFromAllMailboxes();
        Object responseObj = flowExecutionClient.executeFlow(getEmailMobileUpdateRequest(email, mobile));
        Assert.assertTrue(responseObj instanceof FlowExecutionResponse);
        FlowExecutionResponse response = (FlowExecutionResponse) responseObj;
        Assert.assertEquals(response.getFlowStatus(), STATUS_INCOMPLETE);
        Assert.assertEquals(response.getType().toString(), TYPE_VIEW);

        String emailOTP = getOTPFromEmail();
        Assert.assertNotNull(emailOTP);
        responseObj = flowExecutionClient.executeFlow(getOTPVerificationRequest(EMAIL_OTP_ACTION_ID, emailOTP));
        Assert.assertTrue(responseObj instanceof FlowExecutionResponse);
        response = (FlowExecutionResponse) responseObj;
        Assert.assertEquals(response.getFlowStatus(), STATUS_INCOMPLETE);
        Assert.assertEquals(response.getType().toString(), TYPE_VIEW);
    }

    private void executeSMSOTPStep(String mobile) throws Exception {

        Assert.assertEquals(mockSMSProvider.getRecipient(), mobile);
        String smsOTP = mockSMSProvider.getOTP();
        Assert.assertNotNull(smsOTP);
        Object responseObj = flowExecutionClient.executeFlow(getOTPVerificationRequest(SMS_OTP_ACTION_ID, smsOTP));
        Assert.assertTrue(responseObj instanceof FlowExecutionResponse);
        FlowExecutionResponse response = (FlowExecutionResponse) responseObj;
        Assert.assertEquals(response.getFlowStatus(), STATUS_COMPLETE);
    }

    private void assertVerifiedProfile(String email, String mobile) throws Exception {

        JSONObject user = scim2RestClient.getUser(userId, null);
        Assert.assertNotNull(user.get("emails"));
        Assert.assertTrue(user.get("emails").toString().contains(email));
        Assert.assertEquals(getMobileNumber(user), mobile);

        JSONObject wso2Schema = (JSONObject) user.get(WSO2_SCIM_SCHEMA);
        Assert.assertNotNull(wso2Schema);
        Assert.assertTrue(Boolean.parseBoolean(String.valueOf(wso2Schema.get("emailVerified"))));
        Assert.assertTrue(Boolean.parseBoolean(String.valueOf(wso2Schema.get("phoneVerified"))));
    }

    private FlowExecutionRequest getEmailMobileUpdateRequest(String email, String mobile) {

        FlowExecutionRequest flowExecutionRequest = new FlowExecutionRequest();
        flowExecutionRequest.setFlowId(flowId);
        flowExecutionRequest.setFlowType(PROFILE_UPDATE);
        flowExecutionRequest.setActionId(EMAIL_MOBILE_ACTION_ID);
        Map<String, String> inputs = new HashMap<>();
        inputs.put("http://wso2.org/claims/emailaddress", email);
        inputs.put("http://wso2.org/claims/mobile", mobile);
        flowExecutionRequest.setInputs(inputs);
        return flowExecutionRequest;
    }

    private FlowExecutionRequest getOTPVerificationRequest(String actionId, String otp) {

        FlowExecutionRequest flowExecutionRequest = new FlowExecutionRequest();
        flowExecutionRequest.setFlowId(flowId);
        flowExecutionRequest.setFlowType(PROFILE_UPDATE);
        flowExecutionRequest.setActionId(actionId);
        Map<String, String> inputs = new HashMap<>();
        inputs.put(OTP, otp);
        flowExecutionRequest.setInputs(inputs);
        return flowExecutionRequest;
    }

    private String getOTPFromEmail() {

        Assert.assertTrue(Utils.getMailServer().waitForIncomingEmail(10000, 1));
        Message[] messages = Utils.getMailServer().getReceivedMessages();
        String body = GreenMailUtil.getBody(messages[0]).replaceAll("=\r?\n", "");
        Matcher matcher = Pattern.compile("\\s*<b>(\\d+)</b>").matcher(body);
        if (matcher.find()) {
            return matcher.group(1);
        }
        return null;
    }

    private static String getMobileNumber(JSONObject user) {

        JSONArray phoneNumbers = (JSONArray) user.get("phoneNumbers");
        if (phoneNumbers == null) {
            return null;
        }
        for (Object phoneNumber : phoneNumbers) {
            JSONObject phone = (JSONObject) phoneNumber;
            if ("mobile".equals(phone.get("type"))) {
                return (String) phone.get("value");
            }
        }
        return null;
    }

    private void updateVerificationOnUpdate(boolean enable) throws IOException {

        ConnectorsPatchReq connectorsPatchReq = new ConnectorsPatchReq();
        connectorsPatchReq.setOperation(ConnectorsPatchReq.OperationEnum.UPDATE);
        PropertyReq emailVerificationProperty = new PropertyReq();
        emailVerificationProperty.setName(ENABLE_EMAIL_VERIFICATION_ON_UPDATE);
        emailVerificationProperty.setValue(String.valueOf(enable));
        connectorsPatchReq.addProperties(emailVerificationProperty);
        PropertyReq mobileVerificationProperty = new PropertyReq();
        mobileVerificationProperty.setName(ENABLE_MOBILE_VERIFICATION_ON_UPDATE);
        mobileVerificationProperty.setValue(String.valueOf(enable));
        connectorsPatchReq.addProperties(mobileVerificationProperty);
        identityGovernanceRestClient.updateConnectors(OTHER_SETTINGS_CATEGORY_ID, USER_CLAIM_UPDATE_CONNECTOR_ID,
                connectorsPatchReq);
    }

    private SMSSender buildSMSSender() {

        SMSSender smsSender = new SMSSender();
        smsSender.setProvider(MockSMSProvider.SMS_SENDER_PROVIDER_TYPE);
        smsSender.setProviderURL(MockSMSProvider.SMS_SENDER_URL);
        smsSender.contentType(SMSSender.ContentTypeEnum.JSON);
        ArrayList<Properties> properties = new ArrayList<>();
        properties.add(new Properties().key("body").value(SMS_SENDER_REQUEST_FORMAT));
        smsSender.setProperties(properties);
        return smsSender;
    }
}
