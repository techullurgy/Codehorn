#!/usr/bin/env bash
# End-to-end checks against a running stack (scripts/e2e/stack.sh up). Everything goes through the gateway, the way
# the frontend talks to the backend. Real code is compiled and run in Docker containers.
#
#   GATEWAY=http://localhost:8080 scripts/e2e/smoke.sh
set -uo pipefail
GW="${GATEWAY:-http://localhost:8080}"
ADMIN_EMAIL="${ADMIN_EMAIL:-admin@codehorn.dev}"
ADMIN_PASSWORD="${ADMIN_PASSWORD:-admin12345}"
PASS=0; FAIL=0; FAILED=()

# --- tiny test helpers ------------------------------------------------------------------------------------------
BODY=""; CODE=""
req() { # method path [json-body] [token]  -> sets CODE and BODY
  local method="$1" path="$2" data="${3:-}" token="${4:-}"
  local args=(-sS -m 330 -o /tmp/smoke-body -w '%{http_code}' -X "$method" "$GW$path" -H 'Content-Type: application/json')
  [[ -n "$token" ]] && args+=(-H "Authorization: Bearer $token")
  [[ -n "$data" ]] && args+=(--data "$data")
  CODE="$(curl "${args[@]}" 2>/dev/null || echo 000)"; BODY="$(cat /tmp/smoke-body 2>/dev/null)"
}
check() { # description, command...  (passes when the command succeeds)
  local desc="$1"; shift
  if "$@" >/dev/null 2>&1; then PASS=$((PASS + 1)); echo "  ok    $desc"
  else FAIL=$((FAIL + 1)); FAILED+=("$desc"); echo "  FAIL  $desc"; echo "        status=$CODE body=$(echo "$BODY" | head -c 600)"; fi
}
code_is() { [[ "$CODE" == "$1" ]]; }
code_in() { local c; for c in "$@"; do [[ "$CODE" == "$c" ]] && return 0; done; return 1; }
jq_is() { [[ "$(echo "$BODY" | jq -r "$1")" == "$2" ]]; }
jq_true() { echo "$BODY" | jq -e "$1" >/dev/null; }
section() { echo; echo "== $*"; }

# --- solutions --------------------------------------------------------------------------------------------------
PY_OK=$'class Solution:\n    def twoSum(self, nums, target):\n        seen = {}\n        for i, n in enumerate(nums):\n            if target - n in seen:\n                return [seen[target - n], i]\n            seen[n] = i\n        return []\n'
PY_WRONG=$'class Solution:\n    def twoSum(self, nums, target):\n        return [0, 0]\n'
PY_BROKEN=$'class Solution:\n    def twoSum(self, nums, target):\n        return [0, \n'
JS_OK=$'function twoSum(nums, target) {\n  const seen = new Map()\n  for (let i = 0; i < nums.length; i++) {\n    if (seen.has(target - nums[i])) return [seen.get(target - nums[i]), i]\n    seen.set(nums[i], i)\n  }\n  return []\n}\n'
JS_WRONG=$'function twoSum(nums, target) { return [0, 0] }\n'
JAVA_OK=$'class Solution {\n    public int[] twoSum(int[] nums, int target) {\n        Map<Integer, Integer> seen = new HashMap<>();\n        for (int i = 0; i < nums.length; i++) {\n            Integer j = seen.get(target - nums[i]);\n            if (j != null) return new int[] { j, i };\n            seen.put(nums[i], i);\n        }\n        return new int[] {};\n    }\n}\n'
JAVA_WRONG=$'class Solution { public int[] twoSum(int[] nums, int target) { return new int[]{0, 0}; } }\n'
CPP_OK=$'class Solution {\npublic:\n    vector<int> twoSum(vector<int>& nums, int target) {\n        unordered_map<int,int> seen;\n        for (int i = 0; i < (int)nums.size(); i++) {\n            auto it = seen.find(target - nums[i]);\n            if (it != seen.end()) return {it->second, i};\n            seen[nums[i]] = i;\n        }\n        return {};\n    }\n};\n'
CPP_WRONG=$'class Solution { public: vector<int> twoSum(vector<int>& nums, int target) { return {0, 0}; } };\n'

