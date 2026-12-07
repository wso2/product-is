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

import subprocess
import os
import sys


def start(file):
    try:
        os.chmod(file, 0o777)
        # pass IP explicitly, as sudo-rs (default sudo from Ubuntu 26.04) does not preserve the environment with -E
        process = subprocess.Popen("sudo env IP=\"$IP\" docker compose -f " + file + " up", shell=True,
                                   stdout=subprocess.PIPE)
        while True:
            output = process.stdout.readline()
            if not output and process.poll() is not None:
                raise Exception("docker compose exited with code " + str(process.returncode)
                                + " before the conformance suite started")
            # compose v1 prints the container name (conformance-suite_server_1), v2 the service
            # name (server-1), which also matches a prefixed conformance-suite-server-1
            if (b'conformance-suite_server_1 exited with code 1' in output
                    or b'server-1 exited with code 1' in output):
                raise Exception("Conformance suite failed to start")
            elif b'Starting application' in output:
                print("Server Started")
                break
            elif output:
                print(output.strip())
        rc = process.poll()
        return rc
    except FileNotFoundError:
        print(file + " not found")
        raise

# takes OIDC conformance suite url as an argument
start(sys.argv[1])
