package com.techullurgy.codehorn.problems.data

import com.techullurgy.codehorn.problems.domain.model.ExecutionDriver
import com.techullurgy.codehorn.problems.domain.model.ExecutionInputType.*
import com.techullurgy.codehorn.problems.domain.model.ProblemExecution

/**
 * Judge data of the seeded problems, by slug. The harness helpers (`MainUtils`) come from common-code-execution;
 * code-execution-service puts imports + helpers + [ExecutionDriver.solution] + the user's code + [ExecutionDriver.main]
 * into one file. Reference solutions are named so they never clash with the user's code.
 */
object ProblemExecutions {

    private const val PY_IMPORTS = "from typing import List"
    private const val CPP_IMPORTS = """#include <string>
#include <vector>
#include <unordered_map>
#include <stack>
#include <algorithm>
#include <cmath>
using namespace std;"""

    /** Python driver skeleton: [body] runs after the inputs were read. */
    private fun pyMain(reads: String, expectedExpr: String, actualExpr: String, equal: String = "expected == actual") = """
def main():
    MainUtils.readFromFileAndSaveInDictionary("/tmp/testcase.txt")
    accepted_code = int(os.getenv("CODE_ACCEPTED"))
    wrong_answer_code = int(os.getenv("CODE_WRONG_ANSWER"))

$reads
    expected = $expectedExpr
    MainUtils.writeExpected(str(expected))
    actual = $actualExpr
    MainUtils.writeActual(str(actual))
    sys.exit(accepted_code if $equal else wrong_answer_code)

if __name__ == "__main__":
    main()
""".trim()

    private fun jsMain(reads: String, expectedExpr: String, actualExpr: String, equal: String = "expected === actual") = """
(async () => {
  await MainUtils.readFromFileAndSaveInMap("/tmp/testcase.txt")
  const codeAccepted = parseInt(process.env.CODE_ACCEPTED, 10)
  const codeWrongAnswer = parseInt(process.env.CODE_WRONG_ANSWER, 10)

$reads
  const expected = $expectedExpr
  MainUtils.writeExpected(String(expected))
  const actual = $actualExpr
  MainUtils.writeActual(String(actual))
  process.exit($equal ? codeAccepted : codeWrongAnswer)
})()
""".trim()

    private fun javaMain(reads: String, body: String) = """
public class Main {
    public static void main(String[] args) throws Exception {
        MainUtils.readFromFileAndSaveInMap("/tmp/testcase.txt");
        int acceptedCode = Integer.parseInt(System.getenv("CODE_ACCEPTED"));
        int wrongAnswerCode = Integer.parseInt(System.getenv("CODE_WRONG_ANSWER"));

$reads
$body
    }
}
""".trim()

    private fun cppMain(helpers: String, reads: String, body: String) = """
$helpers
int main() {
    MainUtils::readFromFileAndSaveInMap("/tmp/testcase.txt");
    int acceptedCode = std::stoi(std::getenv("CODE_ACCEPTED"));
    int wrongAnswerCode = std::stoi(std::getenv("CODE_WRONG_ANSWER"));

$reads
$body
}
""".trim()