run_body() { jq -n --arg slug "$1" --arg lang "$2" --arg code "$3" --arg custom "${4:-}" '{problemSlug:$slug, language:$lang, code:$code} + (if $custom == "" then {} else {customTestcases:$custom} end)'; }

# ================================================================================================================
section "gateway and catalog"
req GET /actuator/health;                       check "gateway is up"                            jq_is .status UP
req GET /api/problems;                          check "5 problems listed"                        jq_true 'length == 5'
check "problems have the fields the frontend reads" jq_true '.[0] | has("starterCode") and has("testcases") and has("acceptanceRate") and has("examples")'
no_leak() { ! grep -qE 'OriginalSolution|"solutions"|"execution"|"templates"' <<<"$BODY"; }
check "problem list leaks no solutions or drivers" no_leak
req GET /api/problems/two-sum;                  check "problem by slug"                          jq_is .slug two-sum
check "only sample testcases are public"        jq_true '.testcases | length > 0 and all(.[]; .isSample)'
check "the input names are published"           jq_true '.inputNames == ["nums", "target"]'
req GET /api/problems/nope;                     check "unknown problem is 404"                   code_is 404
req GET /api/problems/two-sum/solutions;        check "solutions are not public"                 code_is 401
req POST /api/internal/executions/full '{}';    check "/internal is not reachable from outside"  code_is 404
req POST /api/v1/python/execute '{}';           check "language services are not reachable"      code_is 404
req POST /api/problems '{"title":"x"}';         check "creating a problem needs a login"         code_is 401

# ================================================================================================================
section "run (the Run button)"
req POST /api/run "$(run_body two-sum python "$PY_OK")"
check "python: reference solution passes the samples" jq_is .status Accepted
check "python: every testcase is listed"              jq_true '(.results | length) == .totalCount and all(.results[]; .verdict == "Accepted" and .input != "" and .expected != "")'
check "python: passed == total"                       jq_true '.passedCount == .totalCount and .totalCount > 0'
req POST /api/run "$(run_body two-sum python "$PY_WRONG")"
check "python: wrong code is Wrong Answer"            jq_is .status "Wrong Answer"
check "python: the failing testcase is shown"         jq_true '.failedTestCase.input != "" and .failedTestCase.expected != "" and .failedTestCase.actual != ""'
req POST /api/run "$(run_body two-sum python "$PY_BROKEN")"
check "python: a syntax error is reported"            jq_true '.status == "Compilation Error" and (.errorMessage | length > 0)'
req POST /api/run "$(run_body two-sum python "$PY_OK" $'[3,2,4]\n6\n---\n[1,5,9,14]\n23')"
check "python: custom testcases run, 2 of 2"          jq_true '.status == "Accepted" and .totalCount == 2'
req POST /api/run "$(run_body two-sum python "$PY_OK" $'[1,2,3]')"
check "custom testcase with a missing line is a 400"  code_is 400
req POST /api/run "$(run_body two-sum javascript "$JS_OK")";   check "javascript: passes"            jq_is .status Accepted
req POST /api/run "$(run_body two-sum javascript "$JS_WRONG")"; check "javascript: wrong answer"     jq_is .status "Wrong Answer"
req POST /api/run "$(run_body two-sum java "$JAVA_OK")";       check "java: passes"                  jq_is .status Accepted
req POST /api/run "$(run_body two-sum java "$JAVA_WRONG")";    check "java: wrong answer"            jq_is .status "Wrong Answer"
req POST /api/run "$(run_body two-sum cpp "$CPP_OK")";         check "cpp: passes"                   jq_is .status Accepted
req POST /api/run "$(run_body two-sum cpp "$CPP_WRONG")";      check "cpp: wrong answer"             jq_is .status "Wrong Answer"
req POST /api/run "$(run_body two-sum cpp 'int main( {')";     check "cpp: compile error is reported" jq_true '.status == "Compilation Error" and (.errorMessage | length > 0)'
req POST /api/run "$(run_body two-sum cobol "x")";             check "unknown language is a 400"     code_is 400
req POST /api/run "$(run_body nope python "x")";               check "unknown problem is a 404"      code_is 404

