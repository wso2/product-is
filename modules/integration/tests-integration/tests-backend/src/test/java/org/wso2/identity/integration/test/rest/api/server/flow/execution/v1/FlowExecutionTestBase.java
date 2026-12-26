/*
 * Copyright (c) 2025, WSO2 LLC. (http://www.wso2.com).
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
import org.apache.commons.codec.binary.Base64;
import org.apache.commons.lang3.StringUtils;
import org.apache.http.HttpHeaders;
import org.apache.http.HttpResponse;
import org.apache.http.NameValuePair;
import org.apache.http.client.entity.UrlEncodedFormEntity;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.client.utils.URLEncodedUtils;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.message.BasicNameValuePair;
import org.apache.http.util.EntityUtils;
import org.json.simple.JSONObject;
import org.json.simple.JSONValue;
import org.testng.Assert;
import org.testng.annotations.AfterClass;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.wso2.carbon.utils.multitenancy.MultitenantConstants;
import org.wso2.identity.integration.test.rest.api.server.application.management.v1.model.ApplicationModel;
import org.wso2.identity.integration.test.rest.api.server.application.management.v1.model.IdTokenConfiguration;
import org.wso2.identity.integration.test.rest.api.server.application.management.v1.model.InboundProtocols;
import org.wso2.identity.integration.test.rest.api.server.application.management.v1.model.OpenIDConnectConfiguration;
import org.wso2.identity.integration.test.rest.api.server.common.RESTAPIServerTestBase;
import org.wso2.identity.integration.test.rest.api.server.flow.execution.v1.model.FlowConfig;
import org.wso2.identity.integration.test.rest.api.server.flow.execution.v1.model.FlowExecutionRequest;
import org.wso2.identity.integration.test.rest.api.server.flow.management.v1.model.FlowRequest;
import org.wso2.identity.integration.test.restclients.FlowManagementClient;
import org.wso2.identity.integration.test.restclients.OAuth2RestClient;
import org.wso2.identity.integration.test.utils.OAuth2Constant;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * This class contains the test cases for Registration Execution API.
 */
public class FlowExecutionTestBase extends RESTAPIServerTestBase {

    protected static final String STATUS_INCOMPLETE = "INCOMPLETE";
    protected static final String STATUS_COMPLETE = "COMPLETE";
    protected static final String TYPE_VIEW = "VIEW";
    protected static final String TYPE_REDIRECTION = "REDIRECTION";
    protected static final String REGISTRATION_FLOW = "registration-flow.json";
    protected static final String PROFILE_UPDATE_FLOW = "profile-update-flow.json";
    protected static final String PROFILE_UPDATE_OTP_FLOW = "profile-update-otp-flow.json";
    protected static final String API_DEFINITION_NAME = "flow-execution.yaml";
    protected static final String USER_VERIFICATION_AUDIENCE = "urn:wso2:identity:flow:user-verification";
    protected static final String ID_TOKEN_TYPE = "urn:ietf:params:oauth:token-type:id_token";
    protected static final String TOKEN = "token";
    protected static final String TOKEN_TYPE = "tokenType";
    protected static final String FLOW_ID = "flowId";
    protected static final String API_VERSION = "v1";
    protected static final String API_PACKAGE_NAME = "org.wso2.carbon.identity.api.server.flow.execution.v1";
    protected static String swaggerDefinition;

    static {
        try {
            swaggerDefinition = getAPISwaggerDefinition(API_PACKAGE_NAME, API_DEFINITION_NAME);
        } catch (Exception e) {
            throw new RuntimeException("Unable to read the swagger definition " + API_DEFINITION_NAME + " from "
                    + API_PACKAGE_NAME, e);
        }
    }

    @AfterClass(alwaysRun = true)
    public void testConclude() throws Exception {

        super.conclude();
    }

    @BeforeMethod(alwaysRun = true)
    public void testInit() {

        requestBasePath = basePath;
    }

    @AfterMethod(alwaysRun = true)
    public void testFinish() {

        requestBasePath = StringUtils.EMPTY;
    }

    protected void addRegistrationFlow(FlowManagementClient client) throws Exception {

        String registrationFlowRequestJson = readResource(REGISTRATION_FLOW);
        FlowRequest flowRequest = new ObjectMapper()
                .readValue(registrationFlowRequestJson, FlowRequest.class);
        client.putFlow(flowRequest);
    }

    protected void addProfileUpdateFlow(FlowManagementClient client) throws Exception {

        String profileUpdateFlowRequestJson = readResource(PROFILE_UPDATE_FLOW);
        FlowRequest flowRequest = new ObjectMapper()
                .readValue(profileUpdateFlowRequestJson, FlowRequest.class);
        client.putFlow(flowRequest);
    }

    protected void addProfileUpdateOTPFlow(FlowManagementClient client) throws Exception {

        String profileUpdateOTPFlowRequestJson = readResource(PROFILE_UPDATE_OTP_FLOW);
        FlowRequest flowRequest = new ObjectMapper()
                .readValue(profileUpdateOTPFlowRequestJson, FlowRequest.class);
        client.putFlow(flowRequest);
    }