    // ---------------------------------------------------------------------------------------------
    // 1. Two Sum: nums, target -> indices (any order)
    // ---------------------------------------------------------------------------------------------
    private val twoSum = ProblemExecution(
        inputNames = listOf("nums", "target"),
        inputTypes = listOf(INT_LIST, INT),
        drivers = mapOf(
            "python" to ExecutionDriver(
                PY_IMPORTS,
                """
class OriginalSolution:
    def twoSum(self, nums: List[int], target: int) -> List[int]:
        seen = {}
        for i, num in enumerate(nums):
            if target - num in seen:
                return [seen[target - num], i]
            seen[num] = i
        return []
""".trim(),
                pyMain(
                    "    nums = MainUtils.getIntegerList()\n    target = MainUtils.getInteger()\n",
                    "sorted(OriginalSolution().twoSum(list(nums), target))",
                    "sorted(Solution().twoSum(list(nums), target))"
                )
            ),
            "javascript" to ExecutionDriver(
                "",
                """
function original_twoSum(nums, target) {
  const seen = new Map()
  for (let i = 0; i < nums.length; i++) {
    const complement = target - nums[i]
    if (seen.has(complement)) return [seen.get(complement), i]
    seen.set(nums[i], i)
  }
  return []
}
""".trim(),
                jsMain(
                    "  const nums = MainUtils.getIntegerList()\n  const target = MainUtils.getInteger()\n",
                    "JSON.stringify([...original_twoSum([...nums], target)].sort((a, b) => a - b))",
                    "JSON.stringify([...twoSum([...nums], target)].sort((a, b) => a - b))"
                )
            ),
            "java" to ExecutionDriver(
                "",
                """
class OriginalSolution {
    public int[] twoSum(int[] nums, int target) {
        Map<Integer, Integer> seen = new HashMap<>();
        for (int i = 0; i < nums.length; i++) {
            Integer j = seen.get(target - nums[i]);
            if (j != null) return new int[] { j, i };
            seen.put(nums[i], i);
        }
        return new int[] {};
    }
}
""".trim(),
                javaMain(
                    "        int[] nums = MainUtils.getIntArray();\n        int target = MainUtils.getInteger();\n",
                    """
        int[] e = new OriginalSolution().twoSum(nums.clone(), target);
        Arrays.sort(e);
        String expected = Arrays.toString(e);
        MainUtils.writeExpected(expected);
        int[] a = new Solution().twoSum(nums.clone(), target);
        Arrays.sort(a);
        String actual = Arrays.toString(a);
        MainUtils.writeActual(actual);
        System.exit(expected.equals(actual) ? acceptedCode : wrongAnswerCode);
""".trimEnd()
                )
            ),
            "cpp" to ExecutionDriver(
                CPP_IMPORTS,
                """
class OriginalSolution {
public:
    vector<int> twoSum(vector<int>& nums, int target) {
        unordered_map<int, int> seen;
        for (int i = 0; i < (int)nums.size(); ++i) {
            auto it = seen.find(target - nums[i]);
            if (it != seen.end()) return {it->second, i};
            seen[nums[i]] = i;
        }
        return {};
    }
};
""".trim(),
                cppMain(
                    """
static std::string formatSorted(std::vector<int> v) {
    std::sort(v.begin(), v.end());
    std::string s = "[";
    for (size_t i = 0; i < v.size(); ++i) { if (i) s += ","; s += std::to_string(v[i]); }
    return s + "]";
}
""".trim(),
                    "    std::vector<int> nums = MainUtils::getIntegerList();\n    int target = MainUtils::getInteger();\n",
                    """
    std::vector<int> n1 = nums, n2 = nums;
    std::string expected = formatSorted(OriginalSolution().twoSum(n1, target));
    MainUtils::writeExpected(expected);
    std::string actual = formatSorted(Solution().twoSum(n2, target));
    MainUtils::writeActual(actual);
    return expected == actual ? acceptedCode : wrongAnswerCode;
""".trimEnd()
                )
            )
        )
    )

