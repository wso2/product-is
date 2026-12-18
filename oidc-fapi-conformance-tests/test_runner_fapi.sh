#!/bin/bash +x

CONFORMANCE_SUITE_PATH=./conformance-suite
PATH_TO_SCRIPTS=./product-is/oidc-fapi-conformance-tests
IS_SUCCESSFUL=false

# run-test-plan.py exits non-zero for any unexpected warning, which every plan has even on passing runs, so its
# exit code cannot tell a crash apart. A plan that runs to the end prints "Overall totals:"; one whose log does not
# have it did not finish. Test results are checked in the next step.
FAILED_PLANS=()
run_plan() {
  local log_file=$1 plan=$2 config=$3
  python3 "$CONFORMANCE_SUITE_PATH/scripts/run-test-plan.py" "$plan" "$config" 2>&1 | tee "$log_file"
  if ! grep -q "Overall totals:" "$log_file"; then
    FAILED_PLANS+=("$plan")
  fi
}

#  sed -i '/^.*all_test_modules\ =.*/a \ \ \ \ print("All available OIDC test modules:")\n\ \ \ \ print("==============================================")\n\ \ \ \ print(sorted(all_test_modules.keys()))' $CONFORMANCE_SUITE_PATH/scripts/run-test-plan.py

echo "========================"
echo "Running Tests"
echo "========================"

echo
echo "FAPI Basic test plan - private_key_jwt, plain_fapi, plain_response, by_value"
echo "-----------------------------"
echo
run_plan fapi-testplan-pvtkeyjwt-log.txt "fapi1-advanced-final-test-plan[client_auth_type=private_key_jwt][fapi_profile=plain_fapi][fapi_response_mode=plain_response][fapi_auth_request_method=by_value]" $PATH_TO_SCRIPTS/config/IS_config_fapi_pvtkeyjwt.json
echo

echo
echo "FAPI Basic test plan - mtls, plain_fapi, plain_response, by_value"
echo "-----------------------------"
echo
run_plan fapi-testplan-mtls-log.txt "fapi1-advanced-final-test-plan[client_auth_type=mtls][fapi_profile=plain_fapi][fapi_response_mode=plain_response][fapi_auth_request_method=by_value]" $PATH_TO_SCRIPTS/config/IS_config_fapi_mtls.json
echo

 echo
 echo "FAPI Basic test plan - private_key_jwt, plain_fapi, plain_response, pushed"
 echo "-----------------------------"
 echo
 run_plan fapi-testplan-pvtkeyjwt-par-log.txt "fapi1-advanced-final-test-plan[client_auth_type=private_key_jwt][fapi_profile=plain_fapi][fapi_response_mode=plain_response][fapi_auth_request_method=pushed]" $PATH_TO_SCRIPTS/config/IS_config_fapi_pvtkeyjwt_par.json
 echo

 echo
 echo "FAPI Basic test plan - mtls, plain_fapi, plain_response, pushed"
 echo "-----------------------------"
 echo
 run_plan fapi-testplan-mtls-par-log.txt "fapi1-advanced-final-test-plan[client_auth_type=mtls][fapi_profile=plain_fapi][fapi_response_mode=plain_response][fapi_auth_request_method=pushed]" $PATH_TO_SCRIPTS/config/IS_config_fapi_mtls_par.json
 echo

 echo
 echo "FAPI 2.0 Security Profile test plan - private_key_jwt, mtls sender constrain, openid_connect, plain_fapi"
 echo "-----------------------------"
 echo
 run_plan fapi2-testplan-pvtkeyjwt-log.txt "fapi2-security-profile-final-test-plan[client_auth_type=private_key_jwt][sender_constrain=mtls][openid=openid_connect][fapi_profile=plain_fapi][authorization_request_type=simple]" $PATH_TO_SCRIPTS/config/IS_config_fapi2_pvtkeyjwt.json
 echo

 echo
 echo "FAPI 2.0 Security Profile test plan - mtls, mtls sender constrain, openid_connect, plain_fapi"
 echo "-----------------------------"
 echo
 run_plan fapi2-testplan-mtls-log.txt "fapi2-security-profile-final-test-plan[client_auth_type=mtls][sender_constrain=mtls][openid=openid_connect][fapi_profile=plain_fapi][authorization_request_type=simple]" $PATH_TO_SCRIPTS/config/IS_config_fapi2_mtls.json
 echo

# echo
# echo "FAPI Basic test plan - private_key_jwt, plain_fapi, jarm, by_value"
# echo "-----------------------------"
# echo
# python3 $CONFORMANCE_SUITE_PATH/scripts/run-test-plan.py fapi1-advanced-final-test-plan[client_auth_type=private_key_jwt][fapi_profile=plain_fapi][fapi_response_mode=jarm][fapi_auth_request_method=by_value] $PATH_TO_SCRIPTS/config/IS_config_fapi_pvtkeyjwt.json 2>&1 | tee fapi-testplan-pvtkeyjwt-jarm-log.txt
# echo

# echo
# echo "FAPI Basic test plan - mtls, plain_fapi, jarm, by_value"
# echo "-----------------------------"
# echo
# python3 $CONFORMANCE_SUITE_PATH/scripts/run-test-plan.py fapi1-advanced-final-test-plan[client_auth_type=mtls][fapi_profile=plain_fapi][fapi_response_mode=jarm][fapi_auth_request_method=by_value] $PATH_TO_SCRIPTS/config/IS_config_fapi_mtls.json 2>&1 | tee fapi-testplan-mtls-jarm-log.txt
# echo

if [ ${#FAILED_PLANS[@]} -gt 0 ]; then
  echo "These test plans did not finish:"
  printf '  %s\n' "${FAILED_PLANS[@]}"
  exit 1
fi
