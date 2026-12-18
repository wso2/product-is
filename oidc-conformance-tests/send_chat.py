# ----------------------------------------------------------------------------
#  Copyright 2021 WSO2, Inc. http://www.wso2.org
#
#  Licensed under the Apache License, Version 2.0 (the "License");
#  you may not use this file except in compliance with the License.
#  You may obtain a copy of the License at
#
#      http://www.apache.org/licenses/LICENSE-2.0
#
#  Unless required by applicable law or agreed to in writing, software
#  distributed under the License is distributed on an "AS IS" BASIS,
#  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
#  See the License for the specific language governing permissions and
#  limitations under the License.

import export_results
from httplib2 import Http
import requests
import json
import os
import warnings
import sys

# The workflow only sends this message for failed or cancelled runs.
conformance_suite_url = sys.argv[1]
github_run_number = str(sys.argv[2])
workflow_status = sys.argv[3]
github_repository_name = sys.argv[4]
github_run_id = str(sys.argv[5])
google_chat_webhook = sys.argv[6]
wso2_is_version = sys.argv[7]
workflow_name = sys.argv[8]

warnings.filterwarnings("ignore")

unreachable_error = None
plan_list = {"data": []}
try:
    resp = requests.get(url=conformance_suite_url + "/api/plan?length=50", verify=False, timeout=5)
    resp.raise_for_status()
    plan_list = json.loads(resp.content)
except Exception as e:
    unreachable_error = f"Conformance Suite is unreachable ({type(e).__name__})"

# A plan whose results could not be read counts as a failure.
failed_count = 0
for test_plan in plan_list['data']:
    failed_tests_list = export_results.get_failed_tests(test_plan)
    failed_count += len(failed_tests_list['fails']) + len(failed_tests_list['errors'])

# Without the suite there are no results, and a zero count would read as "nothing failed".
if unreachable_error:
    count_line = "\nTest results: not available"
else:
    count_line = f"\nFailed test cases: {failed_count}"

# The workflow passes the first failed step. Name it, since an unreachable suite is usually only a consequence.
failed_step = os.environ.get("FAILED_STEP")
if failed_step:
    error_line = f"\nError: \"{failed_step}\" step failed"
elif workflow_status == "cancelled":
    error_line = "\nError: The run was cancelled"
elif unreachable_error:
    error_line = f"\nError: {unreachable_error}"
else:
    error_line = ""

message = {
    "cards": [
        {
            "header": {
                "title": workflow_name,
                "subtitle": "GitHub Action #" + github_run_number
            },
            "sections": [
                {
                    "widgets": [
                        {
                            "textParagraph": {
                                "text": f"Identity Server version: <b>{wso2_is_version}</b>"
                            }
                        },
                        {
                            "textParagraph": {
                                "text": f"Status: <b><font color= #ff0000> {workflow_status}</font></b></br>"
                                        f"{count_line}{error_line}"
                            }
                        },
                        {
                            "keyValue": {
                                "topLabel": "Build Job:",
                                "content": "GitHub Action",
                                "button": {
                                    "textButton": {
                                        "text": "VIEW",
                                        "onClick": {
                                            "openLink": {
                                                "url": f"https://github.com/{github_repository_name}/actions/runs/"
                                                       f"{github_run_id}"
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    ]
                }
            ]
        }
    ]
}

try:
    response, content = Http().request(
        uri=google_chat_webhook,
        method='POST',
        headers={'Content-Type': 'application/json; charset=UTF-8'},
        body=json.dumps(message),
    )
    print(response.status, content.decode(errors="replace"))
except Exception as error:
    print(error)
