#!/usr/bin/env bash
#
# 在 CI 的模拟器里采集应用自身的 Baseline Profile。
#
# 放在独立脚本里而不是塞进 workflow 的 script 字段：emulator-runner 用 sh 执行 script，
# 多行的 for/if 很容易踩到解析问题，这里显式声明 bash 更稳，也方便本地用 shellcheck 看。
set -uo pipefail

echo "== 可用的 Baseline Profile 任务 =="
gradle tasks --all --no-daemon > /tmp/bp-tasks.txt 2>&1 || true
grep -i "baselineprofile" /tmp/bp-tasks.txt | head -40 || true

TASK=""
for cand in \
  ":app:generateNonMinifiedReleaseBaselineProfile" \
  ":baselineprofile:generateNonMinifiedReleaseBaselineProfile" \
  ":app:generateBaselineProfile"; do
  short="${cand##*:}"
  if grep -qE "^${short}( |$)" /tmp/bp-tasks.txt; then
    TASK="$cand"
    break
  fi
done

if [ -z "$TASK" ]; then
  echo "::error::没找到 Baseline Profile 生成任务，任务清单见上方输出"
  tail -n 40 /tmp/bp-tasks.txt || true
  exit 1
fi

echo "== 运行 $TASK =="
gradle "$TASK" --no-daemon --stacktrace \
  -Pandroid.testInstrumentationRunnerArguments.androidx.benchmark.suppressErrors=EMULATOR