    // ---------------------------------------------------------------------------------------------
    // 2. Valid Parentheses: s -> bool
    // ---------------------------------------------------------------------------------------------
    private val validParentheses = ProblemExecution(
        inputNames = listOf("s"),
        inputTypes = listOf(STRING),
        drivers = mapOf(
            "python" to ExecutionDriver(
                PY_IMPORTS,
                """
class OriginalSolution:
    def isValid(self, s: str) -> bool:
        pairs = {')': '(', ']': '[', '}': '{'}
        stack = []
        for c in s:
            if c in pairs:
                if not stack or stack.pop() != pairs[c]:
                    return False
            else:
                stack.append(c)
        return not stack
""".trim(),
                pyMain(
                    "    s = MainUtils.getString()\n",
                    "str(OriginalSolution().isValid(s)).lower()",
                    "str(Solution().isValid(s)).lower()"
                )
            ),
            "javascript" to ExecutionDriver(
                "",
                """
function original_isValid(s) {
  const pairs = { ')': '(', ']': '[', '}': '{' }
  const stack = []
  for (const c of s) {
    if (c in pairs) {
      if (stack.pop() !== pairs[c]) return false
    } else {
      stack.push(c)
    }
  }
  return stack.length === 0
}
""".trim(),
                jsMain(
                    "  const s = MainUtils.getString()\n",
                    "String(original_isValid(s))",
                    "String(isValid(s))"
                )
            ),
            "java" to ExecutionDriver(
                "",
                """
class OriginalSolution {
    public boolean isValid(String s) {
        Deque<Character> stack = new ArrayDeque<>();
        for (char c : s.toCharArray()) {
            if (c == '(' || c == '[' || c == '{') {
                stack.push(c);
            } else {
                if (stack.isEmpty()) return false;
                char open = stack.pop();
                if ((c == ')' && open != '(') || (c == ']' && open != '[') || (c == '}' && open != '{')) return false;
            }
        }
        return stack.isEmpty();
    }
}
""".trim(),
                javaMain(
                    "        String s = MainUtils.getString();\n",
                    """
        String expected = String.valueOf(new OriginalSolution().isValid(s));
        MainUtils.writeExpected(expected);
        String actual = String.valueOf(new Solution().isValid(s));
        MainUtils.writeActual(actual);
        System.exit(expected.equals(actual) ? acceptedCode : wrongAnswerCode);
""".trimEnd()
                )
            ),
            "cpp" to ExecutionDriver(
                CPP_IMPORTS,
                """
class OriginalSolution {
public:
    bool isValid(string s) {
        stack<char> st;
        for (char c : s) {
            if (c == '(' || c == '[' || c == '{') {
                st.push(c);
            } else {
                if (st.empty()) return false;
                char open = st.top();
                st.pop();
                if ((c == ')' && open != '(') || (c == ']' && open != '[') || (c == '}' && open != '{')) return false;
            }
        }
        return st.empty();
    }
};
""".trim(),
                cppMain(
                    "",
                    "    std::string s = MainUtils::getString();\n",
                    """
    std::string expected = OriginalSolution().isValid(s) ? "true" : "false";
    MainUtils::writeExpected(expected);
    std::string actual = Solution().isValid(s) ? "true" : "false";
    MainUtils::writeActual(actual);
    return expected == actual ? acceptedCode : wrongAnswerCode;
""".trimEnd()
                )
            )
        )
    )

    // ---------------------------------------------------------------------------------------------
    // 3. Longest Substring Without Repeating Characters: s -> int
    // ---------------------------------------------------------------------------------------------
    private val longestSubstring = ProblemExecution(
        inputNames = listOf("s"),
        inputTypes = listOf(STRING),
        drivers = mapOf(
            "python" to ExecutionDriver(
                PY_IMPORTS,
                """
class OriginalSolution:
    def lengthOfLongestSubstring(self, s: str) -> int:
        last = {}
        best = start = 0
        for i, c in enumerate(s):
            if c in last and last[c] >= start:
                start = last[c] + 1
            last[c] = i
            best = max(best, i - start + 1)
        return best
""".trim(),
                pyMain(
                    "    s = MainUtils.getString()\n",
                    "OriginalSolution().lengthOfLongestSubstring(s)",
                    "Solution().lengthOfLongestSubstring(s)"
                )
            ),
            "javascript" to ExecutionDriver(
                "",
                """
function original_lengthOfLongestSubstring(s) {
  const last = new Map()
  let best = 0, start = 0
  for (let i = 0; i < s.length; i++) {
    if (last.has(s[i]) && last.get(s[i]) >= start) start = last.get(s[i]) + 1
    last.set(s[i], i)
    best = Math.max(best, i - start + 1)
  }
  return best
}
""".trim(),
                jsMain(
                    "  const s = MainUtils.getString()\n",
                    "original_lengthOfLongestSubstring(s)",
                    "lengthOfLongestSubstring(s)"
                )
            ),
            "java" to ExecutionDriver(
                "",
                """
class OriginalSolution {
    public int lengthOfLongestSubstring(String s) {
        Map<Character, Integer> last = new HashMap<>();
        int best = 0, start = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (last.containsKey(c) && last.get(c) >= start) start = last.get(c) + 1;
            last.put(c, i);
            best = Math.max(best, i - start + 1);
        }
        return best;
    }
}
""".trim(),
                javaMain(
                    "        String s = MainUtils.getString();\n",
                    """
        int expected = new OriginalSolution().lengthOfLongestSubstring(s);
        MainUtils.writeExpected(String.valueOf(expected));
        int actual = new Solution().lengthOfLongestSubstring(s);
        MainUtils.writeActual(String.valueOf(actual));
        System.exit(expected == actual ? acceptedCode : wrongAnswerCode);
""".trimEnd()
                )
            ),
            "cpp" to ExecutionDriver(
                CPP_IMPORTS,
                """
class OriginalSolution {
public:
    int lengthOfLongestSubstring(string s) {
        unordered_map<char, int> last;
        int best = 0, start = 0;
        for (int i = 0; i < (int)s.size(); ++i) {
            auto it = last.find(s[i]);
            if (it != last.end() && it->second >= start) start = it->second + 1;
            last[s[i]] = i;
            best = max(best, i - start + 1);
        }
        return best;
    }
};
""".trim(),
                cppMain(
                    "",
                    "    std::string s = MainUtils::getString();\n",
                    """
    int expected = OriginalSolution().lengthOfLongestSubstring(s);
    MainUtils::writeExpected(std::to_string(expected));
    int actual = Solution().lengthOfLongestSubstring(s);
    MainUtils::writeActual(std::to_string(actual));
    return expected == actual ? acceptedCode : wrongAnswerCode;
""".trimEnd()
                )
            )
        )
    )