# ================================================================================================================
section "submit (the Submit button), anonymous"
req POST /api/submit "$(run_body two-sum python "$PY_OK")"
check "accepted, in the frontend's shape"   jq_true '.status == "Accepted" and .problemTitle == "Two Sum" and .problemSlug == "two-sum" and (.id | length > 0) and .kind == "NORMAL" and .language == "python"'
req POST /api/submit "$(run_body two-sum python "$PY_WRONG")"
check "wrong answer shows the failing case" jq_true '.status == "Wrong Answer" and .failedTestCase.input != ""'
req POST /api/submit "$(run_body two-sum python "$PY_BROKEN")"
check "syntax error is reported"            jq_true '.status == "Compilation Error" and (.compileError | length > 0)'
req POST /api/submit "$(run_body two-sum javascript "$JS_OK")"; check "javascript accepted" jq_is .status Accepted
req POST /api/submit "$(run_body two-sum java "$JAVA_OK")";     check "java accepted"       jq_is .status Accepted
req POST /api/submit "$(run_body two-sum cpp "$CPP_OK")";       check "cpp accepted"        jq_is .status Accepted
req POST /api/submit "$(run_body two-sum cpp "$CPP_WRONG")";    check "cpp wrong answer"    jq_is .status "Wrong Answer"
req POST /api/submit "$(run_body nope python x)";               check "unknown problem is a 404" code_is 404
req POST /api/submit "$(run_body two-sum python "$PY_OK" | jq '. + {contestId:"c1"}')"
check "contest submissions need a login"    code_is 401

# ================================================================================================================
section "accounts"
EMAIL="smoke-$RANDOM$RANDOM@example.com"; USERNAME="smoke$RANDOM$RANDOM"
req POST /api/auth/register "{\"username\":\"$USERNAME\",\"email\":\"$EMAIL\",\"password\":\"s3cret-pass\"}"
check "register"                              code_is 201
TOKEN="$(echo "$BODY" | jq -r .token)"; USER_ID="$(echo "$BODY" | jq -r .user.id)"
req POST /api/auth/register "{\"username\":\"other$RANDOM\",\"email\":\"$EMAIL\",\"password\":\"s3cret-pass\"}"
check "same email twice is a 409"             code_is 409
req POST /api/auth/login "{\"login\":\"$EMAIL\",\"password\":\"wrong-password\"}"
check "wrong password is a 401"               code_is 401
req POST /api/auth/login "{\"login\":\"$USERNAME\",\"password\":\"s3cret-pass\"}"
check "login by username"                     jq_true '.token | length > 20'
req GET /api/auth/me "" "$TOKEN";             check "me"                          jq_is .id "$USER_ID"
req GET /api/auth/me;                         check "me without a token is a 401" code_is 401
req GET /api/auth/me "" "garbage";            check "a bad token is a 401"        code_is 401
req GET "/api/users/$USER_ID";                check "a profile was created at registration" jq_is .username "$USERNAME"
req PUT "/api/users/$USER_ID/profile" '{"bio":"hi"}' "$TOKEN";   check "owner edits the profile"        jq_is .bio hi
req PUT "/api/users/$USER_ID/profile" '{"bio":"hacked"}';         check "anonymous cannot edit"          code_is 401
req POST "/api/users/$USER_ID/activity" '{}' "$TOKEN";            check "activity cannot be forged"      code_is 404

# ================================================================================================================
section "administration"
req POST /api/auth/login "{\"login\":\"$ADMIN_EMAIL\",\"password\":\"$ADMIN_PASSWORD\"}"
ADMIN="$(echo "$BODY" | jq -r .token)"
check "admin logs in"                          jq_is .user.role ADMIN
TODAY="$(date -u +%F)"
req PUT "/api/admin/daily-challenge/$TODAY" '{"problemSlug":"two-sum"}' "$TOKEN";  check "a user cannot schedule a daily challenge" code_is 403
req PUT "/api/admin/daily-challenge/$TODAY" '{"problemSlug":"two-sum"}' "$ADMIN";  check "admin schedules today's challenge (or it is already released)" code_in 200 409

START="$(date -u -d '+2 hours' +%FT%TZ)"
CONTEST="{\"title\":\"Smoke Cup\",\"startTime\":\"$START\",\"durationMinutes\":90,\"problems\":[{\"problemSlug\":\"two-sum\",\"points\":10},{\"problemSlug\":\"valid-parentheses\",\"points\":20}]}"
req POST /api/admin/contests "$CONTEST" "$TOKEN";   check "a user cannot create a contest"  code_is 403
req POST /api/admin/contests "$CONTEST" "$ADMIN";   check "admin queues up a contest"       code_is 201
CONTEST_ID="$(echo "$BODY" | jq -r .id)"

