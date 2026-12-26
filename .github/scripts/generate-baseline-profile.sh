#!/usr/bin/env bash
#
# 在 CI 的模拟器里采集应用自身的 Baseline Profile。
#
# 放在独立脚本里而不是塞进 workflow 的 script 字段：emulator-runner 用 sh 执行 script，
# 多行的 for/if 很容易踩到解析问题，这里显式声明 bash 更稳，也方便本地检视。
set -uo pipefail

echo "== 可用的 Baseline Profile 任务 =="
gradle tasks --all --no-daemon > /tmp/bp-tasks.txt 2>&1 || true
grep -i "baselineprofile" /tmp/bp-tasks.txt | head -40 || true

# AGP 只暴露聚合任务 generateBaselineProfile，具体变体由 baselineprofile 模块的
# nonMinifiedRelease 决定：用未混淆产物跑，再由 AGP 按 mapping 反混淆写回 release 变体。
TASK=":app:generateBaselineProfile"
if ! grep -qE "^app:generateBaselineProfile( |$)" /tmp/bp-tasks.txt; then
  echo "::error::没找到 app:generateBaselineProfile 任务"
  tail -n 40 /tmp/bp-tasks.txt || true
  exit 1
fi

echo "== 运行 $TASK =="
gradle "$TASK" --no-daemon --stacktrace \
  -Pandroid.testInstrumentationRunnerArguments.androidx.benchmark.suppressErrors=EMULATOR,UNLOCKED
STATUS=$?

if [ "$STATUS" -ne 0 ]; then
  echo "== 测试结果原文 =="
  find baselineprofile/build/outputs/androidTest-results -name "*.xml" -print 2>/dev/null || true
  for f in $(find baselineprofile/build/outputs/androidTest-results -name "*.xml" 2>/dev/null); do
    echo "--- $f ---"
    head -c 8000 "$f"
    echo
  done
  find baselineprofile/build/outputs/androidTest-results -name "*.txt" -o -name "logcat*" | head -5 || true
fi

exit "$STATUS"