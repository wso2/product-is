/*
*Copyright (c) 2005-2015, WSO2 Inc. (http://www.wso2.org) All Rights Reserved.
*
*WSO2 Inc. licenses this file to you under the Apache License,
*Version 2.0 (the "License"); you may not use this file except
*in compliance with the License.
*You may obtain a copy of the License at
*
*http://www.apache.org/licenses/LICENSE-2.0
*
*Unless required by applicable law or agreed to in writing,
*software distributed under the License is distributed on an
*"AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
*KIND, either express or implied.  See the License for the
*specific language governing permissions and limitations
*under the License.
*/

package org.wso2.identity.integration.common.utils;

import org.wso2.carbon.automation.engine.context.AutomationContext;
import org.wso2.carbon.automation.engine.exceptions.AutomationFrameworkException;
import org.wso2.carbon.automation.extensions.servers.carbonserver.TestServerManager;

import javax.xml.xpath.XPathExpressionException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.Map;

public class CarbonTestServerManager extends TestServerManager {

    private static final String BASIC_AUTH_COMPATIBILITY_SETTING_HEADER =
            "[compatibility_setting.basic_auth.disable_basic_auth]";

    /**
     * Basic Auth is disabled by default for organizations created after the basicAuth.disableBasicAuth compatibility
     * setting's timestamp reference, which includes a freshly extracted test pack. The integration tests rely on
     * Basic Auth, so it is re-enabled for every organization of the test server.
     */
    private static final String BASIC_AUTH_COMPATIBILITY_SETTING_CONFIG =
            BASIC_AUTH_COMPATIBILITY_SETTING_HEADER + "\n" +
            "default_value = false\n";

    public CarbonTestServerManager(AutomationContext context) {
        super(context);
    }

    public CarbonTestServerManager(AutomationContext context, String carbonZip,
                                      Map<String, String> commandMap) {
        super(context, carbonZip, commandMap);
    }

    public CarbonTestServerManager(AutomationContext context, int portOffset) {
        super(context, portOffset);
    }

    public CarbonTestServerManager(AutomationContext context, String carbonZip) {
        super(context, carbonZip);
    }

    public String startServer() throws IOException, AutomationFrameworkException {
        String carbonHome;
        try {
            carbonHome = super.startServer();
        } catch (XPathExpressionException e) {
            throw new AutomationFrameworkException("Failed to startup server.", e);
        }

        System.setProperty("carbon.home", carbonHome);
        return carbonHome;
    }

    public void stopServer() throws AutomationFrameworkException {
        super.stopServer();
    }

    @Override
    public void configureServer() throws AutomationFrameworkException {

        super.configureServer();
        enableBasicAuthCompatibilitySetting();
    }

    private void enableBasicAuthCompatibilitySetting() throws AutomationFrameworkException {

        Path deploymentToml = Paths.get(getCarbonHome(), "repository", "conf", "deployment.toml");
        try {
            String content = new String(Files.readAllBytes(deploymentToml), StandardCharsets.UTF_8);
            if (content.contains(BASIC_AUTH_COMPATIBILITY_SETTING_HEADER)) {
                return;
            }
            byte[] config = ("\n" + BASIC_AUTH_COMPATIBILITY_SETTING_CONFIG).getBytes(StandardCharsets.UTF_8);
            Files.write(deploymentToml, config, StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new AutomationFrameworkException("Failed to enable the basicAuth compatibility setting in "
                    + deploymentToml, e);
        }
    }

}