# ================================================================================================================
section "contests"
req GET /api/contests;                         check "the contest is listed"            jq_true "map(select(.id == \"$CONTEST_ID\")) | length == 1"
req GET "/api/contests/$CONTEST_ID";           check "registration is open"             jq_is .status REGISTRATION_OPEN
check "the contest has 2 problems, hidden until it starts" jq_true '.problemCount == 2 and (.problems | length == 0)'
req GET "/api/admin/contests/$CONTEST_ID" "" "$ADMIN"
check "admin sees the problems, flagged as contest problems" jq_true '.problems | length == 2 and all(.[]; .fromContest == true and .contestId != null)' 
req POST "/api/contests/$CONTEST_ID/register" '{}'; check "registering needs a login"   code_is 401
req POST "/api/contests/$CONTEST_ID/register" '{"displayName":"Smokey"}' "$TOKEN"; check "register for the contest" code_is 201
req GET "/api/contests/$CONTEST_ID/stats";     check "registered count is live"         jq_true '.registeredCount == 1 and .attendingCount == 0'
req GET "/api/contests/$CONTEST_ID/leaderboard"; check "leaderboard is readable"        code_is 200
SSE="$(curl -sS -m 6 -N -H 'Accept: text/event-stream' "$GW/api/contests/$CONTEST_ID/leaderboard/stream?access_token=$TOKEN" 2>&1 || true)"
CODE=""; BODY="$SSE"
check "the leaderboard streams over SSE with a token in the URL" grep -q 'event:' <<<"$SSE"
req POST /api/submit "$(run_body two-sum python "$PY_OK" | jq --arg c "$CONTEST_ID" '. + {contestId:$c}')" "$TOKEN"
check "submitting into a contest that has not started is refused" code_is 409

# ================================================================================================================
section "daily challenge"
req GET /api/daily-challenge/today;            check "today's challenge is two-sum"     jq_true '.problemSlug == "two-sum" and .fromDailyChallenge == true'
req GET /api/daily-challenge/today "" "$TOKEN"; check "not completed yet"               jq_is .completed false
req POST /api/submit "$(run_body two-sum python "$PY_WRONG")" "$TOKEN"; check "a wrong answer is judged" jq_is .status "Wrong Answer"
req GET /api/daily-challenge/today "" "$TOKEN"; check "a wrong answer does not complete it" jq_is .completed false
req POST /api/submit "$(run_body two-sum python "$PY_OK")" "$TOKEN"
check "the accepted solve is a DAILY_CHALLENGE submission" jq_true '.status == "Accepted" and .kind == "DAILY_CHALLENGE"'
req GET /api/daily-challenge/today "" "$TOKEN"; check "today's challenge is now completed" jq_is .completed true
req GET /api/daily-challenge/me/stats "" "$TOKEN"; check "streak and points updated"    jq_true '.currentStreak == 1 and .totalCompleted == 1 and .totalPoints > 0'
req GET "/api/daily-challenge/calendar" "" "$TOKEN"; check "calendar"                    jq_true '.completedDays == 1'

# ================================================================================================================
section "profile after submitting"
req GET "/api/users/$USER_ID/dashboard";       check "stats count the accepted solve"   jq_true '.problemStats.totalSolved == 1 and .submissionStats.totalSubmissions >= 2 and .submissionStats.acceptedSubmissions == 1'
req GET /api/submissions "" "$TOKEN";          check "my submissions are listed"        jq_true 'length >= 2'
SUB_ID="$(echo "$BODY" | jq -r '.[0].id')"
req GET "/api/submissions/$SUB_ID" "" "$TOKEN"; check "one submission by id"            jq_is .id "$SUB_ID"
req GET "/api/submissions/$SUB_ID";            check "...not without a login"           code_is 401

# ================================================================================================================
echo
echo "passed: $PASS   failed: $FAIL"
if ((FAIL > 0)); then printf 'FAILED: %s\n' "${FAILED[@]}"; exit 1; fi