    // ---------------------------------------------------------------------------------------------
    // 4. Container With Most Water: height -> int
    // ---------------------------------------------------------------------------------------------
    private val containerWithMostWater = ProblemExecution(
        inputNames = listOf("height"),
        inputTypes = listOf(INT_LIST),
        drivers = mapOf(
            "python" to ExecutionDriver(
                PY_IMPORTS,
                """
class OriginalSolution:
    def maxArea(self, height: List[int]) -> int:
        left, right, best = 0, len(height) - 1, 0
        while left < right:
            best = max(best, min(height[left], height[right]) * (right - left))
            if height[left] < height[right]:
                left += 1
            else:
                right -= 1
        return best
""".trim(),
                pyMain(
                    "    height = MainUtils.getIntegerList()\n",
                    "OriginalSolution().maxArea(list(height))",
                    "Solution().maxArea(list(height))"
                )
            ),
            "javascript" to ExecutionDriver(
                "",
                """
function original_maxArea(height) {
  let left = 0, right = height.length - 1, best = 0
  while (left < right) {
    best = Math.max(best, Math.min(height[left], height[right]) * (right - left))
    if (height[left] < height[right]) left++
    else right--
  }
  return best
}
""".trim(),
                jsMain(
                    "  const height = MainUtils.getIntegerList()\n",
                    "original_maxArea([...height])",
                    "maxArea([...height])"
                )
            ),
            "java" to ExecutionDriver(
                "",
                """
class OriginalSolution {
    public int maxArea(int[] height) {
        int left = 0, right = height.length - 1, best = 0;
        while (left < right) {
            best = Math.max(best, Math.min(height[left], height[right]) * (right - left));
            if (height[left] < height[right]) left++;
            else right--;
        }
        return best;
    }
}
""".trim(),
                javaMain(
                    "        int[] height = MainUtils.getIntArray();\n",
                    """
        int expected = new OriginalSolution().maxArea(height.clone());
        MainUtils.writeExpected(String.valueOf(expected));
        int actual = new Solution().maxArea(height.clone());
        MainUtils.writeActual(String.valueOf(actual));
        System.exit(expected == actual ? acceptedCode : wrongAnswerCode);
""".trimEnd()
                )
            ),
            "cpp" to ExecutionDriver(
                CPP_IMPORTS,
                """
class OriginalSolution {
public:
    int maxArea(vector<int>& height) {
        int left = 0, right = (int)height.size() - 1, best = 0;
        while (left < right) {
            best = max(best, min(height[left], height[right]) * (right - left));
            if (height[left] < height[right]) left++;
            else right--;
        }
        return best;
    }
};
""".trim(),
                cppMain(
                    "",
                    "    std::vector<int> height = MainUtils::getIntegerList();\n",
                    """
    std::vector<int> h1 = height, h2 = height;
    int expected = OriginalSolution().maxArea(h1);
    MainUtils::writeExpected(std::to_string(expected));
    int actual = Solution().maxArea(h2);
    MainUtils::writeActual(std::to_string(actual));
    return expected == actual ? acceptedCode : wrongAnswerCode;
""".trimEnd()
                )
            )
        )
    )