    protected void enableFlow(String flowType, FlowManagementClient client) throws Exception {

        FlowConfig flowConfigDTO = new FlowConfig();
        flowConfigDTO.setIsEnabled(true);
        if (FlowTypes.REGISTRATION.equals(flowType)) {
            Map<String, String> flowCompletionConfigs = new HashMap<>();
            flowCompletionConfigs.put("isEmailVerificationEnabled", "true");
            flowCompletionConfigs.put("isAccountLockOnCreationEnabled", "true");
            flowConfigDTO.setFlowCompletionConfigs(flowCompletionConfigs);
        }
        flowConfigDTO.setFlowType(flowType);
        client.updateFlowConfig(flowConfigDTO);
    }

    protected void disableFlow(String flowType, FlowManagementClient client) throws Exception {

        FlowConfig flowConfigDTO = new FlowConfig();
        flowConfigDTO.setIsEnabled(false);
        flowConfigDTO.setFlowType(flowType);
        client.updateFlowConfig(flowConfigDTO);
    }

    protected FlowExecutionRequest getUserVerificationRequest(String appId, String idToken) {

        FlowExecutionRequest flowExecutionRequest = new FlowExecutionRequest();
        flowExecutionRequest.setFlowType(FlowTypes.PROFILE_UPDATE);
        flowExecutionRequest.setApplicationId(appId);
        Map<String, String> inputs = new HashMap<>();
        inputs.put(TOKEN, idToken);
        inputs.put(TOKEN_TYPE, ID_TOKEN_TYPE);
        flowExecutionRequest.setInputs(inputs);
        return flowExecutionRequest;
    }

    protected static FlowExecutionRequest getHandoffFlowExecutionRequest(String flowId) {

        FlowExecutionRequest flowExecutionRequest = new FlowExecutionRequest();
        flowExecutionRequest.setFlowId(flowId);
        flowExecutionRequest.setActionId("");
        return flowExecutionRequest;
    }

    protected String createApplication(OAuth2RestClient client, String appName, List<String> idTokenAudience)
            throws Exception {

        ApplicationModel application = new ApplicationModel();
        application.setName(appName);
        OpenIDConnectConfiguration oidcConfig = new OpenIDConnectConfiguration();
        oidcConfig.setGrantTypes(Collections.singletonList(OAuth2Constant.OAUTH2_GRANT_TYPE_RESOURCE_OWNER));
        if (idTokenAudience != null) {
            oidcConfig.setIdToken(new IdTokenConfiguration().audience(idTokenAudience));
        }
        InboundProtocols inboundProtocols = new InboundProtocols();
        inboundProtocols.setOidc(oidcConfig);
        application.setInboundProtocolConfiguration(inboundProtocols);
        return client.createApplication(application);
    }

    protected String getIdToken(CloseableHttpClient httpClient, String clientId, String clientSecret, String username,
                                String password) throws Exception {

        HttpPost post = new HttpPost(getTokenEndpoint());
        post.addHeader(HttpHeaders.AUTHORIZATION, "Basic " +
                Base64.encodeBase64String((clientId + ":" + clientSecret).getBytes()).trim());
        post.addHeader(HttpHeaders.CONTENT_TYPE, "application/x-www-form-urlencoded");
        List<NameValuePair> params = new ArrayList<>();
        params.add(new BasicNameValuePair("grant_type", OAuth2Constant.OAUTH2_GRANT_TYPE_RESOURCE_OWNER));
        params.add(new BasicNameValuePair("username", username));
        params.add(new BasicNameValuePair("password", password));
        params.add(new BasicNameValuePair("scope", OAuth2Constant.OAUTH2_SCOPE_OPENID));
        post.setEntity(new UrlEncodedFormEntity(params));
        HttpResponse response = httpClient.execute(post);
        String responseStr = EntityUtils.toString(response.getEntity());
        JSONObject json = (JSONObject) JSONValue.parse(responseStr);
        Assert.assertNotNull(json.get(OAuth2Constant.ID_TOKEN), "Failed to get ID token: " + responseStr);
        return json.get(OAuth2Constant.ID_TOKEN).toString();
    }

    private String getTokenEndpoint() {

        if (MultitenantConstants.SUPER_TENANT_DOMAIN_NAME.equals(tenant)) {
            return serverURL + "oauth2/token";
        }
        return serverURL + "t/" + tenant + "/oauth2/token";
    }

    protected static String getQueryParam(String url, String paramName) throws Exception {

        List<NameValuePair> params = URLEncodedUtils.parse(new URI(url), StandardCharsets.UTF_8);
        for (NameValuePair param : params) {
            if (paramName.equals(param.getName())) {
                return param.getValue();
            }
        }
        return null;
    }

    protected static class FlowTypes {

        public static final String REGISTRATION = "REGISTRATION";
        public static final String PROFILE_UPDATE = "PROFILE_UPDATE";
    }
}
