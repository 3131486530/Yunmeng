#!/usr/bin/env bash
#
# 在 CI 的模拟器里采集应用自身的 Baseline Profile。
#
# 放在独立脚本里而不是塞进 workflow 的 script 字段：emulator-runner 用 sh 执行 script，
# 多行的 for/if 很容易踩到解析问题，这里显式声明 bash 更稳，也方便本地检视。
#
# 两个必须遵守的约束（都是踩过的坑）：
# 1. 测试报告的 XML 文件名带空格（"TEST-test(AVD) - 15.xml"），必须用 find -print0
#    配 while read -d '' 读取，直接 for f in $(find ...) 会把文件名拆断。
# 2. Gradle 失败后要主动收掉模拟器与 Gradle 残留进程，否则 action 收尾阶段会一直
#    挂着不返回，把整个 job 拖到 timeout（#4、#5 就是这么各自白等 2 小时）。
set -uo pipefail

cleanup_emulator() {
  adb -s emulator-5554 emu kill >/dev/null 2>&1 || true
  pkill -f qemu-system-x86_64 >/dev/null 2>&1 || true
  pkill -f GradleDaemon >/dev/null 2>&1 || true
  adb kill-server >/dev/null 2>&1 || true
}

echo "== 运行 :app:generateBaselineProfile =="
timeout 1200 gradle :app:generateBaselineProfile --no-daemon --stacktrace \
  -Pandroid.testInstrumentationRunnerArguments.androidx.benchmark.suppressErrors=EMULATOR,UNLOCKED
STATUS=$?
echo "gradle exit status: $STATUS"

if [ "$STATUS" -ne 0 ]; then
  echo "== 测试结果文件 =="
  find baselineprofile/build/outputs/androidTest-results -name "*.xml" -print 2>/dev/null || true
  while IFS= read -r -d '' f; do
    echo "--- $f ---"
    head -c 12000 "$f"
    echo
  done < <(find baselineprofile/build/outputs/androidTest-results -name "*.xml" -print0 2>/dev/null)

  echo "== 报告目录 =="
  find baselineprofile/build/reports/androidTests -maxdepth 3 -print 2>/dev/null | head -20 || true

  echo "== logcat 尾部 =="
  adb -s emulator-5554 logcat -d -t 300 2>/dev/null | tail -n 120 || true

  cleanup_emulator
fi

exit "$STATUS"
