#!/bin/bash
# ----------------------------------------------------------------------------
#  Copyright (c) 2026, WSO2 LLC. (http://www.wso2.com).
#
#  WSO2 LLC. licenses this file to you under the Apache License,
#  Version 2.0 (the "License"); you may not use this file except
#  in compliance with the License.
#  You may obtain a copy of the License at
#
#  http://www.apache.org/licenses/LICENSE-2.0
#
#  Unless required by applicable law or agreed to in writing,
#  software distributed under the License is distributed on an
#  "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
#  KIND, either express or implied.  See the License for the
#  specific language governing permissions and limitations
#  under the License.
# ----------------------------------------------------------------------------

set -euo pipefail

if [[ "${SKIP_BASIC_AUTH_COMPAT_PATCH:-false}" == "true" ]]; then
    echo "Basic-auth compatibility patch skipped (SKIP_BASIC_AUTH_COMPAT_PATCH=true)."
    exit 0
fi

TEMPLATE_NAME="compatibility-settings-metadata.json.j2"
DEFAULT_VALUE="false"
PACK_ZIP=""
CREATE_BACKUP="true"

# Resolve the repo root relative to this script (scripts dir is
# modules/integration/tests-integration/tests-backend/scripts).
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/../../../../.." && pwd)"

usage() {
    grep '^#' "$0" | sed 's/^# \{0,1\}//'
    exit "${1:-0}"
}

while getopts ":p:v:nh" opt; do
    case "${opt}" in
        p) PACK_ZIP="${OPTARG}" ;;
        v) DEFAULT_VALUE="${OPTARG}" ;;
        n) CREATE_BACKUP="false" ;;
        h) usage 0 ;;
        *) echo "Invalid option: -${OPTARG}" >&2; usage 1 ;;
    esac
done

if [[ "${DEFAULT_VALUE}" != "true" && "${DEFAULT_VALUE}" != "false" ]]; then
    echo "ERROR: -v must be 'true' or 'false' (got '${DEFAULT_VALUE}')." >&2
    exit 1
fi

# Default the pack path to distribution/target/wso2is-<version>.zip.
if [[ -z "${PACK_ZIP}" ]]; then
    PACK_ZIP="$(ls "${REPO_ROOT}"/modules/distribution/target/wso2is-*.zip 2>/dev/null \
        | grep -v -- '-src\.zip$' | head -1 || true)"
fi

if [[ -z "${PACK_ZIP}" || ! -f "${PACK_ZIP}" ]]; then
    # No-op rather than fail: when auto-triggered, the pack may be provided later
    # or by another mechanism, and the test phase will report a missing pack
    # authoritatively. Do not block the build here.
    echo "WARN: product-is pack not found; Basic-auth compatibility patch skipped." >&2
    echo "      Looked under ${REPO_ROOT}/modules/distribution/target/wso2is-<version>.zip" >&2
    exit 0
fi
PACK_ZIP="$(cd "$(dirname "${PACK_ZIP}")" && pwd)/$(basename "${PACK_ZIP}")"

echo "============================================================"
echo " Basic-auth compatibility patch for integration tests"
echo "============================================================"
echo " Pack        : ${PACK_ZIP}"
echo " Template    : ${TEMPLATE_NAME}"
echo " defaultValue: ${DEFAULT_VALUE}"
echo

WORK_DIR="$(mktemp -d)"
trap 'rm -rf "${WORK_DIR}"' EXIT

echo "-> Extracting pack..."
unzip -q "${PACK_ZIP}" -d "${WORK_DIR}"
# Drop macOS resource-fork metadata that packs zipped on macOS carry, so it is
# neither scanned nor included when the pack is re-zipped.
rm -rf "${WORK_DIR}/__MACOSX"

# Portable in-place sed: only the basicAuth.disableBasicAuth default line is
# touched; sibling settings (e.g. scim2 me-endpoint) are left untouched.
patch_template() {
    local file="$1"
    local tmp
    tmp="$(mktemp)"
    sed -E "/basic_auth\.disable_basic_auth\.default_value/ \
        s/default\((\"?)(true|false)(\"?)\)/default(\1${DEFAULT_VALUE}\3)/" \
        "${file}" > "${tmp}"
    mv "${tmp}" "${file}"
}

echo "-> Locating and patching template(s)..."
# Populate the array portably (macOS ships bash 3.2, which lacks 'mapfile').
TEMPLATES=()
while IFS= read -r _template_path; do
    TEMPLATES+=("${_template_path}")
done < <(find "${WORK_DIR}" -type f -name "${TEMPLATE_NAME}")

if [[ "${#TEMPLATES[@]}" -eq 0 ]]; then
    # No-op: older packs may not ship the compatibility-settings feature. Nothing
    # to patch, so leave the pack untouched and let the build continue.
    echo "INFO: No ${TEMPLATE_NAME} in the pack; nothing to patch (pack left as-is)."
    exit 0
fi

PATCHED=0
for template in "${TEMPLATES[@]}"; do
    if ! grep -qE 'basic_auth\.disable_basic_auth\.default_value' "${template}"; then
        echo "   - skip (no basicAuth.disableBasicAuth): ${template#${WORK_DIR}/}"
        continue
    fi
    patch_template "${template}"
    echo "   - patched: ${template#${WORK_DIR}/} (defaultValue=${DEFAULT_VALUE})"
    PATCHED=$((PATCHED + 1))
done

if [[ "${PATCHED}" -eq 0 ]]; then
    # No-op: the template is present but predates the basicAuth.disableBasicAuth
    # setting (older pack). Nothing to patch; leave the pack untouched.
    echo "INFO: basicAuth.disableBasicAuth not present in the template; nothing to patch."
    exit 0
fi

# Determine the top-level directory inside the pack (e.g. wso2is-7.3.0) so the
# re-zipped pack keeps the same structure the test framework expects. Exclude any
# stray metadata dir so the real product directory is always selected.
TOP_DIR="$(cd "${WORK_DIR}" && find . -maxdepth 1 -mindepth 1 -type d ! -name '__MACOSX' \
    | sed 's|^\./||' | head -1)"
if [[ -z "${TOP_DIR}" ]]; then
    echo "ERROR: Could not find the product directory inside the extracted pack." >&2
    exit 1
fi

echo
if [[ "${CREATE_BACKUP}" == "true" ]]; then
    echo "-> Backing up original pack -> ${PACK_ZIP}.bak"
    cp -f "${PACK_ZIP}" "${PACK_ZIP}.bak"
else
    echo "-> Skipping backup (-n)."
fi

echo "-> Re-zipping patched pack..."
rm -f "${PACK_ZIP}"
( cd "${WORK_DIR}" && zip -q -r "${PACK_ZIP}" "${TOP_DIR}" )

echo
echo "Done. Patched ${PATCHED} template(s); pack updated in place:"
echo "  ${PACK_ZIP}"
echo
echo "Now run the integration tests against this pack, e.g.:"
echo "  cd ${REPO_ROOT}/modules/integration/tests-integration/tests-backend"
echo "  mvn test"
