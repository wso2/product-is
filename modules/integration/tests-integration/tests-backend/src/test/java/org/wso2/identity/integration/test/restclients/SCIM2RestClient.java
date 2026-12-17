/*
 * Copyright (c) 2023-2026, WSO2 LLC. (http://www.wso2.com).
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
package org.wso2.identity.integration.test.restclients;

import io.restassured.http.ContentType;
import org.apache.commons.codec.binary.Base64;
import org.apache.commons.lang3.StringUtils;
import org.apache.http.Header;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.message.BasicHeader;
import org.apache.http.util.EntityUtils;
import org.json.simple.JSONArray;
import org.json.simple.JSONObject;
import org.testng.Assert;
import org.wso2.carbon.automation.engine.context.beans.Tenant;
import org.wso2.carbon.utils.multitenancy.MultitenantConstants;
import org.wso2.identity.integration.test.rest.api.server.roles.v2.model.RoleV2;
import org.wso2.identity.integration.test.rest.api.user.common.model.GroupRequestObject;
import org.wso2.identity.integration.test.rest.api.user.common.model.PatchOperationRequestObject;
import org.wso2.identity.integration.test.rest.api.user.common.model.RoleRequestObject;
import org.wso2.identity.integration.test.rest.api.user.common.model.RoleSearchRequestObject;
import org.wso2.identity.integration.test.rest.api.user.common.model.UserObject;
import org.wso2.identity.integration.test.utils.OAuth2Constant;

import javax.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class SCIM2RestClient extends RestBaseClient {

    private static final String SCIM2_ME_ENDPOINT  = "scim2/Me";
    private static final String SCIM2_USERS_ENDPOINT = "scim2/Users";
    private static final String SCIM2_AGENTS_ENDPOINT = "scim2/Agents";
    private static final String AGENT_SCHEMA = "urn:scim:wso2:agent:schema";
    private static final String SCIM2_ROLES_ENDPOINT = "scim2/Roles";
    private static final String SCIM2_V2_ROLES_ENDPOINT = "scim2/v2/Roles";
    private static final String SCIM2_GROUPS_ENDPOINT = "scim2/Groups";
    private static final String AGENT_CREATE_REQUEST_FILE = "create-agent-request-body.json";
    private static final String DISPLAY_NAME_PLACEHOLDER = "DISPLAY_NAME";
    private static final String SCIM2_SEARCH_PATH = "/.search";
    public static final String SCHEMAS_ENDPOINT = "scim2/Schemas";
    private static final String SCIM_JSON_CONTENT_TYPE = "application/scim+json";
    private static final String ROLE_SEARCH_SCHEMA = "urn:ietf:params:scim:api:messages:2.0:SearchRequest";
    private static final String USER_ENTERPRISE_SCHEMA = "urn:ietf:params:scim:schemas:extension:enterprise:2.0:User";
    private static final String USER_SYSTEM_SCHEMA = "urn:scim:wso2:schema";
    private static final String SCIM_SCHEMA_EXTENSION_ENTERPRISE = "scimSchemaExtensionEnterprise";
    private static final String SCIM_SCHEMA_EXTENSION_SYSTEM = "scimSchemaExtensionSystem";
    private static final String DISPLAY_NAME_ATTRIBUTE = "displayName";
    private static final String AUDIENCE_VALUE_ATTRIBUTE = "audience.value";
    private static final String AUDIENCE_TYPE_ATTRIBUTE = "audience.type";
    private static final String ORGANIZATION_AUDIENCE_TYPE = "organization";
    private static final String ATTRIBUTES_PART = "?attributes=";
    private static final String EQ_OP = "eq";
    private static final String AND_OP = "and";
    private static final int TIMEOUT_MILLIS = 30000;
    private static final int POLLING_INTERVAL_MILLIS = 500;
    private final String serverUrl;
    private final String tenantDomain;
    private final String username;
    private final String password;

    public SCIM2RestClient(String serverUrl, Tenant tenantInfo) {

        this.serverUrl = serverUrl;
        this.tenantDomain = tenantInfo.getContextUser().getUserDomain();
        this.username = tenantInfo.getContextUser().getUserName();
        this.password = tenantInfo.getContextUser().getPassword();
    }

    /**
     * Create a user.
     *
     * @param userInfo object with user creation details.
     * @return Id of the created user.
     * @throws Exception If an error occurred while creating a group.
     */
    public String createUser(UserObject userInfo) throws Exception {

        String jsonRequest = toJSONString(userInfo);
        if (userInfo.getScimSchemaExtensionEnterprise() != null) {
            jsonRequest = jsonRequest.replace(SCIM_SCHEMA_EXTENSION_ENTERPRISE, USER_ENTERPRISE_SCHEMA);
        }
        if (userInfo.getScimSchemaExtensionSystem() != null) {
            jsonRequest = jsonRequest.replace(SCIM_SCHEMA_EXTENSION_SYSTEM, USER_SYSTEM_SCHEMA);
        }

        try (CloseableHttpResponse response = getResponseOfHttpPost(getUsersPath(), jsonRequest, getHeaders())) {
            Assert.assertEquals(response.getStatusLine().getStatusCode(), HttpServletResponse.SC_CREATED,
                    "User creation failed");
            JSONObject jsonResponse = getJSONObject(EntityUtils.toString(response.getEntity()));
            return jsonResponse.get("id").toString();
        }
    }

    /**
     * Create a user with raw JSON request.
     *
     * @param jsonRequest JSON string with user creation details.
     * @return Id of the created user.
     * @throws Exception If an error occurred while creating a user.
     */
    public String createUserWithRawJSON(String jsonRequest) throws Exception {

        try (CloseableHttpResponse response = getResponseOfHttpPost(getUsersPath(), jsonRequest, getHeaders())) {
            Assert.assertEquals(response.getStatusLine().getStatusCode(), HttpServletResponse.SC_CREATED,
                    "User creation failed");
            JSONObject jsonResponse = getJSONObject(EntityUtils.toString(response.getEntity()));
            return jsonResponse.get("id").toString();
        }
    }

    /**
     * Update a user with raw JSON PATCH request.
     *
     * @param jsonRequest JSON string with SCIM2 patch operations.
     * @param userId      Id of the user to update.
     * @return JSONObject of the HTTP response.
     * @throws Exception If an error occurred while updating the user.
     */
    public JSONObject patchUserWithRawJSON(String jsonRequest, String userId) throws Exception {

        String endPointUrl = getUsersPath() + PATH_SEPARATOR + userId;

        try (CloseableHttpResponse response = getResponseOfHttpPatch(endPointUrl, jsonRequest, getHeaders())) {
            Assert.assertEquals(response.getStatusLine().getStatusCode(), HttpServletResponse.SC_OK,
                    "User patch failed");
            return getJSONObject(EntityUtils.toString(response.getEntity()));
        }
    }

    /**
     * Create a user with bearer token.
     *
     * @param userInfo    Object with user creation details.
     * @param bearerToken Bearer token to be used in the request.
     * @return JSONObject of the HTTP response.
     */
    public JSONObject createUser(UserObject userInfo, String bearerToken) {

        String jsonRequest = toJSONString(userInfo);
        if (userInfo.getScimSchemaExtensionEnterprise() != null) {
            jsonRequest = jsonRequest.replace(SCIM_SCHEMA_EXTENSION_ENTERPRISE, USER_ENTERPRISE_SCHEMA);
        }
        if (userInfo.getScimSchemaExtensionSystem() != null) {
            jsonRequest = jsonRequest.replace(SCIM_SCHEMA_EXTENSION_SYSTEM, USER_SYSTEM_SCHEMA);
        }

        Header[] headers = (bearerToken != null) ? getHeadersWithBearerToken(bearerToken) : getHeaders();
        String usersPath = getUsersPath();
        try (CloseableHttpResponse response = getResponseOfHttpPost(usersPath, jsonRequest, headers)) {
            JSONObject jsonResponse = getJSONObject(EntityUtils.toString(response.getEntity()));
            JSONObject responseObject = new JSONObject();
            responseObject.put("statusCode", response.getStatusLine().getStatusCode());
            responseObject.put("body", jsonResponse);
            return responseObject;
        } catch (Exception e) {
            throw new RuntimeException("Error while creating the user.", e);
        }
    }

    /**
     * Create an agent.
     *
     * @param displayName Display name of the agent.
     * @param ownerId     Id of the user who owns the agent.
     * @return Id of the created agent.
     * @throws Exception If an error occurred while creating an agent.
     */
    public String createAgent(String displayName, String ownerId) throws Exception {

        JSONObject agentSchema = new JSONObject();
        agentSchema.put("DisplayName", displayName);
        agentSchema.put("IsUserServingAgent", false);
        agentSchema.put("Owner", ownerId + "@" + tenantDomain);

        JSONObject agentRequest = new JSONObject();
        agentRequest.put(AGENT_SCHEMA, agentSchema);

        try (CloseableHttpResponse response = getResponseOfHttpPost(getAgentsPath(), agentRequest.toJSONString(),
                getHeaders())) {
            Assert.assertEquals(response.getStatusLine().getStatusCode(), HttpServletResponse.SC_CREATED,
                    "Agent creation failed");
            JSONObject jsonResponse = getJSONObject(EntityUtils.toString(response.getEntity()));
            return jsonResponse.get("id").toString();
        }
    }

    /**
     * Create a user with an invalid request.
     *
     * @param userInfo Object with user creation details.
     * @throws Exception If an error occurred while creating a user.
     */
    public void createUserWithInvalidRequest(UserObject userInfo) throws Exception {

        String jsonRequest = toJSONString(userInfo);
        if (userInfo.getScimSchemaExtensionEnterprise() != null) {
            jsonRequest = jsonRequest.replace(SCIM_SCHEMA_EXTENSION_ENTERPRISE, USER_ENTERPRISE_SCHEMA);
        }
        if (userInfo.getScimSchemaExtensionSystem() != null) {
            jsonRequest = jsonRequest.replace(SCIM_SCHEMA_EXTENSION_SYSTEM, USER_SYSTEM_SCHEMA);
        }

        try (CloseableHttpResponse response = getResponseOfHttpPost(getUsersPath(), jsonRequest, getHeaders())) {
            Assert.assertEquals(response.getStatusLine().getStatusCode(), HttpServletResponse.SC_BAD_REQUEST,
                    "Expected user creation to fail with a bad request.");
        }
    }

    /**
     * Create a user inside an organization.
     *
     * @param userInfo         Object with user creation details.
     * @param switchedM2MToken Switched M2M token for the given organization.
     * @return ID of the created user.
     * @throws Exception If an error occurred while creating the user.
     */
    public String createSubOrgUser(UserObject userInfo, String switchedM2MToken) throws Exception {

        String jsonRequest = toJSONString(userInfo);
        if (userInfo.getScimSchemaExtensionEnterprise() != null) {
            jsonRequest = jsonRequest.replace(SCIM_SCHEMA_EXTENSION_ENTERPRISE, USER_ENTERPRISE_SCHEMA);
        }
        if (userInfo.getScimSchemaExtensionSystem() != null) {
            jsonRequest = jsonRequest.replace(SCIM_SCHEMA_EXTENSION_SYSTEM, USER_SYSTEM_SCHEMA);
        }

        try (CloseableHttpResponse response = getResponseOfHttpPost(getSubOrgUsersPath(), jsonRequest,
                getHeadersWithBearerToken(switchedM2MToken))) {
            Assert.assertEquals(response.getStatusLine().getStatusCode(), HttpServletResponse.SC_CREATED,
                    "User creation failed.");
            JSONObject jsonResponse = getJSONObject(EntityUtils.toString(response.getEntity()));
            return jsonResponse.get("id").toString();
        }
    }

    /**
     * Get the details of a user.
     *
     * @param userId    Id of the user.
     * @param attribute Requested user attributes.
     * @return JSONObject of the HTTP response.
     * @throws Exception If an error occurred while getting a user.
     */
    public JSONObject getUser(String userId, String attribute) throws Exception {

        String endPointUrl;
        if (StringUtils.isEmpty(attribute)) {
            endPointUrl = getUsersPath() + PATH_SEPARATOR + userId;
        } else {
            endPointUrl = getUsersPath() + PATH_SEPARATOR + userId + ATTRIBUTES_PART + attribute;
        }

        try (CloseableHttpResponse response = getResponseOfHttpGet(endPointUrl, getHeaders())) {
            return getJSONObject(EntityUtils.toString(response.getEntity()));
        }
    }

    /**
     * @deprecated Use {@link #getSubOrgUser(String, String, String)} instead.
     * Get the details of a user of a sub organization.
     *
     * @param userId           ID of the user.
     * @param switchedM2MToken Switched M2M token for the given organization.
     * @return JSONObject of the HTTP response.
     * @throws Exception If an error occurred while getting a user.
     */
    public JSONObject getSubOrgUser(String userId, String switchedM2MToken) throws Exception {

        return getSubOrgUser(userId, null, switchedM2MToken);
    }

    /**
     * Get the details of a user of a sub organization.
     *
     * @param userId           ID of the user.
     * @param attributes Requested user attributes.
     * @param switchedM2MToken Switched M2M token for the given organization.
     * @return JSONObject of the HTTP response.
     * @throws Exception If an error occurred while getting a user.
     */
    public JSONObject getSubOrgUser(String userId, String attributes, String switchedM2MToken) throws Exception {

        String endPointUrl;

        if (StringUtils.isEmpty(attributes)) {
            endPointUrl = getSubOrgUsersPath() + PATH_SEPARATOR + userId;
        } else {
            endPointUrl = getSubOrgUsersPath() + PATH_SEPARATOR + userId + ATTRIBUTES_PART + attributes;
        }

        try (CloseableHttpResponse response = getResponseOfHttpGet(endPointUrl,
                getHeadersWithBearerToken(switchedM2MToken))) {
            return getJSONObject(EntityUtils.toString(response.getEntity()));
        }
    }

    /**
     * Update the details of an existing user.
     *
     * @param patchUserInfo User patch request object.
     * @param userId        Id of the user.
     * @throws IOException If an error occurred while updating a user.
     */
    public void updateUser(PatchOperationRequestObject patchUserInfo, String userId) throws IOException {

        String jsonRequest = toJSONString(patchUserInfo);
        String endPointUrl = getUsersPath() + PATH_SEPARATOR + userId;

        try (CloseableHttpResponse response = getResponseOfHttpPatch(endPointUrl, jsonRequest, getHeaders())) {
            Assert.assertEquals(response.getStatusLine().getStatusCode(), HttpServletResponse.SC_OK,
                    "User update failed");
        }
    }

    /**
     * Update the details of an existing user.
     *
     * @param patchUserInfo User patch request object.
     * @param userId        Id of the user.
     * @return JSONObject of the Closaeable HTTP response.
     * @throws IOException If an error occurred while updating a user.
     */
    public JSONObject updateUserAndReturnResponse(PatchOperationRequestObject patchUserInfo, String userId) throws Exception {

        String jsonRequest = toJSONString(patchUserInfo);
        String endPointUrl = getUsersPath() + PATH_SEPARATOR + userId;

        try (CloseableHttpResponse response = getResponseOfHttpPatch(endPointUrl, jsonRequest, getHeaders())) {
            return getJSONObject(EntityUtils.toString(response.getEntity(), "UTF-8"));
        }
    }

    /**
     * Update the details of an existing user of a sub organization.
     *
     * @param patchUserInfo    User patch request object.
     * @param userId           ID of the user.
     * @param switchedM2MToken Switched M2M token for the given organization.
     * @return JSONObject of the HTTP response.
     * @throws IOException If an error occurred while updating a user.
     */
    public JSONObject updateSubOrgUser(PatchOperationRequestObject patchUserInfo, String userId, String switchedM2MToken)
            throws Exception {

        String jsonRequest = toJSONString(patchUserInfo);
        String endPointUrl = getSubOrgUsersPath() + PATH_SEPARATOR + userId;

        try (CloseableHttpResponse response = getResponseOfHttpPatch(endPointUrl, jsonRequest,
                getHeadersWithBearerToken(switchedM2MToken))) {
            return getJSONObject(EntityUtils.toString(response.getEntity()));
        }
    }

    /**
     * Update the details of an existing user.
     *
     * @param patchUserInfo User patch request object.
     * @param userId        Id of the user.
     * @return JSONObject of the Closaeable HTTP response.
     * @throws IOException If an error occurred while updating a user.
     */
    public JSONObject updateUserWithBearerToken(PatchOperationRequestObject patchUserInfo, String userId, String bearerToken) throws Exception {

        String jsonRequest = toJSONString(patchUserInfo);
        String endPointUrl = getUsersPath() + PATH_SEPARATOR + userId;

        try (CloseableHttpResponse response = getResponseOfHttpPatch(endPointUrl, jsonRequest, getHeadersWithBearerToken(bearerToken))) {
            return getJSONObject(EntityUtils.toString(response.getEntity(), "UTF-8"));
        }
    }

    /**
     * Update the details of an existing user.
     *
     * @param patchUserInfo User patch request object.
     * @param username      username of the user.
     * @param password      password of the user.
     * @return JSONObject of the Closaeable HTTP response.
     * @throws IOException If an error occurred while updating a user.
     * @deprecated Use {@link #updateUserMeWithToken(PatchOperationRequestObject, String)} with an OAuth2 bearer token
     *             instead. Basic authentication is no longer supported for the /scim2/Me endpoint.
     */
    @Deprecated
    public JSONObject updateUserMe(PatchOperationRequestObject patchUserInfo, String username, String password) throws Exception {

        String jsonRequest = toJSONString(patchUserInfo);
        String endPointUrl = getUsersMePath();

        try (CloseableHttpResponse response = getResponseOfHttpPatch(endPointUrl, jsonRequest, getHeadersForSCIMME(username, password))) {
            return getJSONObject(EntityUtils.toString(response.getEntity(), "UTF-8"));
        }
    }

    /**
     * Update the profile of the authenticated user via the /scim2/Me endpoint using an OAuth2 bearer token.
     *
     * @param patchUserInfo User patch request object.
     * @param bearerToken   OAuth2 bearer token identifying the user.
     * @return JSONObject of the HTTP response.
     * @throws Exception If an error occurred while updating the user.
     */
    public JSONObject updateUserMeWithToken(PatchOperationRequestObject patchUserInfo, String bearerToken)
            throws Exception {

        String jsonRequest = toJSONString(patchUserInfo);
        String endPointUrl = getUsersMePath();

        try (CloseableHttpResponse response = getResponseOfHttpPatch(endPointUrl, jsonRequest,
                getHeadersWithBearerToken(bearerToken))) {
            return getJSONObject(EntityUtils.toString(response.getEntity(), "UTF-8"));
        }
    }

    /**
     * Replace an existing user with a PUT request.
     *
     * @param jsonRequest JSON string of the user.
     * @param userId      Id of the user.
     * @return JSONObject of the HTTP response.
     * @throws Exception If an error occurred while replacing the user.
     */
    public JSONObject replaceUserAndReturnResponse(String jsonRequest, String userId) throws Exception {

        String endPointUrl = getUsersPath() + PATH_SEPARATOR + userId;

        try (CloseableHttpResponse response = getResponseOfHttpPut(endPointUrl, jsonRequest, getHeaders())) {
            return getJSONObject(EntityUtils.toString(response.getEntity(), "UTF-8"));
        }
    }

    /**
     * Replace the profile of the authenticated user via the /scim2/Me endpoint using an OAuth2 bearer token.
     *
     * @param jsonRequest JSON string of the user.
     * @param bearerToken OAuth2 bearer token identifying the user.
     * @return JSONObject of the HTTP response.
     * @throws Exception If an error occurred while replacing the user.
     */
    public JSONObject replaceUserMeWithToken(String jsonRequest, String bearerToken) throws Exception {

        try (CloseableHttpResponse response = getResponseOfHttpPut(getUsersMePath(), jsonRequest,
                getHeadersWithBearerToken(bearerToken))) {
            return getJSONObject(EntityUtils.toString(response.getEntity(), "UTF-8"));
        }
    }

    /**
     * Search a user and get requested attributes.
     *
     * @param userSearchReq Json String of user search request.
     * @return JSONObject of the user search response.
     * @throws Exception If an error occurred while getting a user.
     */
    public JSONObject searchUser(String userSearchReq) throws Exception {

        String endPointUrl = getUsersPath() + SCIM2_SEARCH_PATH;

        try (CloseableHttpResponse response = getResponseOfHttpPost(endPointUrl, userSearchReq, getHeaders())) {
            Assert.assertEquals(response.getStatusLine().getStatusCode(), HttpServletResponse.SC_OK,
                    "User search failed");
            return getJSONObject(EntityUtils.toString(response.getEntity()));
        }
    }

    /**
     * Search a user and get requested attributes of a sub organization.
     *
     * @param userSearchReq    Json String of user search request.
     * @param switchedM2MToken Switched M2M token for the given organization.
     * @return JSONObject of the user search response.
     * @throws Exception If an error occurred while getting a user.
     */
    public JSONObject searchSubOrgUser(String userSearchReq, String switchedM2MToken) throws Exception {

        String endPointUrl = getSubOrgUsersPath() + SCIM2_SEARCH_PATH;

        try (CloseableHttpResponse response = getResponseOfHttpPost(endPointUrl, userSearchReq,
                getHeadersWithBearerToken(switchedM2MToken))) {
            Assert.assertEquals(response.getStatusLine().getStatusCode(), HttpServletResponse.SC_OK,
                    "User search failed");
            return getJSONObject(EntityUtils.toString(response.getEntity()));
        }
    }

    /**
     * Delete an existing user.
     *
     * @param userId Id of the user.
     * @throws IOException If an error occurred while deleting a user.
     */
    public void deleteUser(String userId) throws IOException {

        String endPointUrl = getUsersPath() + PATH_SEPARATOR + userId;

        try (CloseableHttpResponse response = getResponseOfHttpDelete(endPointUrl, getHeaders())) {
            Assert.assertEquals(response.getStatusLine().getStatusCode(), HttpServletResponse.SC_NO_CONTENT,
                    "User deletion failed");
        }
    }

    /**
     * Attempt to delete a user and return the response status code.
     *
     * @param userId ID of the user.
     * @throws IOException If an error occurred while deleting a user.
     */
    public int attemptUserDelete(String userId) throws IOException {

        String endPointUrl = getUsersPath() + PATH_SEPARATOR + userId;

        try (CloseableHttpResponse response = getResponseOfHttpDelete(endPointUrl, getHeaders())) {
            return response.getStatusLine().getStatusCode();
        }
    }

    /**
     * Delete an existing user of an organization.
     *
     * @param userId           ID of the user.
     * @param switchedM2MToken Switched M2M token for the given organization.
     * @throws IOException If an error occurred while deleting the user.
     */
    public void deleteSubOrgUser(String userId, String switchedM2MToken) throws IOException {

        String endPointUrl = getSubOrgUsersPath() + PATH_SEPARATOR + userId;

        try (CloseableHttpResponse response = getResponseOfHttpDelete(endPointUrl,
                getHeadersWithBearerToken(switchedM2MToken))) {
            Assert.assertEquals(response.getStatusLine().getStatusCode(), HttpServletResponse.SC_NO_CONTENT,
                    "User deletion failed.");
        }
    }

    /**
     * Get the details of a user by filtering with the given filter.
     *
     * @param filter filter string.
     * @return JSONObject of the HTTP response.
     * @throws Exception If an error occurred while getting a user.
     */
    public JSONObject filterUsers(String filter) throws Exception {

        String endPointUrl = getUsersPath();
        if (StringUtils.isNotEmpty(filter)) {
            endPointUrl += "?filter=" + filter;
        }

        try (CloseableHttpResponse response = getResponseOfHttpGet(endPointUrl, getHeaders())) {
            return getJSONObject(EntityUtils.toString(response.getEntity()));
        }
    }

    /**
     * Add a new role.
     *
     * @param roleInfo Role request object.
     * @return Role id.
     * @throws Exception If an error occurred while adding a role.
     */
    public String addRole(RoleRequestObject roleInfo) throws Exception {

        String jsonRequest = toJSONString(roleInfo);

        try (CloseableHttpResponse response = getResponseOfHttpPost(getRolesPath(), jsonRequest, getHeaders())) {
            Assert.assertEquals(response.getStatusLine().getStatusCode(), HttpServletResponse.SC_CREATED,
                    roleInfo.getDisplayName() + " Role creation failed");
            JSONObject jsonResponse = getJSONObject(EntityUtils.toString(response.getEntity()));
            return jsonResponse.get("id").toString();
        }
    }

    /**
     * Attempt to add a new role and return the response status code without assertions.
     * If successfully created (201), returns the created role id as well.
     * If engaged with workflow (202), roleId will be null and the caller should approve the task and verify.
     *
     * @param roleInfo Role request object.
     * @return Response with status code and role id (if created).
     * @throws Exception If an error occurred while adding a role.
     */
    public RoleCreateResponse attemptRoleV2Creation(RoleRequestObject roleInfo) throws Exception {

        String jsonRequest = toJSONString(roleInfo);

        try (CloseableHttpResponse response = getResponseOfHttpPost(getRolesV2Path(), jsonRequest, getHeaders())) {
            int statusCode = response.getStatusLine().getStatusCode();
            String roleId = null;
            if (statusCode == HttpServletResponse.SC_CREATED) {
                JSONObject jsonResponse = getJSONObject(EntityUtils.toString(response.getEntity()));
                roleId = jsonResponse.get("id").toString();
            }
            return new RoleCreateResponse(statusCode, roleId);
        }
    }

    /**
     * Update an existing role.
     *
     * @param patchRoleInfo Role patch request object.
     * @param roleId        Role id.
     * @throws IOException If an error occurred while updating a role.
     */
    public void updateUserRole(PatchOperationRequestObject patchRoleInfo, String roleId) throws IOException {

        String jsonRequest = toJSONString(patchRoleInfo);
        String endPointUrl = getRolesPath() + PATH_SEPARATOR + roleId;

        try (CloseableHttpResponse response = getResponseOfHttpPatch(endPointUrl, jsonRequest, getHeaders())) {
            Assert.assertEquals(response.getStatusLine().getStatusCode(), HttpServletResponse.SC_OK,
                    "Role update failed");
        }
    }

    /**
     * Update an existing role of an organization.
     *
     * @param patchRoleInfo Role patch request object.
     * @param roleId        Role id.
     * @param accessToken   Authorized token to update the role in an organization.
     * @throws IOException If an error occurred while updating a role.
     */
    public void updateOrganizationUserRole(PatchOperationRequestObject patchRoleInfo, String roleId,
                                           String accessToken) throws IOException {

        String jsonRequest = toJSONString(patchRoleInfo);
        String endPointUrl = getSubOrgRolesV2Path() + PATH_SEPARATOR + roleId;

        try (CloseableHttpResponse response = getResponseOfHttpPatch(endPointUrl, jsonRequest,
                getHeadersWithBearerToken(accessToken))) {
            Assert.assertEquals(response.getStatusLine().getStatusCode(), HttpServletResponse.SC_OK,
                    "Role update failed");
        }
    }

    /**
     * Search and get the id of a role by the name.
     *
     * @param roleName Role name.
     * @return Role id.
     * @throws Exception If an error occurred while getting a role by name.
     */
    public String getRoleIdByName(String roleName) throws Exception {

        RoleSearchRequestObject roleSearchObj = new RoleSearchRequestObject();
        roleSearchObj.addSchemas(ROLE_SEARCH_SCHEMA);

        String filterString = DISPLAY_NAME_ATTRIBUTE + " " + EQ_OP + " " + roleName;
        roleSearchObj.setFilter(filterString);

        String jsonRequest = toJSONString(roleSearchObj);

        try (CloseableHttpResponse response = getResponseOfHttpPost(getRolesPath() + SCIM2_SEARCH_PATH,
                jsonRequest, getHeaders())) {
            Assert.assertEquals(response.getStatusLine().getStatusCode(), HttpServletResponse.SC_OK,
                    "Role search failed");
            JSONObject jsonResponse = getJSONObject(EntityUtils.toString(response.getEntity()));
            JSONObject searchResult = (JSONObject) ((JSONArray) jsonResponse.get("Resources")).get(0);

            return searchResult.get("id").toString();
        }
    }

    /**
     * Get the id of the organization-audience role with the given name. Unlike {@link #getRoleIdByName(String)},
     * this ignores application-audience roles that share the name, so it always resolves the role that is assigned
     * to the organization's users (e.g. the tenant admin's "admin" role).
     *
     * @param roleName Role name.
     * @return Role id.
     * @throws Exception If an error occurred while searching the roles.
     */
    public String getOrganizationRoleIdByName(String roleName) throws Exception {

        JSONArray roles = searchV2Roles(DISPLAY_NAME_ATTRIBUTE + " " + EQ_OP + " " + roleName + " " + AND_OP + " "
                + AUDIENCE_TYPE_ATTRIBUTE + " " + EQ_OP + " " + ORGANIZATION_AUDIENCE_TYPE);
        Assert.assertEquals(roles.size(), 1, "Expected exactly one organization role named '" + roleName
                + "'. Roles with that name: " + describeRolesByName(roleName));
        return ((JSONObject) roles.get(0)).get("id").toString();
    }

    /**
     * Describe every role with the given name, in any audience, as "id (audience type: audience display)" entries.
     * Used in assertion messages to show which role a lookup could have picked.
     *
     * @param roleName Role name.
     * @return Description of the matching roles.
     * @throws Exception If an error occurred while searching the roles.
     */
    public String describeRolesByName(String roleName) throws Exception {

        List<String> descriptions = new ArrayList<>();
        for (Object role : searchV2Roles(DISPLAY_NAME_ATTRIBUTE + " " + EQ_OP + " " + roleName)) {
            JSONObject roleJson = (JSONObject) role;
            JSONObject audience = (JSONObject) roleJson.get("audience");
            descriptions.add(roleJson.get("id") + " (" + (audience == null ? "no audience"
                    : audience.get("type") + ": " + audience.get("display")) + ")");
        }
        return descriptions.toString();
    }

    private JSONArray searchV2Roles(String filter) throws Exception {

        RoleSearchRequestObject roleSearchObj = new RoleSearchRequestObject();
        roleSearchObj.addSchemas(ROLE_SEARCH_SCHEMA);
        roleSearchObj.setFilter(filter);

        try (CloseableHttpResponse response = getResponseOfHttpPost(getRolesV2Path() + SCIM2_SEARCH_PATH,
                toJSONString(roleSearchObj), getHeaders())) {
            Assert.assertEquals(response.getStatusLine().getStatusCode(), HttpServletResponse.SC_OK,
                    "Role search failed");
            JSONArray resources = (JSONArray) getJSONObject(EntityUtils.toString(response.getEntity()))
                    .get("Resources");
            return resources == null ? new JSONArray() : resources;
        }
    }

    /**
     * Delete an existing role.
     *
     * @param roleId Role id.
     * @throws IOException If an error occurred while deleting a role.
     */
    public void deleteRole(String roleId) throws IOException {

        String endPointUrl = getRolesPath() + PATH_SEPARATOR + roleId;

        try (CloseableHttpResponse response = getResponseOfHttpDelete(endPointUrl, getHeaders())) {
            Assert.assertEquals(response.getStatusLine().getStatusCode(), HttpServletResponse.SC_NO_CONTENT,
                    "Role deletion failed");
        }
    }

    /**
     * Attempt to delete an existing role and return the response status code.
     *
     * @param roleId Role id.
     * @return Response status code.
     * @throws IOException If an error occurred while deleting a role.
     */
    public int attemptRoleV2Delete(String roleId) throws IOException {

        String endPointUrl = getRolesV2Path() + PATH_SEPARATOR + roleId;

        try (CloseableHttpResponse response = getResponseOfHttpDelete(endPointUrl, getHeaders())) {
            return response.getStatusLine().getStatusCode();
        }
    }

    /**
     * Attempt to update users of a role (SCIM2 v2 Roles endpoint) and return the response status code.
     *
     * @param roleId        Role id.
     * @param patchRoleInfo Role patch request object.
     * @return Response status code.
     * @throws IOException If an error occurred while updating users of a role.
     */
    public int attemptUpdateUsersOfRoleV2(String roleId, PatchOperationRequestObject patchRoleInfo) throws IOException {

        String jsonRequest = toJSONString(patchRoleInfo);
        String endPointUrl = getRolesV2Path() + PATH_SEPARATOR + roleId;

        try (CloseableHttpResponse response = getResponseOfHttpPatch(endPointUrl, jsonRequest, getHeaders())) {
            return response.getStatusLine().getStatusCode();
        }
    }

    /**
     * Get role by id and return the raw JSON body.
     *
     * @param roleId Role id.
     * @return JSONObject of the HTTP response body.
     * @throws Exception If an error occurred while getting the role.
     */
    public JSONObject getRole(String roleId) throws Exception {

        String endPointUrl = getRolesPath() + PATH_SEPARATOR + roleId;

        try (CloseableHttpResponse response = getResponseOfHttpGet(endPointUrl, getHeaders())) {
            return getJSONObject(EntityUtils.toString(response.getEntity()));
        }
    }

    /**
     * Attempt to get a role and return the status code without parsing/validations.
     *
     * @param roleId Role id.
     * @return HTTP status code.
     * @throws IOException If an error occurred while invoking the GET request.
     */
    public int attemptGetRoleV2(String roleId) throws IOException {

        String endPointUrl = getRolesV2Path() + PATH_SEPARATOR + roleId;

        try (CloseableHttpResponse response = getResponseOfHttpGet(endPointUrl, getHeaders())) {
            return response.getStatusLine().getStatusCode();
        }
    }

    /**
     * Response object for role creation attempts.
     */
    public static class RoleCreateResponse {

        private final int statusCode;
        private final String roleId;

        public RoleCreateResponse(int statusCode, String roleId) {

            this.statusCode = statusCode;
            this.roleId = roleId;
        }

        public int getStatusCode() {

            return statusCode;
        }

        public String getRoleId() {

            return roleId;
        }
    }

    /**
     * Add a new role in v2.
     *
     * @param role Role request object.
     * @return Role id.
     * @throws IOException If an error occurred while adding a role.
     */
    public String addV2Role(RoleV2 role) throws IOException {

        String jsonRequest = toJSONString(role);
        try (CloseableHttpResponse response = getResponseOfHttpPost(getRolesV2Path(), jsonRequest,
                getHeaders())) {
            String[] locationElements = response.getHeaders(LOCATION_HEADER)[0].toString().split(PATH_SEPARATOR);
            return locationElements[locationElements.length - 1];
        }
    }

    /**
     * Create a V2 role in the organization.
     *
     * @param role an instance of RoleV2.
     * @param accessToken Authorized token to create V2 roles in an organization.
     * @return the role ID.
     * @throws IOException throws if an error occurs while creating the role.
     */
    public String addOrganizationV2Roles(RoleV2 role, String accessToken) throws IOException {

        String jsonRequest = toJSONString(role);
        try (CloseableHttpResponse response = getResponseOfHttpPost(getSubOrgRolesV2Path(), jsonRequest,
                getHeadersWithBearerToken(accessToken))) {
            if (response.getStatusLine().getStatusCode() == 201) {
                String[] locationElements = response.getHeaders(LOCATION_HEADER)[0].toString().split(PATH_SEPARATOR);
                return locationElements[locationElements.length - 1];
            }
            String responseBody = EntityUtils.toString(response.getEntity());
            throw new RuntimeException("Error occurred while creating the role. Response: " + responseBody);
        }
    }

    /**
     * Update users of a role v2.
     *
     * @param roleId        Role id.
     * @param patchRoleInfo Role patch request object.
     * @throws IOException If an error occurred while updating users of a role.
     */
    public void updateUsersOfRoleV2(String roleId, PatchOperationRequestObject patchRoleInfo) throws IOException {

        String jsonRequest = toJSONString(patchRoleInfo);
        String endPointUrl = getRolesV2Path() + PATH_SEPARATOR + roleId;

        try (CloseableHttpResponse response = getResponseOfHttpPatch(endPointUrl, jsonRequest, getHeaders())) {
            Assert.assertEquals(response.getStatusLine().getStatusCode(), HttpServletResponse.SC_OK,
                    "Role update failed.");
        }
    }

    /**
     * Update users of a role v2 in sub organization.
     *
     * @param roleId           Role id.
     * @param patchRoleInfo    Role patch request object.
     * @param switchedM2MToken Switched M2M token for the given organization.
     * @throws IOException If an error occurred while updating users of a role.
     */
    public void updateUsersOfRoleV2InSubOrg(String roleId, PatchOperationRequestObject patchRoleInfo,
                                            String switchedM2MToken) throws IOException {

        String jsonRequest = toJSONString(patchRoleInfo);
        String endPointUrl = getSubOrgRolesV2Path() + PATH_SEPARATOR + roleId;
        try (CloseableHttpResponse response = getResponseOfHttpPatch(endPointUrl, jsonRequest,
                getHeadersWithBearerToken(switchedM2MToken))) {
            Assert.assertEquals(response.getStatusLine().getStatusCode(), HttpServletResponse.SC_OK,
                    "Role update failed.");
        }
    }

    /**
     * Delete an existing role in v2.
     *
     * @param roleId Role id.
     * @throws IOException If an error occurred while deleting a role.
     */
    public void deleteV2Role(String roleId) throws IOException {

        String endPointUrl = getRolesV2Path() + PATH_SEPARATOR + roleId;

        try (CloseableHttpResponse response = getResponseOfHttpDelete(endPointUrl, getHeaders())) {
            Assert.assertEquals(response.getStatusLine().getStatusCode(), HttpServletResponse.SC_NO_CONTENT,
                    "Role deletion failed");
        }
    }

    /**
     * Search the details of a v2 role in sub org by name and audience value.
     *
     * @param roleName         Role name.
     * @param audienceValue    Audience value.
     * @param switchedM2MToken Switched M2M token for the given organization.
     * @return Role id.
     */
    public String getRoleIdByNameAndAudienceInSubOrg(String roleName, String audienceValue, String switchedM2MToken)
            throws Exception {

        RoleSearchRequestObject roleSearchObj = new RoleSearchRequestObject();
        roleSearchObj.addSchemas(ROLE_SEARCH_SCHEMA);

        String filterString =
                DISPLAY_NAME_ATTRIBUTE + " " + EQ_OP + " " + roleName + " " + AND_OP + " " + AUDIENCE_VALUE_ATTRIBUTE +
                        " " + EQ_OP + " " + audienceValue;
        roleSearchObj.setFilter(filterString);

        String jsonRequest = toJSONString(roleSearchObj);

        try (CloseableHttpResponse response = getResponseOfHttpPost(getSubOrgRolesV2Path() + SCIM2_SEARCH_PATH,
                jsonRequest, getHeadersWithBearerToken(switchedM2MToken))) {
            Assert.assertEquals(response.getStatusLine().getStatusCode(), HttpServletResponse.SC_OK,
                    "Role search failed");
            JSONObject jsonResponse = getJSONObject(EntityUtils.toString(response.getEntity()));
            JSONObject searchResult = (JSONObject) ((JSONArray) jsonResponse.get("Resources")).get(0);

            return searchResult.get("id").toString();
        }
    }

    /**
     * Add a new group.
     *
     * @param groupInfo Group request object.
     * @return Group id.
     * @throws Exception If an error occurred while adding a group.
     */
    public String createGroup(GroupRequestObject groupInfo) throws Exception {

        String jsonRequest = toJSONString(groupInfo);

        try (CloseableHttpResponse response = getResponseOfHttpPost(getGroupsPath(), jsonRequest, getHeaders())) {
            Assert.assertEquals(response.getStatusLine().getStatusCode(), HttpServletResponse.SC_CREATED,
                    groupInfo.getDisplay() + " Group creation failed");
            JSONObject jsonResponse = getJSONObject(EntityUtils.toString(response.getEntity()));
            return jsonResponse.get("id").toString();
        }
    }

    /**
     * Add a new group to a sub organization.
     *
     * @param groupInfo        Group request object.
     * @param switchedM2MToken Switched M2M token for the given organization.
     * @return Group id.
     * @throws Exception If an error occurred while adding a group.
     */
    public String createSubOrgGroup(GroupRequestObject groupInfo, String switchedM2MToken) throws Exception {

        String jsonRequest = toJSONString(groupInfo);

        try (CloseableHttpResponse response = getResponseOfHttpPost(getSubOrgGroupsPath(), jsonRequest,
                getHeadersWithBearerToken(switchedM2MToken))) {
            Assert.assertEquals(response.getStatusLine().getStatusCode(), HttpServletResponse.SC_CREATED,
                    groupInfo.getDisplay() + " Group creation failed");
            JSONObject jsonResponse = getJSONObject(EntityUtils.toString(response.getEntity()));
            return jsonResponse.get("id").toString();
        }
    }

    /**
     * Get the details of a group in a sub organization.
     *
     * @param groupId          Group id.
     * @param switchedM2MToken Switched M2M token for the given organization.
     * @return JSONObject of the HTTP response.
     * @throws Exception If an error occurred while getting a group.
     */
    public JSONObject getSubOrgGroup(String groupId, String switchedM2MToken) throws Exception {

        String endPointUrl = getSubOrgGroupsPath() + PATH_SEPARATOR + groupId;

        try (CloseableHttpResponse response = getResponseOfHttpGet(endPointUrl,
                getHeadersWithBearerToken(switchedM2MToken))) {
            return getJSONObject(EntityUtils.toString(response.getEntity()));
        }
    }

    /**
     * Get all groups of the tenant.
     *
     * @return Groups response.
     */
    public JSONObject getGroups() throws Exception {

        try (CloseableHttpResponse response = getResponseOfHttpGet(getGroupsPath(), getHeaders())) {
            Assert.assertEquals(response.getStatusLine().getStatusCode(), HttpServletResponse.SC_OK,
                    "Group retrieval is failed");
            return getJSONObject(EntityUtils.toString(response.getEntity()));
        }
    }

    /**
     * Delete an existing group.
     *
     * @param groupId Group id.
     * @throws IOException If an error occurred while deleting a group.
     */
    public void deleteGroup(String groupId) throws IOException {

        String endPointUrl = getGroupsPath() + PATH_SEPARATOR + groupId;

        try (CloseableHttpResponse response = getResponseOfHttpDelete(endPointUrl, getHeaders())) {
            Assert.assertEquals(response.getStatusLine().getStatusCode(), HttpServletResponse.SC_NO_CONTENT,
                    "Group deletion failed");
        }
    }

    /**
     * Create a group with raw JSON request.
     *
     * @param jsonRequest JSON string with group creation details.
     * @return Id of the created group.
     * @throws Exception If an error occurred while creating a group.
     */
    public String createGroupWithRawJSON(String jsonRequest) throws Exception {

        try (CloseableHttpResponse response = getResponseOfHttpPost(getGroupsPath(), jsonRequest, getHeaders())) {
            Assert.assertEquals(response.getStatusLine().getStatusCode(), HttpServletResponse.SC_CREATED,
                    "Group creation failed");
            JSONObject jsonResponse = getJSONObject(EntityUtils.toString(response.getEntity()));
            return jsonResponse.get("id").toString();
        }
    }

    /**
     * Update a group with raw JSON PATCH request.
     *
     * @param jsonRequest JSON string with SCIM2 patch operations.
     * @param groupId     Id of the group to update.
     * @return JSONObject of the HTTP response.
     * @throws Exception If an error occurred while updating the group.
     */
    public JSONObject patchGroupWithRawJSON(String jsonRequest, String groupId) throws Exception {

        String endPointUrl = getGroupsPath() + PATH_SEPARATOR + groupId;

        try (CloseableHttpResponse response = getResponseOfHttpPatch(endPointUrl, jsonRequest, getHeaders())) {
            Assert.assertEquals(response.getStatusLine().getStatusCode(), HttpServletResponse.SC_OK,
                    "Group patch failed");
            return getJSONObject(EntityUtils.toString(response.getEntity()));
        }
    }

    /**
     * Get the details of groups by filtering with the given filter.
     *
     * @param filter filter string.
     * @return JSONObject of the HTTP response.
     * @throws Exception If an error occurred while getting groups.
     */
    public JSONObject filterGroups(String filter) throws Exception {

        String endPointUrl = getGroupsPath();
        if (StringUtils.isNotEmpty(filter)) {
            endPointUrl += "?filter=" + filter;
        }

        try (CloseableHttpResponse response = getResponseOfHttpGet(endPointUrl, getHeaders())) {
            return getJSONObject(EntityUtils.toString(response.getEntity()));
        }
    }

    /**
     * Delete an existing group of a sub organization.
     *
     * @param groupId          Group id.
     * @param switchedM2MToken Switched M2M token for the given organization.
     * @throws IOException If an error occurred while deleting a group.
     */
    public void deleteSubOrgGroup(String groupId, String switchedM2MToken) throws IOException {

        String endPointUrl = getSubOrgGroupsPath() + PATH_SEPARATOR + groupId;

        try (CloseableHttpResponse response = getResponseOfHttpDelete(endPointUrl,
                getHeadersWithBearerToken(switchedM2MToken))) {
            Assert.assertEquals(response.getStatusLine().getStatusCode(), HttpServletResponse.SC_NO_CONTENT,
                    "Group deletion failed");
        }
    }

    /**
     * Get SCIM2 schemas.
     *
     * @return JSONArray of SCIM2 schemas.
     * @throws Exception If an error occurred while getting SCIM2 schemas.
     */
    public JSONArray getScim2Schemas() throws Exception {

        String endPointUrl = serverUrl + SCHEMAS_ENDPOINT;
        try (CloseableHttpResponse response = getResponseOfHttpGet(endPointUrl, getHeaders())) {
            return getJSONArray(EntityUtils.toString(response.getEntity()));
        }
    }

    /**
     * Check whether the shared user creation is completed.
     *
     * @param userSearchReq    User search request.
     * @param switchedM2MToken Switched M2M token for the given organization.
     * @return True if the shared user creation is completed.
     * @throws Exception If an error occurred while checking the shared user creation.
     */
    public boolean isSharedUserCreationCompleted(String userSearchReq, String switchedM2MToken) throws Exception {

        // Wait for 30 seconds.
        long waitTime = System.currentTimeMillis() + TIMEOUT_MILLIS;
        while (System.currentTimeMillis() < waitTime) {
            JSONObject jsonObject = searchSubOrgUser(userSearchReq, switchedM2MToken);
            Long totalResults = (Long) jsonObject.get("totalResults");
            if (totalResults == 1) {
                return true;
            }
            Thread.sleep(POLLING_INTERVAL_MILLIS);
        }
        return false;
    }

    /**
     * Attempt to create a user and return the response status code.
     *
     * @param userInfo object with user creation details.
     * @return Response status code and user ID (if created successfully)
     * @throws Exception If an error occurred while making the request
     */
    public CreateUserResponse attemptUserCreation(UserObject userInfo) throws Exception {

        String jsonRequest = toJSONString(userInfo);
        if (userInfo.getScimSchemaExtensionEnterprise() != null) {
            jsonRequest = jsonRequest.replace(SCIM_SCHEMA_EXTENSION_ENTERPRISE, USER_ENTERPRISE_SCHEMA);
        }
        if (userInfo.getScimSchemaExtensionSystem() != null) {
            jsonRequest = jsonRequest.replace(SCIM_SCHEMA_EXTENSION_SYSTEM, USER_SYSTEM_SCHEMA);
        }

        try (CloseableHttpResponse response = getResponseOfHttpPost(getUsersPath(), jsonRequest, getHeaders())) {
            int statusCode = response.getStatusLine().getStatusCode();
            String userId = null;
            if (statusCode == HttpServletResponse.SC_CREATED) {
                JSONObject jsonResponse = getJSONObject(EntityUtils.toString(response.getEntity()));
                userId = jsonResponse.get("id").toString();
            }
            return new CreateUserResponse(statusCode, userId);
        }
    }

    /**
     * Attempt to update a user and return the response status code.
     *
     * @param patchUserInfo Patch operations to update user
     * @param userId        ID of the user to update
     * @return Response status code
     * @throws IOException If an error occurred while making the request
     */
    public int attemptUserUpdate(PatchOperationRequestObject patchUserInfo, String userId) throws IOException {

        String jsonRequest = toJSONString(patchUserInfo);
        String endPointUrl = getUsersPath() + PATH_SEPARATOR + userId;

        try (CloseableHttpResponse response = getResponseOfHttpPatch(endPointUrl, jsonRequest, getHeaders())) {
            return response.getStatusLine().getStatusCode();
        }
    }

    /**
     * Response object for user creation attempts
     */
    public static class CreateUserResponse {

        private final int statusCode;
        private final String userId;

        public CreateUserResponse(int statusCode, String userId) {

            this.statusCode = statusCode;
            this.userId = userId;
        }

        public int getStatusCode() {

            return statusCode;
        }

        public String getUserId() {

            return userId;
        }
    }

    private Header[] getHeaders() {

        Header[] headerList = new Header[3];
        headerList[0] = new BasicHeader(USER_AGENT_ATTRIBUTE, OAuth2Constant.USER_AGENT);
        headerList[1] = new BasicHeader(AUTHORIZATION_ATTRIBUTE, BASIC_AUTHORIZATION_ATTRIBUTE +
                Base64.encodeBase64String((username + ":" + password).getBytes()).trim());
        headerList[2] = new BasicHeader(CONTENT_TYPE_ATTRIBUTE, SCIM_JSON_CONTENT_TYPE);

        return headerList;
    }

    private Header[] getHeadersForSCIMME(String username, String password) {

        Header[] headerList = new Header[3];
        headerList[0] = new BasicHeader(USER_AGENT_ATTRIBUTE, OAuth2Constant.USER_AGENT);
        headerList[1] = new BasicHeader(AUTHORIZATION_ATTRIBUTE, BASIC_AUTHORIZATION_ATTRIBUTE +
                Base64.encodeBase64String((username + ":" + password).getBytes()).trim());
        headerList[2] = new BasicHeader(CONTENT_TYPE_ATTRIBUTE, SCIM_JSON_CONTENT_TYPE);

        return headerList;
    }

    private Header[] getHeadersWithBearerToken(String accessToken) {

        Header[] headerList = new Header[3];
        headerList[0] = new BasicHeader(USER_AGENT_ATTRIBUTE, OAuth2Constant.USER_AGENT);
        headerList[1] = new BasicHeader(AUTHORIZATION_ATTRIBUTE, BEARER_TOKEN_AUTHORIZATION_ATTRIBUTE +
                accessToken);
        headerList[2] = new BasicHeader(CONTENT_TYPE_ATTRIBUTE, String.valueOf(ContentType.JSON));

        return headerList;
    }

    private String getUsersPath() {

        if (tenantDomain.equals(MultitenantConstants.SUPER_TENANT_DOMAIN_NAME)) {
            return serverUrl + SCIM2_USERS_ENDPOINT;
        } else {
            return serverUrl + TENANT_PATH + tenantDomain + PATH_SEPARATOR + SCIM2_USERS_ENDPOINT;
        }
    }

    private String getAgentsPath() {

        if (tenantDomain.equals(MultitenantConstants.SUPER_TENANT_DOMAIN_NAME)) {
            return serverUrl + SCIM2_AGENTS_ENDPOINT;
        } else {
            return serverUrl + TENANT_PATH + tenantDomain + PATH_SEPARATOR + SCIM2_AGENTS_ENDPOINT;
        }
    }

    private String getUsersMePath() {

        if (tenantDomain.equals(MultitenantConstants.SUPER_TENANT_DOMAIN_NAME)) {
            return serverUrl + SCIM2_ME_ENDPOINT;
        } else {
            return serverUrl + TENANT_PATH + tenantDomain + PATH_SEPARATOR + SCIM2_ME_ENDPOINT;
        }
    }

    private String getSubOrgUsersPath() {

        if (tenantDomain.equals(MultitenantConstants.SUPER_TENANT_DOMAIN_NAME)) {
            return serverUrl + ORGANIZATION_PATH + SCIM2_USERS_ENDPOINT;
        }
        return serverUrl + TENANT_PATH + tenantDomain + PATH_SEPARATOR + ORGANIZATION_PATH + SCIM2_USERS_ENDPOINT;
    }

    private String getRolesPath() {

        if (tenantDomain.equals(MultitenantConstants.SUPER_TENANT_DOMAIN_NAME)) {
            return serverUrl + SCIM2_ROLES_ENDPOINT;
        } else {
            return serverUrl + TENANT_PATH + tenantDomain + PATH_SEPARATOR + SCIM2_ROLES_ENDPOINT;
        }
    }

    private String getRolesV2Path() {

        if (tenantDomain.equals(MultitenantConstants.SUPER_TENANT_DOMAIN_NAME)) {
            return serverUrl + SCIM2_V2_ROLES_ENDPOINT;
        }
        return serverUrl + TENANT_PATH + tenantDomain + PATH_SEPARATOR + SCIM2_V2_ROLES_ENDPOINT;
    }

    private String getSubOrgRolesV2Path() {

        if (tenantDomain.equals(MultitenantConstants.SUPER_TENANT_DOMAIN_NAME)) {
            return serverUrl + ORGANIZATION_PATH + SCIM2_V2_ROLES_ENDPOINT;
        }
        return serverUrl + TENANT_PATH + tenantDomain + PATH_SEPARATOR + ORGANIZATION_PATH + SCIM2_V2_ROLES_ENDPOINT;
    }

    private String getGroupsPath() {

        if (tenantDomain.equals(MultitenantConstants.SUPER_TENANT_DOMAIN_NAME)) {
            return serverUrl + SCIM2_GROUPS_ENDPOINT;
        } else {
            return serverUrl + TENANT_PATH + tenantDomain + PATH_SEPARATOR + SCIM2_GROUPS_ENDPOINT;
        }
    }

    private String getSubOrgGroupsPath() {

        if (tenantDomain.equals(MultitenantConstants.SUPER_TENANT_DOMAIN_NAME)) {
            return serverUrl + ORGANIZATION_PATH + SCIM2_GROUPS_ENDPOINT;
        } else {
            return serverUrl + TENANT_PATH + tenantDomain + PATH_SEPARATOR + ORGANIZATION_PATH + SCIM2_GROUPS_ENDPOINT;
        }
    }

    /**
     * Create an agent.
     *
     * @param displayName Display name of the agent.
     * @return ID of the created agent.
     * @throws Exception If an error occurred while creating the agent.
     */
    public String createAgent(String displayName) throws Exception {

        String jsonRequest = readResource(AGENT_CREATE_REQUEST_FILE)
                .replace(DISPLAY_NAME_PLACEHOLDER, displayName);
        try (CloseableHttpResponse response = getResponseOfHttpPost(getAgentsPath(), jsonRequest, getHeaders())) {
            Assert.assertEquals(response.getStatusLine().getStatusCode(), HttpServletResponse.SC_CREATED,
                    "Agent creation failed");
            JSONObject jsonResponse = getJSONObject(EntityUtils.toString(response.getEntity()));
            return jsonResponse.get("id").toString();
        }
    }

    /**
     * Delete an agent.
     *
     * @param agentId ID of the agent.
     * @throws IOException If an error occurred while deleting the agent.
     */
    public void deleteAgent(String agentId) throws IOException {

        String endPointUrl = getAgentsPath() + PATH_SEPARATOR + agentId;
        try (CloseableHttpResponse response = getResponseOfHttpDelete(endPointUrl, getHeaders())) {
            Assert.assertEquals(response.getStatusLine().getStatusCode(), HttpServletResponse.SC_NO_CONTENT,
                    "Agent deletion failed");
        }
    }

    private String readResource(String filename) throws IOException {

        try (InputStream resourceAsStream = getClass().getResourceAsStream(filename)) {
            if (resourceAsStream == null) {
                throw new IOException("Resource not found: " + filename);
            }
            return new String(resourceAsStream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /**
     * Close the HTTP client.
     *
     * @throws IOException If an error occurred while closing the Http Client.
     */
    public void closeHttpClient() throws IOException {

        client.close();
    }
}