    // ---------------------------------------------------------------------------------------------
    // 5. Median of Two Sorted Arrays: nums1, nums2 -> double (compared with a tolerance)
    // ---------------------------------------------------------------------------------------------
    private val medianOfTwoSortedArrays = ProblemExecution(
        inputNames = listOf("nums1", "nums2"),
        inputTypes = listOf(INT_LIST, INT_LIST),
        drivers = mapOf(
            "python" to ExecutionDriver(
                PY_IMPORTS,
                """
class OriginalSolution:
    def findMedianSortedArrays(self, nums1: List[int], nums2: List[int]) -> float:
        merged = sorted(nums1 + nums2)
        n = len(merged)
        if n % 2 == 1:
            return float(merged[n // 2])
        return (merged[n // 2 - 1] + merged[n // 2]) / 2.0
""".trim(),
                pyMain(
                    "    nums1 = MainUtils.getIntegerList()\n    nums2 = MainUtils.getIntegerList()\n",
                    "OriginalSolution().findMedianSortedArrays(list(nums1), list(nums2))",
                    "Solution().findMedianSortedArrays(list(nums1), list(nums2))",
                    equal = "abs(expected - actual) < 1e-5"
                )
            ),
            "javascript" to ExecutionDriver(
                "",
                """
function original_findMedianSortedArrays(nums1, nums2) {
  const merged = [...nums1, ...nums2].sort((a, b) => a - b)
  const n = merged.length
  if (n % 2 === 1) return merged[(n - 1) / 2]
  return (merged[n / 2 - 1] + merged[n / 2]) / 2
}
""".trim(),
                jsMain(
                    "  const nums1 = MainUtils.getIntegerList()\n  const nums2 = MainUtils.getIntegerList()\n",
                    "original_findMedianSortedArrays([...nums1], [...nums2])",
                    "findMedianSortedArrays([...nums1], [...nums2])",
                    equal = "Math.abs(expected - actual) < 1e-5"
                )
            ),
            "java" to ExecutionDriver(
                "",
                """
class OriginalSolution {
    public double findMedianSortedArrays(int[] nums1, int[] nums2) {
        int[] merged = new int[nums1.length + nums2.length];
        System.arraycopy(nums1, 0, merged, 0, nums1.length);
        System.arraycopy(nums2, 0, merged, nums1.length, nums2.length);
        Arrays.sort(merged);
        int n = merged.length;
        if (n % 2 == 1) return merged[n / 2];
        return (merged[n / 2 - 1] + merged[n / 2]) / 2.0;
    }
}
""".trim(),
                javaMain(
                    "        int[] nums1 = MainUtils.getIntArray();\n        int[] nums2 = MainUtils.getIntArray();\n",
                    """
        double expected = new OriginalSolution().findMedianSortedArrays(nums1.clone(), nums2.clone());
        MainUtils.writeExpected(String.valueOf(expected));
        double actual = new Solution().findMedianSortedArrays(nums1.clone(), nums2.clone());
        MainUtils.writeActual(String.valueOf(actual));
        System.exit(Math.abs(expected - actual) < 1e-5 ? acceptedCode : wrongAnswerCode);
""".trimEnd()
                )
            ),
            "cpp" to ExecutionDriver(
                CPP_IMPORTS,
                """
class OriginalSolution {
public:
    double findMedianSortedArrays(vector<int>& nums1, vector<int>& nums2) {
        vector<int> merged(nums1);
        merged.insert(merged.end(), nums2.begin(), nums2.end());
        sort(merged.begin(), merged.end());
        int n = (int)merged.size();
        if (n % 2 == 1) return merged[n / 2];
        return (merged[n / 2 - 1] + merged[n / 2]) / 2.0;
    }
};
""".trim(),
                cppMain(
                    "",
                    "    std::vector<int> nums1 = MainUtils::getIntegerList();\n    std::vector<int> nums2 = MainUtils::getIntegerList();\n",
                    """
    std::vector<int> a1 = nums1, b1 = nums2, a2 = nums1, b2 = nums2;
    double expected = OriginalSolution().findMedianSortedArrays(a1, b1);
    MainUtils::writeExpected(std::to_string(expected));
    double actual = Solution().findMedianSortedArrays(a2, b2);
    MainUtils::writeActual(std::to_string(actual));
    return std::fabs(expected - actual) < 1e-5 ? acceptedCode : wrongAnswerCode;
""".trimEnd()
                )
            )
        )
    )

    val bySlug: Map<String, ProblemExecution> = mapOf(
        "two-sum" to twoSum,
        "valid-parentheses" to validParentheses,
        "longest-substring-without-repeating-characters" to longestSubstring,
        "container-with-most-water" to containerWithMostWater,
        "median-of-two-sorted-arrays" to medianOfTwoSortedArrays
    )
}
