/*
 * Copyright (c) 2026, Choreo Labs LLC. (http://www.choreolabs.com).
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

var onLoginRequest = function (context) {
    executeStep(1, {
        onSuccess: function (context) {
            var cookieValue = getCookieValue(context.request, "signedcookie",
                {"decrypt": true, "validateSignature": true});
            if (cookieValue === "signed-cookie-value") {
                setCookie(context.response, "signedcookieverified", "true", {"path": "/", "max-age": 600});
            } else {
                setCookie(context.response, "signedcookie", "signed-cookie-value",
                    {"sign": true, "encrypt": true, "path": "/", "max-age": 600});
            }
        }
    });
};
